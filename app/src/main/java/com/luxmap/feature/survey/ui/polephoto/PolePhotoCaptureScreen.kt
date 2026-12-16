package com.luxmap.feature.survey.ui.polephoto

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.luxmap.core.camera.readPhotoOrigin
import com.luxmap.core.camera.shrinkPhotoForUpload
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LuxConfirmDialog
import com.luxmap.core.ui.components.LuxLoadingRegion
import com.luxmap.feature.profile.ui.luxmeter.LuxMeterPairingViewModel
import com.luxmap.feature.profile.ui.luxmeter.hasLuxMeterPermissions
import com.luxmap.feature.survey.ui.polephoto.lux.LuxCardUiState
import com.luxmap.feature.survey.ui.polephoto.lux.LuxCardViewModel
import com.luxmap.feature.survey.ui.polephoto.lux.LuxMeasureSection
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun PolePhotoCaptureRoute(
    poleId: String,
    source: PolePhotoCaptureSource = PolePhotoCaptureSource.CAMERA,
    onDone: () -> Unit,
    onSaved: () -> Unit = onDone,
    viewModel: PolePhotoCaptureViewModel = hiltViewModel(),
    luxCardViewModel: LuxCardViewModel = hiltViewModel(),
    luxPairingViewModel: LuxMeterPairingViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingFile by rememberSaveable(stateSaver = CaptureFileSaver) { mutableStateOf<File?>(null) }
    var previewFile by rememberSaveable(stateSaver = CaptureFileSaver) { mutableStateOf<File?>(null) }
    var pendingGalleryUri by rememberSaveable { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var hasRequestedPermissions by rememberSaveable { mutableStateOf(false) }
    var captureRequested by rememberSaveable { mutableStateOf(false) }
    val locationIssue by viewModel.locationIssue.collectAsState()
    val locating by viewModel.locating.collectAsState()
    val progress by viewModel.progress.collectAsState()
    val pole by viewModel.pole.collectAsState()
    val poleLabel = pole?.displayCode ?: poleId
    val saveFailed by viewModel.saveFailed.collectAsState()
    val galleryLocationMissing by viewModel.galleryLocationMissing.collectAsState()
    val galleryTimeNotice by viewModel.galleryTimeNotice.collectAsState()
    val showGalleryNotices =
        source != PolePhotoCaptureSource.CAMERA && (galleryLocationMissing || galleryTimeNotice != null)
    var observation by rememberSaveable { mutableStateOf<Observation?>(null) }
    var unrecordedLuxChoice by rememberSaveable { mutableStateOf<Observation?>(null) }
    val luxState by luxCardViewModel.uiState.collectAsState()
    val luxPending = luxState is LuxCardUiState.Live || luxState == LuxCardUiState.Connecting

    val takePictureLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            val file = pendingFile
            if (success && file != null) {
                // Show the photo back to the field engineer first instead of saving right away -
                // a bad shot (blur, wrong pole, auto-exposure washed it out) should not go to
                // Room/sync_queue at all, so retake can simply overwrite this file.
                previewFile = file
                luxCardViewModel.expandIfPaired(hasPermission = context.hasLuxMeterPermissions())
            } else {
                onDone()
            }
        }

    val pickMediaLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) {
                onDone()
            } else {
                pendingFile = viewModel.outputFile(context.filesDir)
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
                pendingGalleryUri = uri.toString()
            }
        }

    LaunchedEffect(pendingGalleryUri) {
        val uri = pendingGalleryUri ?: return@LaunchedEffect
        val file = pendingFile ?: return@LaunchedEffect
        val copied = copyGalleryImageAsJpeg(context.contentResolver.openInputStream(android.net.Uri.parse(uri)), file)
        if (copied) {
            viewModel.onGalleryOrigin(readPhotoOrigin(file))
            previewFile = file
            pendingGalleryUri = null
        } else {
            file.delete()
            pendingGalleryUri = null
            onDone()
        }
    }

    LaunchedEffect(previewFile?.path) {
        if (previewFile != null) viewModel.prefetchLocation()
        previewFile?.takeIf(File::isFile)?.let { shrinkPhotoForUpload(it) }
        if (source == PolePhotoCaptureSource.GALLERY) {
            previewFile?.takeIf(File::isFile)?.let { viewModel.onGalleryOrigin(readPhotoOrigin(it)) }
        }
    }

    fun closePreview() {
        luxCardViewModel.collapse()
        if (!viewModel.hasSavedCapture()) previewFile?.delete()
        previewFile = null
        onDone()
    }

    fun launchCamera() {
        viewModel.resetSavedCapture()
        luxCardViewModel.collapse()
        val file = viewModel.outputFile(context.filesDir)
        pendingFile = file
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        takePictureLauncher.launch(uri)
    }

    fun launchGalleryPicker() {
        viewModel.resetSavedCapture()
        pickMediaLauncher.launch(arrayOf("image/*"))
    }

    // CAMERA is a hard requirement here - some OEM camera apps (confirmed on a real Samsung
    // device) deny the ACTION_IMAGE_CAPTURE intent with a SecurityException, crashing the whole
    // process, when the calling app does not hold this permission itself. ACCESS_FINE_LOCATION
    // is requested here too; without a GPS fix the photo is held for a retry instead of saved.
    val permissionsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            if (result[Manifest.permission.CAMERA] == true) {
                launchCamera()
            } else {
                onDone()
            }
        }

    val locationPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            launchGalleryPicker()
        }

    val retryLocationLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            val file = previewFile
            val picked = observation
            if (file != null && picked != null) {
                viewModel.onPhotoCaptured(file, picked.wireValue, luxCardViewModel.recordedReading, onSaved)
            }
        }

    fun retryLocation() {
        val file = previewFile ?: return
        val picked = observation ?: return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.onPhotoCaptured(file, picked.wireValue, luxCardViewModel.recordedReading, onSaved)
        } else {
            retryLocationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun requestCamera() {
        val cameraGranted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        when {
            cameraGranted -> launchCamera()
            hasRequestedPermissions -> onDone()
            else -> {
                hasRequestedPermissions = true
                permissionsLauncher.launch(
                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION),
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.prefetchLocation()
        if (captureRequested || previewFile != null) return@LaunchedEffect
        captureRequested = true
        when (source) {
            PolePhotoCaptureSource.CAMERA -> requestCamera()
            PolePhotoCaptureSource.GALLERY -> {
                if (hasRequestedPermissions) {
                    launchGalleryPicker()
                } else {
                    hasRequestedPermissions = true
                    locationPermissionLauncher.launch(galleryPermissions())
                }
            }
        }
    }

    // Design doc (mã 4d) is an all-dark review card - night-readability here matters more than
    // following the system theme, and this screen is reached straight from the camera intent.
    LuxMapTheme(forceDark = true) {
        val fileToPreview = previewFile
        if (fileToPreview != null) {
            fun save(picked: Observation) {
                observation = picked
                isSaving = true
                viewModel.onPhotoCaptured(fileToPreview, picked.wireValue, luxCardViewModel.recordedReading, onSaved)
            }
            PolePhotoPreview(
                file = fileToPreview,
                title = poleLabel,
                overline = captureOverline(progress, pole?.segmentLabel),
                progress = progress.fraction(),
                fromGallery = source == PolePhotoCaptureSource.GALLERY,
                luxStep =
                    if (source == PolePhotoCaptureSource.CAMERA) {
                        { LuxMeasureSection(luxCardViewModel, luxPairingViewModel, isEnabled = !isSaving) }
                    } else {
                        null
                    },
                notices =
                    if (locating || showGalleryNotices) {
                        {
                            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                if (locating) LocatingNotice()
                                if (showGalleryNotices) {
                                    GalleryOriginNotices("ảnh", galleryLocationMissing, galleryTimeNotice)
                                }
                            }
                        }
                    } else {
                        null
                    },
                isSaving = isSaving && locationIssue == null && !saveFailed,
                retakeLabel = if (source == PolePhotoCaptureSource.GALLERY) "Chọn ảnh khác" else "Chụp lại ảnh",
                luxDone = luxState is LuxCardUiState.Recorded,
                onObserve = { picked -> if (luxPending) unrecordedLuxChoice = picked else save(picked) },
                onRetake = {
                    fileToPreview.delete()
                    previewFile = null
                    when (source) {
                        PolePhotoCaptureSource.CAMERA -> launchCamera()
                        PolePhotoCaptureSource.GALLERY -> launchGalleryPicker()
                    }
                },
                onClose = ::closePreview,
            )
            if (saveFailed) {
                LuxConfirmDialog(
                    title = "Chưa lưu được ảnh",
                    message = "Ảnh và nhãn chưa được ghi vào máy. Thử lưu lại, hoặc bỏ ảnh này và chụp lại.",
                    confirmLabel = "Thử lưu lại",
                    onConfirm = {
                        observation?.let { picked ->
                            viewModel.onPhotoCaptured(
                                fileToPreview,
                                picked.wireValue,
                                luxCardViewModel.recordedReading,
                                onSaved,
                            )
                        }
                    },
                    onDismiss = {
                        isSaving = false
                        closePreview()
                    },
                    dismissLabel = "Bỏ ảnh",
                )
            }
            unrecordedLuxChoice?.let { picked ->
                LuxConfirmDialog(
                    title = "Chưa ghi nhận số lux",
                    message =
                        "Số lux đang đo sẽ không được lưu kèm ảnh. " +
                            "Bấm Đo tiếp rồi Ghi nhận, hoặc lưu không kèm số đo.",
                    confirmLabel = "Lưu không kèm số đo",
                    dismissLabel = "Đo tiếp",
                    onConfirm = {
                        unrecordedLuxChoice = null
                        save(picked)
                    },
                    onDismiss = { unrecordedLuxChoice = null },
                )
            }
            locationIssue?.let { issue ->
                LocationIssueDialog(
                    issue = issue,
                    discardLabel = "Bỏ ảnh",
                    onRetry = ::retryLocation,
                    onDiscard = {
                        isSaving = false
                        closePreview()
                    },
                )
            }
        } else {
            Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                LuxLoadingRegion(description = "Đang mở camera", modifier = Modifier.align(Alignment.Center)) {
                    CircularProgressIndicator()
                }
            }
        }
    }
}

@Composable
private fun PolePhotoPreview(
    file: File,
    title: String,
    overline: String?,
    progress: Float?,
    fromGallery: Boolean,
    luxStep: (@Composable () -> Unit)?,
    notices: (@Composable () -> Unit)?,
    isSaving: Boolean,
    luxDone: Boolean,
    retakeLabel: String,
    onObserve: (Observation) -> Unit,
    onRetake: () -> Unit,
    onClose: () -> Unit,
) {
    var viewing by remember { mutableStateOf(false) }
    CaptureReviewScaffold(
        poleLabel = title,
        overline = overline,
        progress = progress,
        chip =
            if (fromGallery) {
                CaptureMediaChip(Icons.Rounded.PhotoLibrary, "Ảnh từ thư viện")
            } else {
                CaptureMediaChip(Icons.Rounded.PhotoCamera, "Ảnh lúc ${formatClockTime(file.lastModified())}")
            },
        isSaving = isSaving,
        retakeLabel = retakeLabel,
        onRetake = onRetake,
        onClose = onClose,
        onExpand = { viewing = true },
        media = {
            AsyncImage(
                model = file,
                contentDescription = "Ảnh cột đèn vừa chụp",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        },
        panel = {
            CaptureReviewPanel(
                luxStep = luxStep,
                notices = notices,
                luxDone = luxDone,
                choices = { step -> ObservationActions(isSaving, onObserve, stepNumber = step) },
            )
        },
    )
    if (viewing) {
        PhotoViewerDialog(filePath = file.path, onDismiss = { viewing = false })
    }
}
