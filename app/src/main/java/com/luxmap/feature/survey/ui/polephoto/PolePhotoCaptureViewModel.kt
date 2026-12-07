package com.luxmap.feature.survey.ui.polephoto

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luxmap.core.camera.MediaOrigin
import com.luxmap.core.location.LocationFix
import com.luxmap.core.location.LocationTracker
import com.luxmap.feature.survey.data.LuxReadingRepository
import com.luxmap.feature.survey.data.PoleListItem
import com.luxmap.feature.survey.data.PoleListRepository
import com.luxmap.feature.survey.data.PolePhotoRepository
import com.luxmap.feature.survey.ui.polephoto.lux.LuxCardUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

// Where the pole being captured sits on its route, e.g. "Cột 3/20".
data class RouteProgress(
    val index: Int,
    val total: Int,
)

@HiltViewModel
class PolePhotoCaptureViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: PolePhotoRepository,
        private val locationTracker: LocationTracker,
        private val luxReadingRepository: LuxReadingRepository,
        private val poleListRepository: PoleListRepository,
    ) : ViewModel() {
        private val workOrderId: String = checkNotNull(savedStateHandle[WORK_ORDER_ID_ARG])
        private val poleId: String = checkNotNull(savedStateHandle[POLE_ID_ARG])
        private val source: String? = savedStateHandle["source"]

        private val photoFileName: String = UUID.randomUUID().toString()
        private val _locationIssue = MutableStateFlow<LocationFix?>(null)
        val locationIssue: StateFlow<LocationFix?> = _locationIssue.asStateFlow()
        private val _locating = MutableStateFlow(false)
        val locating: StateFlow<Boolean> = _locating.asStateFlow()
        private val locator = CaptureLocator(locationTracker, viewModelScope)
        private val _progress = MutableStateFlow<RouteProgress?>(null)
        val progress: StateFlow<RouteProgress?> = _progress.asStateFlow()
        private val _pole = MutableStateFlow<PoleListItem?>(null)
        val pole: StateFlow<PoleListItem?> = _pole.asStateFlow()

        // True when the photo could not be written to this device - the preview stays open so
        // the engineer can retry instead of the photo being silently dropped.
        private val _saveFailed = MutableStateFlow(false)
        val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()
        private var savedCapture: com.luxmap.feature.survey.data.entity.LocalPolePhotoEntity? = null
        private var galleryOrigin: MediaOrigin? = null
        private val _galleryLocationMissing = MutableStateFlow(false)
        val galleryLocationMissing: StateFlow<Boolean> = _galleryLocationMissing.asStateFlow()
        private val _galleryTimeNotice = MutableStateFlow<GalleryTimeNotice?>(null)
        val galleryTimeNotice: StateFlow<GalleryTimeNotice?> = _galleryTimeNotice.asStateFlow()
        private val observedAfterAi: Boolean = savedStateHandle.get<Boolean>(AFTER_AI_ARG) ?: false

        init {
            viewModelScope.launch {
                routeProgressOf(poleListRepository.cachedPoles(workOrderId), poleId)?.let { (position, item) ->
                    _progress.value = position
                    _pole.value = item
                }
            }
        }

        fun onGalleryOrigin(origin: MediaOrigin) {
            galleryOrigin = origin
            _galleryLocationMissing.value = !origin.hasLocation
            _galleryTimeNotice.value = galleryTimeNotice(origin, Instant.now())
        }

        fun prefetchLocation() {
            locator.prefetch()
        }

        fun hasSavedCapture(): Boolean = savedCapture != null

        fun resetSavedCapture() {
            savedCapture = null
        }

        fun outputFile(filesDir: File): File {
            val dir = File(filesDir, "pole-photos/$workOrderId")
            dir.mkdirs()
            val prefix = if (source.equals("gallery", ignoreCase = true)) GALLERY_MEDIA_PREFIX else ""
            return File(dir, "$prefix$photoFileName.jpg")
        }

        fun onPhotoCaptured(
            file: File,
            observation: String,
            lux: LuxCardUiState.Recorded? = null,
            onDone: () -> Unit,
        ) {
            _locationIssue.value = null
            _saveFailed.value = false
            viewModelScope.launch {
                val origin = galleryOrigin
                if (source.equals("gallery", ignoreCase = true) && origin == null) {
                    _saveFailed.value = true
                    return@launch
                }
                val lat: Double
                val lng: Double
                if (origin?.hasLocation == true) {
                    lat = checkNotNull(origin.lat)
                    lng = checkNotNull(origin.lng)
                } else {
                    _locating.value = true
                    val fix = locator.await()
                    _locating.value = false
                    if (fix !is LocationFix.Found) {
                        _locationIssue.value = fix
                        return@launch
                    }
                    lat = fix.latLng.latitude
                    lng = fix.latLng.longitude
                }
                val saved =
                    savedCapture?.takeIf {
                        it.filePath == file.absolutePath && it.engineerObservation == observation
                    } ?: runCatching {
                        repository.capture(
                            workOrderId = workOrderId,
                            poleId = poleId,
                            filePath = file.absolutePath,
                            lat = lat,
                            lng = lng,
                            observation = observation,
                            capturedAt = origin?.capturedAt,
                            fileCapturedAt = origin?.capturedAt,
                            locationFromDevice = origin != null && !origin.hasLocation,
                            observedAfterAi = observedAfterAi,
                        )
                    }.getOrNull()
                if (saved == null) {
                    _saveFailed.value = true
                    return@launch
                }
                savedCapture = saved
                if (lux != null) {
                    runCatching {
                        luxReadingRepository.record(
                            workOrderId,
                            poleId,
                            saved.photoId,
                            lux.lux,
                            lux.measuredAt,
                            lux.samples,
                            lux.moduleId,
                        )
                    }.onFailure {
                        _saveFailed.value = true
                    }
                    if (_saveFailed.value) return@launch
                }
                onDone()
            }
        }

        companion object {
            const val WORK_ORDER_ID_ARG = "workOrderId"
            const val POLE_ID_ARG = "poleId"
            const val AFTER_AI_ARG = "afterAi"
        }
    }
