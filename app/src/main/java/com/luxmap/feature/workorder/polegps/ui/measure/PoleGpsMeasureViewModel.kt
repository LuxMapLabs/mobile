package com.luxmap.feature.workorder.polegps.ui.measure

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luxmap.core.camera.MediaOrigin
import com.luxmap.core.camera.PhotoGpsExif
import com.luxmap.core.camera.PhotoLocationReader
import com.luxmap.core.camera.shrinkPhotoForUpload
import com.luxmap.feature.survey.ui.polephoto.GalleryTimeNotice
import com.luxmap.feature.survey.ui.polephoto.galleryTimeNotice
import com.luxmap.feature.workorder.polegps.data.CorridorCheck
import com.luxmap.feature.workorder.polegps.data.GpsClock
import com.luxmap.feature.workorder.polegps.data.GpsFix
import com.luxmap.feature.workorder.polegps.data.GpsFixQuality
import com.luxmap.feature.workorder.polegps.data.GpsFixSource
import com.luxmap.feature.workorder.polegps.data.ObservedLampState
import com.luxmap.feature.workorder.polegps.data.PoleGpsRepository
import com.luxmap.feature.workorder.polegps.data.PoleReference
import com.luxmap.feature.workorder.polegps.data.corridorCheck
import com.luxmap.feature.workorder.polegps.data.poleShiftMetres
import com.luxmap.feature.workorder.polegps.data.quality
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class PoleGpsMeasureViewModel
    @Inject
    constructor(
        private val savedStateHandle: SavedStateHandle,
        private val repository: PoleGpsRepository,
        private val fixSource: GpsFixSource,
        private val exif: PhotoGpsExif,
        private val photoLocation: PhotoLocationReader,
        private val clock: GpsClock,
        private val preparedPhotoValidator: PreparedPhotoValidator = PreparedPhotoValidator(),
    ) : ViewModel() {
        private val workOrderId: String = checkNotNull(savedStateHandle["workOrderId"])
        private val poleId: String = checkNotNull(savedStateHandle["poleId"])
        private val _state = MutableStateFlow<PoleGpsMeasureUiState>(PoleGpsMeasureUiState.Loading)
        val state: StateFlow<PoleGpsMeasureUiState> = _state.asStateFlow()
        private val _currentFix = MutableStateFlow<GpsFix?>(null)
        val currentFix: StateFlow<GpsFix?> = _currentFix.asStateFlow()
        private val _cameraPhoto = MutableStateFlow<CameraPhotoSample?>(null)
        internal val cameraPhoto: StateFlow<CameraPhotoSample?> = _cameraPhoto.asStateFlow()
        private val _cameraSaveFailed = MutableStateFlow(false)
        val cameraSaveFailed: StateFlow<Boolean> = _cameraSaveFailed.asStateFlow()
        private var contextJob: Job? = null
        private var locationJob: Job? = null
        private var captureJob: Job? = null
        private val _pendingConfirmation = MutableStateFlow<GpsFix?>(null)
        val pendingConfirmation: StateFlow<GpsFix?> = _pendingConfirmation.asStateFlow()
        private val _pendingCorridor = MutableStateFlow<CorridorCheck.Outside?>(null)
        val pendingCorridor: StateFlow<CorridorCheck.Outside?> = _pendingCorridor.asStateFlow()
        private var pendingCorridorFix: GpsFix? = null
        private val _isSaving = MutableStateFlow(false)
        val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()
        private var pendingPhoto: File? = null
        private var pendingDone: (() -> Unit)? = null
        private var savedPhoto: String? = null
        private val _locationMissing = MutableStateFlow(false)
        val locationMissing: StateFlow<Boolean> = _locationMissing.asStateFlow()
        private val _galleryFix = MutableStateFlow<GpsFix?>(null)
        val galleryFix: StateFlow<GpsFix?> = _galleryFix.asStateFlow()
        private val _galleryRejection = MutableStateFlow<String?>(null)
        val galleryRejection: StateFlow<String?> = _galleryRejection.asStateFlow()

        private val _acceptsLampState = MutableStateFlow(false)
        val acceptsLampState: StateFlow<Boolean> = _acceptsLampState.asStateFlow()
        private val _mayKeepPosition = MutableStateFlow(false)

        // PG-24: the pole had a position, so the engineer may keep it and report only the lamp state.
        val mayKeepPosition: StateFlow<Boolean> = _mayKeepPosition.asStateFlow()
        val keepPosition: StateFlow<Boolean> = savedStateHandle.getStateFlow(KEEP_POSITION_KEY, false)
        val lampState: StateFlow<ObservedLampState?> =
            savedStateHandle.getStateFlow<ObservedLampState?>(LAMP_STATE_KEY, null)

        internal val draft = savedStateHandle.getStateFlow<MeasurePhotoDraft?>("photoDraft", null)
        internal val completed = savedStateHandle.getStateFlow("photoCompleted", false)
        private var importJob: Job? = null
        private val _oldPhotoWarning = MutableStateFlow<GalleryTimeNotice.Old?>(null)
        internal val oldPhotoWarning = _oldPhotoWarning.asStateFlow()

        init {
            draft.value?.let { restored ->
                if (restored.phase != PhotoPhase.COPY && !File(restored.path).isFile) {
                    reject(restored, "Không tìm thấy ảnh đã chọn.")
                } else if (restored.phase == PhotoPhase.REVIEW) {
                    viewModelScope.launch {
                        val valid = preparedPhotoValidator.canDecode(File(restored.path))
                        if (draft.value != restored) return@launch
                        if (valid) applyDraft(restored) else reject(restored, "Không đọc được ảnh này.")
                    }
                } else {
                    applyDraft(restored)
                }
            }
            loadMeasurementContext()
        }

        fun onLampStateSelected(state: ObservedLampState?) {
            if (_isSaving.value) return
            savedStateHandle[LAMP_STATE_KEY] = state
        }

        fun clearLampState() {
            savedStateHandle[LAMP_STATE_KEY] = null
        }

        fun onKeepPositionChanged(keep: Boolean) {
            if (_isSaving.value) return
            savedStateHandle[KEEP_POSITION_KEY] = keep
        }

        // A kept position is not moved, so the corridor does not apply and the lamp state is all that is reported.
        private fun keepsPosition(): Boolean = _mayKeepPosition.value && keepPosition.value

        private fun applyDraft(value: MeasurePhotoDraft) {
            savedStateHandle["photoDraft"] = value
            val valid = value.phase == PhotoPhase.REVIEW
            pendingPhoto = File(value.path)
            _galleryFix.value = value.fix.takeIf { value.gallery && valid }
            _galleryRejection.value = value.error.takeIf { value.gallery }
            _cameraPhoto.value =
                if (value.gallery) null else CameraPhotoSample(value.path, value.fix, value.returnedAtNanos)
            _locationMissing.value = !value.gallery && valid && value.fix == null
            _oldPhotoWarning.value = null
            val fix = _galleryFix.value
            if (fix != null && !value.oldPhotoAccepted) {
                _oldPhotoWarning.value =
                    galleryTimeNotice(
                        MediaOrigin(fix.lat, fix.lng, fix.capturedAt),
                        clock.now(),
                    ) as? GalleryTimeNotice.Old
            }
        }

        internal fun acceptOldPhoto() {
            draft.value?.takeIf { _oldPhotoWarning.value != null }?.let {
                applyDraft(it.copy(oldPhotoAccepted = true))
            }
        }

        private fun reject(
            value: MeasurePhotoDraft,
            message: String,
        ) {
            applyDraft(value.copy(phase = PhotoPhase.REJECTED, error = message, fix = null))
        }

        internal fun beginGalleryImport(
            file: File,
            uri: Uri,
        ) {
            discardDraft()
            stopWatchingLocation()
            applyDraft(MeasurePhotoDraft(file.absolutePath, true, PhotoPhase.COPY, uri.toString()))
        }

        internal fun resumePreparation(resolver: ContentResolver) {
            val initial = draft.value ?: return
            if (initial.phase == PhotoPhase.REVIEW && !File(initial.path).isFile) {
                reject(initial, "Không tìm thấy ảnh đã chọn.")
                return
            }
            if (initial.phase !in setOf(PhotoPhase.COPY, PhotoPhase.PREPARE) || importJob?.isActive == true) return
            importJob =
                viewModelScope.launch {
                    val file = File(initial.path)
                    try {
                        if (initial.phase == PhotoPhase.COPY) {
                            val uri = Uri.parse(initial.uri)
                            val original = File(initial.path + ".original")
                            try {
                                withContext(Dispatchers.IO) {
                                    if (!original.isFile) {
                                        val part = File(initial.path + ".part")
                                        try {
                                            checkNotNull(resolver.openInputStream(uri)).use { input ->
                                                part.outputStream().use { input.copyTo(it) }
                                            }
                                            check(part.renameTo(original))
                                        } finally {
                                            part.delete()
                                        }
                                    }
                                    original.copyTo(file, overwrite = true)
                                }
                                if (draft.value != initial) return@launch
                                readGallery(file, PhotoPhase.PREPARE)
                            } finally {
                                runCatching {
                                    resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                            }
                        }
                        val preparing = draft.value ?: return@launch
                        if (preparing.path != initial.path || preparing.phase != PhotoPhase.PREPARE) return@launch
                        val ready = shrinkPhotoForUpload(file)
                        if (draft.value != preparing) return@launch
                        if (ready) {
                            applyDraft(preparing.copy(phase = PhotoPhase.REVIEW))
                        } else {
                            reject(preparing, "Không đọc được ảnh này.")
                        }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        draft.value?.takeIf { it.path == initial.path }?.let { reject(it, "Không đọc được ảnh này.") }
                    }
                }
        }

        internal fun discardDraft() {
            importJob?.cancel()
            importJob = null
            draft.value?.let {
                if (savedPhoto != it.path) File(it.path).delete()
                if (it.gallery) File(it.path + ".original").delete()
            }
            savedStateHandle["photoDraft"] = null
            pendingDone = null
            pendingPhoto = null
            _galleryFix.value = null
            _galleryRejection.value = null
            _oldPhotoWarning.value = null
            clearCameraPhoto()
        }

        fun onGalleryPhotoPicked(
            file: File,
            onDone: () -> Unit,
        ) {
            if (_isSaving.value || savedPhoto == file.absolutePath) return
            stopWatchingLocation()
            clearCameraPhoto()
            pendingDone = onDone
            readGallery(file, PhotoPhase.REVIEW)
        }

        private fun readGallery(
            file: File,
            phase: PhotoPhase,
        ) {
            val value = MeasurePhotoDraft(file.absolutePath, true, phase)
            val location = runCatching { photoLocation.read(file) }.getOrNull()
            val capturedAt = location?.capturedAt
            when {
                location == null -> reject(value, "Ảnh này không có vị trí GPS. Hãy chọn ảnh gốc có bật vị trí.")
                capturedAt == null -> reject(value, "Ảnh này không có giờ chụp. Hãy chọn ảnh gốc chụp bằng camera.")
                capturedAt.isAfter(
                    clock.now().plusSeconds(300),
                ) -> reject(value, "Giờ chụp của ảnh nằm trong tương lai.")
                else ->
                    applyDraft(
                        value.copy(
                            fix = GpsFix(location.lat, location.lng, null, capturedAt, clock.elapsedRealtimeNanos()),
                        ),
                    )
            }
        }

        fun confirmGalleryPhoto() {
            if (_state.value !is PoleGpsMeasureUiState.Success) return
            if (_isSaving.value || _oldPhotoWarning.value != null) return
            val fix = _galleryFix.value ?: return
            val file = pendingPhoto ?: return
            val onDone = pendingDone ?: {}
            _isSaving.value = true
            captureJob =
                viewModelScope.launch {
                    try {
                        proceed(file, fix, onDone)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        _galleryRejection.value = "Không lưu được ảnh này. Vui lòng thử lại."
                    } finally {
                        _isSaving.value = false
                    }
                }
        }

        fun dismissGalleryRejection() {
            _galleryRejection.value = null
        }

        fun startWatchingLocation() {
            if (locationJob?.isActive == true) return
            locationJob =
                viewModelScope.launch {
                    fixSource.fixes()
                        .catch {
                            if (_cameraPhoto.value?.fix == null) _locationMissing.value = true
                        }.collect { fix ->
                            if (fix.isUsableAt(clock.elapsedRealtimeNanos())) _currentFix.value = fix
                        }
                }
        }

        fun stopWatchingLocation(forgetFix: Boolean = false) {
            locationJob?.cancel()
            locationJob = null
            if (forgetFix) _currentFix.value = null
        }

        fun onCameraFailure() {
            _state.value = PoleGpsMeasureUiState.Error("Không mở được camera. Vui lòng thử lại.")
        }

        fun onPermissionGranted() = loadMeasurementContext()

        internal fun loadMeasurementContext() {
            if (_state.value is PoleGpsMeasureUiState.Success || contextJob?.isActive == true) return
            _state.value = PoleGpsMeasureUiState.Loading
            contextJob =
                viewModelScope.launch {
                    try {
                        val reference = repository.poleReference(workOrderId, poleId)
                        _state.value =
                            if (reference == null) {
                                PoleGpsMeasureUiState.Empty
                            } else {
                                val geometry = repository.routeGeometry(workOrderId)
                                _acceptsLampState.value = reference.acceptsLampState
                                _mayKeepPosition.value = reference.mayKeepPosition && reference.acceptsLampState
                                PoleGpsMeasureUiState.Success(poleLabel(reference), reference, geometry)
                            }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        _state.value = PoleGpsMeasureUiState.Error("Không tải được thông tin cột và tuyến.")
                    }
                }
        }

        fun onPermissionDenied() {
            contextJob?.cancel()
            stopWatchingLocation(forgetFix = true)
            _state.value = PoleGpsMeasureUiState.Error("Cần cấp quyền vị trí để chụp ảnh cột đèn.")
        }

        fun outputFile(filesDir: File): File {
            val dir = File(filesDir, "pole-gps/$workOrderId")
            dir.mkdirs()
            return File(dir, "$poleId-${UUID.randomUUID()}.jpg")
        }

        fun onCameraPhotoReturned(
            file: File,
            hasLocationPermission: Boolean,
            prepareForUpload: Boolean = false,
        ) {
            val returnedAtNanos = clock.elapsedRealtimeNanos()
            if (_isSaving.value || savedPhoto == file.absolutePath) return
            clearCameraPhoto()
            val fix =
                _currentFix.value?.takeIf { hasLocationPermission && it.isUsableAt(returnedAtNanos) }
            applyDraft(
                MeasurePhotoDraft(
                    file.absolutePath,
                    false,
                    if (prepareForUpload) PhotoPhase.PREPARE else PhotoPhase.REVIEW,
                    fix = fix,
                    returnedAtNanos = returnedAtNanos,
                ),
            )
        }

        fun clearCameraPhoto() {
            _cameraPhoto.value = null
            _cameraSaveFailed.value = false
            _locationMissing.value = false
            dismissWarning()
        }

        fun hasFreshLocation(): Boolean = _currentFix.value?.isUsableAt(clock.elapsedRealtimeNanos()) == true

        fun confirmCameraPhoto(
            file: File,
            onDone: () -> Unit,
        ) {
            if (_isSaving.value || savedPhoto == file.absolutePath) return
            if (_state.value !is PoleGpsMeasureUiState.Success || pendingPhoto == null) return
            if (draft.value?.phase != PhotoPhase.REVIEW) return
            val sample = _cameraPhoto.value?.takeIf { it.filePath == file.absolutePath }
            val fix = sample?.fix
            if (sample == null || fix == null) {
                _locationMissing.value = true
                return
            }
            dismissWarning()
            _cameraSaveFailed.value = false
            _locationMissing.value = false
            pendingPhoto = file
            pendingDone = onDone
            if (fix.quality(sample.returnedAtNanos) == GpsFixQuality.LOW_ACCURACY) {
                _pendingConfirmation.value = fix
            } else {
                saveCameraPhoto { proceed(file, fix, onDone) }
            }
        }

        fun confirmLowAccuracy() {
            if (_state.value !is PoleGpsMeasureUiState.Success) return
            if (_isSaving.value) return
            val fix = _pendingConfirmation.value ?: return
            val file = pendingPhoto ?: return
            val onDone = pendingDone ?: {}
            _pendingConfirmation.value = null
            saveCameraPhoto { proceed(file, fix, onDone) }
        }

        private fun saveCameraPhoto(save: suspend () -> Unit) {
            _isSaving.value = true
            captureJob =
                viewModelScope.launch {
                    try {
                        save()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        _cameraSaveFailed.value = true
                    } finally {
                        _isSaving.value = false
                    }
                }
        }

        fun corridorFor(fix: GpsFix): CorridorCheck =
            corridorCheck((_state.value as? PoleGpsMeasureUiState.Success)?.routeGeometry, fix.lat, fix.lng)

        fun shiftFromStored(fix: GpsFix): Double? {
            val stored = (_state.value as? PoleGpsMeasureUiState.Success)?.previous ?: return null
            return poleShiftMetres(stored.lat, stored.lng, fix.lat, fix.lng)
        }

        fun confirmOutsideCorridor() {
            if (_state.value !is PoleGpsMeasureUiState.Success) return
            if (_isSaving.value) return
            val fix = pendingCorridorFix ?: return
            val file = pendingPhoto ?: return
            val onDone = pendingDone ?: {}
            _pendingCorridor.value = null
            pendingCorridorFix = null
            if (_galleryFix.value == null) {
                saveCameraPhoto { persist(file, fix, onDone) }
                return
            }
            _isSaving.value = true
            captureJob =
                viewModelScope.launch {
                    try {
                        persist(file, fix, onDone)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        _locationMissing.value = true
                    } finally {
                        _isSaving.value = false
                    }
                }
        }

        private suspend fun proceed(
            file: File,
            fix: GpsFix,
            onDone: () -> Unit,
        ) {
            val corridor = if (keepsPosition()) CorridorCheck.Unknown else corridorFor(fix)
            if (corridor is CorridorCheck.Outside) {
                pendingCorridorFix = fix
                _pendingCorridor.value = corridor
            } else {
                persist(file, fix, onDone)
            }
        }

        fun dismissWarning() {
            _pendingConfirmation.value = null
            _pendingCorridor.value = null
            pendingCorridorFix = null
        }

        private fun GpsFix.isUsableAt(elapsedNanos: Long): Boolean =
            when (quality(elapsedNanos)) {
                GpsFixQuality.ACCEPTABLE, GpsFixQuality.LOW_ACCURACY -> true
                GpsFixQuality.INVALID, GpsFixQuality.STALE -> false
            }

        private suspend fun persist(
            file: File,
            fix: GpsFix,
            onDone: () -> Unit,
        ) {
            val selected = draft.value ?: return
            if (keepsPosition() && lampState.value == null) return
            if (!file.isFile) {
                reject(selected, "Không tìm thấy ảnh đã chọn.")
                return
            }
            val fromGallery = _galleryFix.value != null
            if (savedPhoto == file.absolutePath) return
            val validatedAtNanos =
                if (fromGallery) fix.elapsedRealtimeNanos else checkNotNull(_cameraPhoto.value).returnedAtNanos
            require(fix.isUsableAt(validatedAtNanos))
            val (lat, lng) =
                if (fromGallery) {
                    fix.lat to fix.lng
                } else {
                    exif.write(file, fix.lat, fix.lng)
                    exif.read(file) ?: (fix.lat to fix.lng)
                }
            require(fix.copy(lat = lat, lng = lng).isUsableAt(validatedAtNanos))
            repository.saveCapturedPhoto(
                workOrderId = workOrderId,
                poleId = poleId,
                filePath = file.absolutePath,
                lat = lat,
                lng = lng,
                accuracyM = fix.accuracyM,
                capturedAt = fix.capturedAt,
                observedLampState = lampState.value.takeIf { _acceptsLampState.value },
                keepPosition = keepsPosition(),
            )
            if (fromGallery) File(file.absolutePath + ".original").delete()
            savedPhoto = file.absolutePath
            pendingPhoto = null
            pendingDone = null
            savedStateHandle["photoCompleted"] = true
            onDone()
        }

        private fun poleLabel(reference: PoleReference): String =
            reference.position?.let { "Cột $it (${reference.displayCode})" } ?: reference.displayCode

        companion object {
            private const val LAMP_STATE_KEY = "observedLampState"
            private const val KEEP_POSITION_KEY = "keepPosition"
        }
    }
