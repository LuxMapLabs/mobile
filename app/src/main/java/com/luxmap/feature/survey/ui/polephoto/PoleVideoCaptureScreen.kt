package com.luxmap.feature.survey.ui.polephoto

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.luxmap.core.camera.readVideoOrigin
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LuxConfirmDialog
import com.luxmap.core.ui.components.LuxLoadingRegion
import com.luxmap.feature.profile.ui.luxmeter.LuxMeterPairingViewModel
import com.luxmap.feature.profile.ui.luxmeter.hasLuxMeterPermissions
import com.luxmap.feature.survey.ui.polephoto.lux.LuxCardUiState
import com.luxmap.feature.survey.ui.polephoto.lux.LuxCardViewModel
import com.luxmap.feature.survey.ui.polephoto.lux.LuxMeasureSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_DURATION_LIMIT_SECONDS = 30

// MediaStore.ACTION_VIDEO_CAPTURE via a custom contract, because the stock
// ActivityResultContracts.CaptureVideo() has no way to set EXTRA_DURATION_LIMIT. Same shape
// (createIntent/parseResult, FLAG_GRANT_*_URI_PERMISSION) as AOSP's own TakePicture() contract.
private class CaptureVideoWithDurationLimit(
    private val durationLimitSeconds: Int,
) : ActivityResultContract<Uri, Boolean>() {
    override fun createIntent(
        context: Context,
        input: Uri,
    ): Intent =
        Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, input)
            putExtra(MediaStore.EXTRA_DURATION_LIMIT, durationLimitSeconds)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }

    override fun parseResult(
        resultCode: Int,
        intent: Intent?,
    ): Boolean = resultCode == Activity.RESULT_OK
}

internal fun readVideoDurationMs(file: File): Long {
    val retriever = MediaMetadataRetriever()
    return try {
        runCatching {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        }.getOrNull() ?: 0L
    } finally {
        retriever.release()
    }
}

@Composable
fun PoleVideoCaptureRoute(
    poleId: String,
    source: PoleVideoCaptureSource = PoleVideoCaptureSource.CAMERA,
    onDone: () -> Unit,
    onSaved: () -> Unit = onDone,
    viewModel: PoleVideoCaptureViewModel = hiltViewModel(),
    luxCardViewModel: LuxCardViewModel = hiltViewModel(),
    luxPairingViewModel: LuxMeterPairingViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingFile by rememberSaveable(stateSaver = CaptureFileSaver) { mutableStateOf<File?>(null) }
    var previewFile by rememberSaveable(stateSaver = CaptureFileSaver) { mutableStateOf<File?>(null) }
    var pendingGalleryUri by rememberSaveable { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var observation by rememberSaveable { mutableStateOf<Observation?>(null) }
    var unrecordedLuxChoice by rememberSaveable { mutableStateOf<Observation?>(null) }
    val luxState by luxCardViewModel.uiState.collectAsState()
    val luxPending = luxState is LuxCardUiState.Live || luxState == LuxCardUiState.Connecting

    var hasRequestedPermissions by rememberSaveable { mutableStateOf(false) }
    var captureRequested by rememberSaveable { mutableStateOf(false) }
    val locationIssue by viewModel.locationIssue.collectAsState()
    val locating by viewModel.locating.collectAsState()
    val saveFailed by viewModel.saveFailed.collectAsState()
    val galleryLocationMissing by viewModel.galleryLocationMissing.collectAsState()
    val galleryTimeNotice by viewModel.galleryTimeNotice.collectAsState()
    val showGalleryNotices =
        source != PoleVideoCaptureSource.CAMERA && (galleryLocationMissing || galleryTimeNotice != null)
    val progress by viewModel.progress.collectAsState()
    val pole by viewModel.pole.collectAsState()

    val captureVideoLauncher =
        rememberLauncherForActivityResult(CaptureVideoWithDurationLimit(MAX_DURATION_LIMIT_SECONDS)) { success ->
            val file = pendingFile
            if (success && file != null) {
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
        val copied = copyGalleryImageToFile(context.contentResolver.openInputStream(android.net.Uri.parse(uri)), file)
        if (copied) {
            viewModel.onGalleryOrigin(readVideoOrigin(file))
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
        if (source == PoleVideoCaptureSource.GALLERY) {
            previewFile?.takeIf(File::isFile)?.let { viewModel.onGalleryOrigin(readVideoOrigin(it)) }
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
        captureVideoLauncher.launch(uri)
    }

    fun launchGalleryPicker() {
        viewModel.resetSavedCapture()
        pickMediaLauncher.launch(arrayOf("video/*"))
    }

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
                viewModel.onVideoCaptured(file, picked.wireValue, luxCardViewModel.recordedReading, onSaved)
            }
        }

    fun retryLocation() {
        val file = previewFile ?: return
        val picked = observation ?: return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.onVideoCaptured(file, picked.wireValue, luxCardViewModel.recordedReading, onSaved)
        } else {
            retryLocationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.prefetchLocation()
        if (captureRequested || previewFile != null) return@LaunchedEffect
        captureRequested = true
        when (source) {
            PoleVideoCaptureSource.CAMERA -> {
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
            PoleVideoCaptureSource.GALLERY -> {
                if (hasRequestedPermissions) {
                    launchGalleryPicker()
                } else {
                    hasRequestedPermissions = true
                    locationPermissionLauncher.launch(galleryPermissions())
                }
            }
        }
    }

    LuxMapTheme(forceDark = true) {
        val fileToPreview = previewFile
        if (fileToPreview != null) {
            fun save(picked: Observation) {
                observation = picked
                isSaving = true
                viewModel.onVideoCaptured(fileToPreview, picked.wireValue, luxCardViewModel.recordedReading, onSaved)
            }
            PoleVideoPreview(
                file = fileToPreview,
                poleId = pole?.displayCode ?: poleId,
                overline = captureOverline(progress, pole?.segmentLabel),
                progress = progress.fraction(),
                fromGallery = source == PoleVideoCaptureSource.GALLERY,
                luxStep =
                    if (source == PoleVideoCaptureSource.CAMERA) {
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
                                    GalleryOriginNotices("video", galleryLocationMissing, galleryTimeNotice)
                                }
                            }
                        }
                    } else {
                        null
                    },
                isSaving = isSaving && locationIssue == null && !saveFailed,
                retakeLabel = if (source == PoleVideoCaptureSource.GALLERY) "Chọn video khác" else "Quay lại video",
                luxDone = luxState is LuxCardUiState.Recorded,
                onObserve = { picked -> if (luxPending) unrecordedLuxChoice = picked else save(picked) },
                onRetake = {
                    fileToPreview.delete()
                    previewFile = null
                    when (source) {
                        PoleVideoCaptureSource.CAMERA -> launchCamera()
                        PoleVideoCaptureSource.GALLERY -> launchGalleryPicker()
                    }
                },
                onClose = ::closePreview,
            )
            if (saveFailed) {
                LuxConfirmDialog(
                    title = "Chưa lưu được video",
                    message = "Video và nhãn chưa được ghi vào máy. Thử lưu lại, hoặc bỏ video này và quay lại.",
                    confirmLabel = "Thử lưu lại",
                    onConfirm = {
                        observation?.let { picked ->
                            viewModel.onVideoCaptured(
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
                    dismissLabel = "Bỏ video",
                )
            }
            unrecordedLuxChoice?.let { picked ->
                LuxConfirmDialog(
                    title = "Chưa ghi nhận số lux",
                    message =
                        "Số lux đang đo sẽ không được lưu kèm video. " +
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
                    discardLabel = "Bỏ video",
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
private fun PoleVideoPreview(
    file: File,
    poleId: String,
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
    val context = LocalContext.current
    var durationMs by remember(file) { mutableStateOf<Long?>(null) }
    var sizeBytes by remember(file) { mutableStateOf<Long?>(null) }
    LaunchedEffect(file) {
        durationMs = withContext(Dispatchers.IO) { readVideoDurationMs(file) }
        sizeBytes = withContext(Dispatchers.IO) { file.length() }
    }
    val isValidDuration = durationMs?.let(::isValidPoleVideoDuration) ?: false
    val isValidSize = sizeBytes?.let(::isValidPoleVideoSize) ?: false
    val isReady = durationMs != null && sizeBytes != null
    val isValidForUpload = isValidDuration && isValidSize

    val player =
        remember(file) {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                prepare()
            }
        }
    DisposableEffect(player) {
        onDispose { player.release() }
    }

    val clipLength = durationMs?.let { " · ${formatClipDuration(it)}" }.orEmpty()
    CaptureReviewScaffold(
        poleLabel = poleId,
        overline = overline,
        progress = progress,
        chip =
            if (fromGallery) {
                CaptureMediaChip(Icons.Rounded.VideoLibrary, "Video từ thư viện$clipLength")
            } else {
                CaptureMediaChip(Icons.Rounded.Videocam, "Video$clipLength")
            },
        isSaving = isSaving,
        retakeLabel = retakeLabel,
        onRetake = onRetake,
        onClose = onClose,
        panel = {
            CaptureReviewPanel(
                luxStep = luxStep,
                notices = notices,
                luxDone = luxDone,
                choices = { step ->
                    ObservationActions(
                        isSaving = isSaving,
                        onObserve = onObserve,
                        observeEnabled = isValidForUpload,
                        stepNumber = step,
                    )
                },
            )
        },
        stageWarning =
            if (isReady && !isValidForUpload) {
                if (!isValidDuration) {
                    "Clip quá ngắn hoặc quá dài (cần 3–30 giây). Bấm Quay lại video."
                } else {
                    "Clip quá nặng (tối đa 100MB). Quay lại video ngắn hơn."
                }
            } else {
                null
            },
        media = {
            AndroidView(
                factory = { viewContext -> PlayerView(viewContext).apply { this.player = player } },
                modifier = Modifier.fillMaxSize(),
            )
        },
    )
}
