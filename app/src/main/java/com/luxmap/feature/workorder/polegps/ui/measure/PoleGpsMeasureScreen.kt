package com.luxmap.feature.workorder.polegps.ui.measure

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxBottomSheet
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.core.ui.components.LuxChildTopBar
import com.luxmap.core.ui.components.LuxConfirmDialog
import com.luxmap.core.ui.components.LuxEmptyState
import com.luxmap.core.ui.components.LuxErrorState
import com.luxmap.core.ui.components.LuxSecondaryButton
import com.luxmap.core.ui.components.PrimaryButton
import com.luxmap.feature.survey.ui.polephoto.PhotoViewerDialog
import com.luxmap.feature.survey.ui.polephoto.PoleMediaPreviewFrame
import com.luxmap.feature.survey.ui.polephoto.galleryTimeNoticeMessage
import com.luxmap.feature.survey.ui.polephoto.rememberImageAspectRatio
import com.luxmap.feature.workorder.polegps.data.CorridorCheck
import com.luxmap.feature.workorder.polegps.data.GpsFix
import com.luxmap.feature.workorder.polegps.data.ObservedLampState
import com.luxmap.feature.workorder.polegps.data.POLE_SHIFT_WARNING_METRES
import com.luxmap.feature.workorder.polegps.data.ROUTE_CORRIDOR_METRES
import com.luxmap.feature.workorder.polegps.ui.corridorPreviewLabel
import com.luxmap.feature.workorder.polegps.ui.poleShiftWarning
import java.io.File
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SAMPLE_TIME_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss").withZone(ZoneId.systemDefault())

@Composable
fun PoleGpsMeasureRoute(
    onBack: () -> Unit,
    viewModel: PoleGpsMeasureViewModel = hiltViewModel(),
    initialSource: String? = null,
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    var pendingPath by rememberSaveable { mutableStateOf<String?>(null) }
    val draft by viewModel.draft.collectAsState()
    val completed by viewModel.completed.collectAsState()
    val oldPhotoWarning by viewModel.oldPhotoWarning.collectAsState()
    val previewFile = draft?.takeIf { it.phase in setOf(PhotoPhase.REVIEW, PhotoPhase.REJECTED) }?.let { File(it.path) }
    LaunchedEffect(viewModel, draft?.path) {
        viewModel.resumePreparation(context.applicationContext.contentResolver)
        if (draft != null) viewModel.onPermissionGranted()
    }
    LaunchedEffect(completed) { if (completed) onBack() }
    var hasLocationPermission by rememberSaveable { mutableStateOf(false) }
    val isSaving by viewModel.isSaving.collectAsState()
    val cameraPhoto by viewModel.cameraPhoto.collectAsState()
    val cameraSaveFailed by viewModel.cameraSaveFailed.collectAsState()
    val confirmation by viewModel.pendingConfirmation.collectAsState()
    val corridorWarning by viewModel.pendingCorridor.collectAsState()
    LocationWatchingEffect(hasLocationPermission, viewModel)
    val locationMissing by viewModel.locationMissing.collectAsState()
    var hasRequestedPermissions by rememberSaveable { mutableStateOf(false) }
    var photoSource by rememberSaveable { mutableStateOf<PhotoSource?>(null) }
    var galleryError by rememberSaveable { mutableStateOf<String?>(null) }
    val galleryFix by viewModel.galleryFix.collectAsState()
    val galleryRejection by viewModel.galleryRejection.collectAsState()
    val acceptsLampState by viewModel.acceptsLampState.collectAsState()
    val mayKeepPosition by viewModel.mayKeepPosition.collectAsState()
    val keepPosition by viewModel.keepPosition.collectAsState()
    val keepsPosition = mayKeepPosition && keepPosition
    val lampState by viewModel.lampState.collectAsState()
    val fromGallery = draft?.gallery ?: (photoSource == PhotoSource.GALLERY)

    val openDocumentLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) {
                onBack()
                return@rememberLauncherForActivityResult
            }
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            viewModel.beginGalleryImport(viewModel.outputFile(context.filesDir), uri)
        }

    val mediaLocationLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                openDocumentLauncher.launch(arrayOf("image/*"))
            } else {
                galleryError = "Cần cho phép LuxMap đọc vị trí trong ảnh để lấy GPS từ thư viện."
            }
        }

    fun launchGallery() {
        viewModel.clearLampState()
        galleryError = null
        val needsPermission =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_MEDIA_LOCATION) !=
                PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            mediaLocationLauncher.launch(Manifest.permission.ACCESS_MEDIA_LOCATION)
        } else {
            openDocumentLauncher.launch(arrayOf("image/*"))
        }
    }

    fun pickAnotherGalleryPhoto() {
        viewModel.dismissGalleryRejection()
        viewModel.dismissWarning()
        viewModel.discardDraft()
        launchGallery()
    }

    val takePictureLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            val file = pendingPath?.let(::File)
            pendingPath = null
            if (success && file != null) {
                // TakePicture reports completion, so this is the earliest available capture timestamp.
                viewModel.onCameraPhotoReturned(file, hasLocationPermission, prepareForUpload = true)
            } else {
                onBack()
            }
        }

    fun launchCamera() {
        viewModel.clearCameraPhoto()
        viewModel.clearLampState()
        val file = viewModel.outputFile(context.filesDir)
        pendingPath = file.absolutePath
        if (hasLocationPermission) viewModel.startWatchingLocation()
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            takePictureLauncher.launch(uri)
        } catch (_: Exception) {
            pendingPath = null
            viewModel.onCameraFailure()
        }
    }

    // CAMERA is a hard requirement here - some OEM camera apps (confirmed on a real Samsung
    // device) deny the ACTION_IMAGE_CAPTURE intent with a SecurityException, crashing the whole
    // process, when the calling app does not hold this permission itself. ACCESS_FINE_LOCATION
    // is requested too; a camera photo without a fresh fix must be retaken.
    val permissionsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            hasLocationPermission = result[Manifest.permission.ACCESS_FINE_LOCATION] == true
            if (result[Manifest.permission.CAMERA] == true && hasLocationPermission) {
                viewModel.onPermissionGranted()
                launchCamera()
            } else {
                viewModel.onPermissionDenied()
            }
        }

    fun requestPermissionsAndStart() {
        val cameraGranted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasLocationPermission =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        when {
            cameraGranted && hasLocationPermission -> {
                viewModel.onPermissionGranted()
                launchCamera()
            }
            hasRequestedPermissions -> viewModel.onPermissionDenied()
            else -> {
                hasRequestedPermissions = true
                permissionsLauncher.launch(
                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION),
                )
            }
        }
    }

    var sourceStarted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(initialSource) {
        if (sourceStarted || draft != null || photoSource != null) return@LaunchedEffect
        when (initialSource) {
            POLE_GPS_SOURCE_CAMERA -> {
                sourceStarted = true
                photoSource = PhotoSource.CAMERA
                requestPermissionsAndStart()
            }
            POLE_GPS_SOURCE_GALLERY -> {
                sourceStarted = true
                photoSource = PhotoSource.GALLERY
                viewModel.onPermissionGranted()
                launchGallery()
            }
        }
    }

    fun retryPermissions() {
        val cameraGranted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasLocationPermission =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (cameraGranted && hasLocationPermission) {
            viewModel.onPermissionGranted()
            launchCamera()
        } else {
            permissionsLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION))
        }
    }

    fun retakeCameraPhoto() {
        viewModel.discardDraft()
        launchCamera()
    }

    var waitingForGps by rememberSaveable { mutableStateOf(false) }
    val liveFix by viewModel.currentFix.collectAsState()
    LaunchedEffect(waitingForGps, liveFix) {
        if (waitingForGps && viewModel.hasFreshLocation()) {
            waitingForGps = false
            retakeCameraPhoto()
        }
    }

    fun retakeWhenGpsIsReady() {
        viewModel.startWatchingLocation()
        if (viewModel.hasFreshLocation()) retakeCameraPhoto() else waitingForGps = true
    }

    val retryLocationLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            hasLocationPermission = granted
            if (granted) retakeWhenGpsIsReady()
        }

    fun retryLocation() {
        hasLocationPermission =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (hasLocationPermission) {
            retakeWhenGpsIsReady()
        } else {
            retryLocationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun discardPhoto() {
        viewModel.discardDraft()
        onBack()
    }

    val fileToPreview = previewFile
    if (fileToPreview != null) {
        val shownFix =
            if (fromGallery) galleryFix else cameraPhoto?.takeIf { it.filePath == fileToPreview.absolutePath }?.fix
        PhotoPreview(
            file = fileToPreview,
            poleLabel = (state as? PoleGpsMeasureUiState.Success)?.poleLabel ?: "Cột đèn",
            onClose = ::discardPhoto,
            isSaving = isSaving,
            fix = shownFix,
            contextError = (state as? PoleGpsMeasureUiState.Error)?.message,
            onRetryContext = viewModel::loadMeasurementContext,
            confirmEnabled =
                state is PoleGpsMeasureUiState.Success && shownFix != null && oldPhotoWarning == null &&
                    (!keepsPosition || lampState != null),
            onConfirm = {
                if (fromGallery) {
                    viewModel.confirmGalleryPhoto()
                } else {
                    viewModel.confirmCameraPhoto(fileToPreview) {}
                }
            },
            onRetake = {
                if (fromGallery) {
                    pickAnotherGalleryPhoto()
                } else {
                    retakeCameraPhoto()
                }
            },
            corridor = shownFix?.takeUnless { keepsPosition }?.let(viewModel::corridorFor),
            stored = (state as? PoleGpsMeasureUiState.Success)?.previous?.let { it.lat to it.lng },
            shiftM = shownFix?.let(viewModel::shiftFromStored),
            retakeLabel = if (fromGallery) "Chọn ảnh khác" else "Chụp lại",
            fromGallery = fromGallery,
            acceptsLampState = acceptsLampState,
            mayKeepPosition = mayKeepPosition,
            keepPosition = keepPosition,
            onKeepPositionChanged = viewModel::onKeepPositionChanged,
            lampState = lampState,
            onLampStateSelected = viewModel::onLampStateSelected,
        )
        oldPhotoWarning?.let { notice ->
            LuxConfirmDialog(
                title = "Ảnh đã chụp hơn 24 giờ",
                message = galleryTimeNoticeMessage(notice, "ảnh"),
                confirmLabel = "Vẫn dùng ảnh này",
                onConfirm = viewModel::acceptOldPhoto,
                onDismiss = ::pickAnotherGalleryPhoto,
                dismissLabel = "Chọn ảnh khác",
            )
        }
        if (!fromGallery && draft?.phase == PhotoPhase.REJECTED) {
            LuxConfirmDialog(
                title = "Không dùng được ảnh này",
                message = draft?.error.orEmpty(),
                confirmLabel = "Chụp lại",
                onConfirm = ::retakeCameraPhoto,
                onDismiss = ::discardPhoto,
                dismissLabel = "Bỏ ảnh",
            )
        }
        galleryRejection?.let { reason ->
            LuxConfirmDialog(
                title = "Không dùng được ảnh này",
                message = reason,
                confirmLabel = "Chọn ảnh khác",
                onConfirm = ::pickAnotherGalleryPhoto,
                onDismiss = {
                    viewModel.dismissGalleryRejection()
                    discardPhoto()
                },
                dismissLabel = "Bỏ ảnh",
            )
        }
        confirmation?.let { candidate ->
            LowAccuracyConfirmation(
                fix = candidate,
                onConfirm = viewModel::confirmLowAccuracy,
                onRetry = ::retakeCameraPhoto,
                onDismissRequest = viewModel::dismissWarning,
            )
        }
        corridorWarning?.let { outside ->
            LuxConfirmDialog(
                title = "Vị trí ngoài hành lang tuyến",
                message =
                    "Vị trí đo cách tuyến %.1f m, vượt %.0f m. ".format(
                        Locale.ROOT,
                        outside.distanceM,
                        ROUTE_CORRIDOR_METRES,
                    ) + "Quản lý có thể trả lại báo cáo. Hãy đứng sát cột rồi đo lại nếu có thể.",
                confirmLabel = "Vẫn lưu vị trí này",
                onConfirm = viewModel::confirmOutsideCorridor,
                onDismiss = {
                    if (fromGallery) {
                        pickAnotherGalleryPhoto()
                    } else {
                        retakeCameraPhoto()
                    }
                },
                dismissLabel = if (fromGallery) "Chọn ảnh khác" else "Chụp lại",
                onDismissRequest = viewModel::dismissWarning,
            )
        }
        if (locationMissing && !fromGallery) {
            LuxConfirmDialog(
                title = "Chưa lấy được vị trí",
                message =
                    if (waitingForGps) {
                        "Đang chờ GPS để mở camera…"
                    } else {
                        "Hãy đứng sát cột, bật định vị và chờ GPS rồi chụp lại."
                    },
                confirmLabel = "Chụp lại",
                onConfirm = ::retryLocation,
                onDismiss = ::discardPhoto,
                dismissLabel = "Bỏ ảnh",
            )
        }
        if (cameraSaveFailed && !fromGallery) {
            LuxConfirmDialog(
                title = "Không lưu được ảnh",
                message = "Hãy thử lưu lại ảnh và tọa độ đã đo.",
                confirmLabel = "Thử lại",
                onConfirm = { viewModel.confirmCameraPhoto(fileToPreview) {} },
                onDismiss = ::discardPhoto,
                dismissLabel = "Bỏ ảnh",
            )
        }
    } else if (photoSource == null && draft == null && initialSource == null) {
        PhotoSourceChooser(
            onBack = onBack,
            onCamera = {
                photoSource = PhotoSource.CAMERA
                requestPermissionsAndStart()
            },
            onGallery = {
                photoSource = PhotoSource.GALLERY
                viewModel.onPermissionGranted()
                launchGallery()
            },
        )
    } else {
        PoleGpsMeasureContent(
            state = state,
            onBack = onBack,
            onRetryPermission = if (fromGallery) ::launchGallery else ::retryPermissions,
            openingLabel =
                if (fromGallery || initialSource == POLE_GPS_SOURCE_GALLERY) {
                    "Đang mở thư viện ảnh..."
                } else {
                    "Đang mở camera..."
                },
        )
        galleryError?.let { message ->
            LuxConfirmDialog(
                title = "Chưa chọn được ảnh",
                message = message,
                confirmLabel = "Thử lại",
                onConfirm = ::launchGallery,
                onDismiss = onBack,
                dismissLabel = "Quay lại",
            )
        }
    }
}

private enum class PhotoSource { CAMERA, GALLERY }

const val POLE_GPS_SOURCE_CAMERA = "camera"
const val POLE_GPS_SOURCE_GALLERY = "gallery"

private const val GALLERY_ORIGINAL_NOTE =
    "Ảnh thư viện phải là ảnh gốc có vị trí GPS. Ảnh gửi qua ứng dụng chat thường đã mất vị trí."

@Composable
fun PoleGpsSourceSheet(
    poleLabel: String,
    onDismiss: () -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
) {
    LuxBottomSheet(
        title = "Đo GPS cột $poleLabel",
        onDismiss = onDismiss,
        contentModifier = Modifier.testTag("pole_gps_source_sheet"),
    ) {
        Text(
            text = "Lấy vị trí cột từ ảnh chụp mới hoặc từ ảnh gốc có sẵn trong máy.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PrimaryButton(text = "Chụp ảnh", onClick = onCamera, modifier = Modifier.fillMaxWidth())
        LuxSecondaryButton(text = "Chọn từ thư viện", onClick = onGallery, modifier = Modifier.fillMaxWidth())
        Text(
            text = GALLERY_ORIGINAL_NOTE,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PhotoSourceChooser(
    onBack: () -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LuxChildTopBar(title = "Đo GPS cột", onBack = onBack, titleMaxLines = 1)
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                text = "Lấy vị trí cột từ ảnh chụp mới hoặc từ ảnh gốc có sẵn trong máy.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PrimaryButton(
                text = "Chụp ảnh",
                onClick = onCamera,
                modifier = Modifier.fillMaxWidth(),
            )
            LuxSecondaryButton(
                text = "Chọn từ thư viện",
                onClick = onGallery,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = GALLERY_ORIGINAL_NOTE,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun PoleGpsMeasureContent(
    state: PoleGpsMeasureUiState,
    onBack: () -> Unit,
    onRetryPermission: () -> Unit,
    openingLabel: String = "Đang mở camera...",
) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val title = if (state is PoleGpsMeasureUiState.Success) state.poleLabel else "Chụp ảnh cột đèn"
        LuxChildTopBar(title = title, onBack = onBack)
        when (state) {
            PoleGpsMeasureUiState.Loading -> PreparingMessage("Đang chuẩn bị chụp ảnh...")
            PoleGpsMeasureUiState.Empty ->
                LuxEmptyState(
                    title = "Không tìm thấy cột",
                    message = "Cột này không thuộc lệnh này.",
                    actionLabel = "Quay lại",
                    onAction = onBack,
                )
            is PoleGpsMeasureUiState.Error ->
                LuxErrorState(
                    onRetry = onRetryPermission,
                    title = "Chưa chụp được ảnh",
                    message = state.message,
                )
            is PoleGpsMeasureUiState.Success -> PreparingMessage(openingLabel)
        }
    }
}

@Composable
private fun PreparingMessage(text: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        Text(text = text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
internal fun PhotoPreview(
    file: File,
    poleLabel: String,
    isSaving: Boolean,
    fix: GpsFix?,
    onConfirm: () -> Unit,
    onRetake: () -> Unit,
    onClose: () -> Unit,
    confirmEnabled: Boolean = true,
    contextError: String? = null,
    onRetryContext: (() -> Unit)? = null,
    corridor: CorridorCheck? = null,
    stored: Pair<Double?, Double?>? = null,
    shiftM: Double? = null,
    retakeLabel: String = "Chụp lại",
    fromGallery: Boolean = false,
    acceptsLampState: Boolean = false,
    mayKeepPosition: Boolean = false,
    keepPosition: Boolean = false,
    onKeepPositionChanged: (Boolean) -> Unit = {},
    lampState: ObservedLampState? = null,
    onLampStateSelected: (ObservedLampState?) -> Unit = {},
) {
    val keepsPosition = mayKeepPosition && keepPosition
    var viewing by remember { mutableStateOf(false) }
    if (viewing) PhotoViewerDialog(filePath = file.path, onDismiss = { viewing = false })
    val aspectRatio by rememberImageAspectRatio(file)
    PoleMediaPreviewFrame(
        poleId = poleLabel,
        isSaving = isSaving,
        retakeLabel = retakeLabel,
        confirmLabel = "Dùng ảnh này",
        confirmEnabled = confirmEnabled,
        onClose = onClose,
        onRetake = onRetake,
        onConfirm = onConfirm,
        onExpand = { viewing = true },
        mediaAspectRatio = aspectRatio,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (contextError != null) {
                    LuxBanner(
                        message = contextError,
                        tone = LuxBannerTone.ERROR,
                        actionLabel = "Thử tải lại",
                        onAction = onRetryContext,
                    )
                }
                if (mayKeepPosition) KeepPositionCard(keepPosition, onKeepPositionChanged, enabled = !isSaving)
                if (acceptsLampState) {
                    LampStateCard(lampState, onLampStateSelected, enabled = !isSaving, required = keepsPosition)
                }
                MeasurementSummary(fix, corridor, stored, shiftM, keepsPosition, fromGallery)
            }
        },
    ) {
        AsyncImage(
            model = file,
            contentDescription = if (fromGallery) "Ảnh cột đèn chọn từ thư viện" else "Ảnh cột đèn vừa chụp",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun MeasurementSummary(
    fix: GpsFix?,
    corridor: CorridorCheck?,
    stored: Pair<Double?, Double?>?,
    shiftM: Double?,
    keepsPosition: Boolean,
    fromGallery: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        if (corridor is CorridorCheck.Outside) {
            LuxBanner(message = corridorPreviewLabel(corridor), tone = LuxBannerTone.WARNING)
        }
        if (!keepsPosition && shiftM != null && shiftM > POLE_SHIFT_WARNING_METRES) {
            LuxBanner(message = poleShiftWarning(shiftM), tone = LuxBannerTone.WARNING)
        }
        LuxCard(contentPadding = PaddingValues(Spacing.md)) {
            val (storedLat, storedLng) = stored ?: (null to null)
            if (storedLat != null && storedLng != null) {
                MeasurementRow("Vị trí cũ", "%.6f, %.6f".format(Locale.ROOT, storedLat, storedLng))
            }
            if (keepsPosition) {
                if (fromGallery) {
                    fix?.let { MeasurementRow("Thời gian chụp", SAMPLE_TIME_FORMAT.format(it.capturedAt)) }
                }
                return@LuxCard
            }
            fix?.let {
                MeasurementRow("Vị trí mới (ảnh)", "%.6f, %.6f".format(Locale.ROOT, it.lat, it.lng))
            }
            shiftM?.let { MeasurementRow("Cách vị trí cũ", "%.1f m".format(Locale.ROOT, it)) }
            fix?.let {
                if (fromGallery) {
                    MeasurementRow("Thời gian chụp", SAMPLE_TIME_FORMAT.format(it.capturedAt))
                } else {
                    MeasurementRow("Thời gian mẫu", SAMPLE_TIME_FORMAT.format(it.capturedAt))
                }
            }
            if (corridor != null && corridor !is CorridorCheck.Outside) {
                MeasurementRow("Hành lang tuyến", corridorPreviewLabel(corridor))
            }
        }
    }
}

@Composable
private fun MeasurementRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun LocationWatchingEffect(
    fineLocationGranted: Boolean,
    viewModel: PoleGpsMeasureViewModel,
) {
    LaunchedEffect(fineLocationGranted, viewModel) {
        if (fineLocationGranted) viewModel.startWatchingLocation() else viewModel.stopWatchingLocation(forgetFix = true)
    }
    DisposableEffect(viewModel) {
        onDispose { viewModel.stopWatchingLocation() }
    }
}

@Composable
internal fun LowAccuracyConfirmation(
    fix: GpsFix,
    onConfirm: () -> Unit,
    onRetry: () -> Unit,
    onDismissRequest: () -> Unit = onRetry,
) {
    LuxConfirmDialog(
        title = "Sai số GPS lớn",
        message =
            "Sai số GPS: ±%.1f m\nThời gian mẫu: %s\n".format(Locale.ROOT, fix.accuracyM ?: 0.0, fix.capturedAt) +
                "Có thể chờ tín hiệu tốt hơn rồi chụp lại, hoặc xác nhận lưu vị trí này.",
        confirmLabel = "Vẫn lưu vị trí này",
        onConfirm = onConfirm,
        onDismiss = onRetry,
        dismissLabel = "Đo lại",
        onDismissRequest = onDismissRequest,
    )
}
