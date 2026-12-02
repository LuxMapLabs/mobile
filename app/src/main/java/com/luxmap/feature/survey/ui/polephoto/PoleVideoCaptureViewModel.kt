package com.luxmap.feature.survey.ui.polephoto

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luxmap.core.camera.MediaOrigin
import com.luxmap.core.camera.isUsableVideoCaptureTime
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
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class PoleVideoCaptureViewModel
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
        private val videoFileName: String = UUID.randomUUID().toString()
        private val _locationMissing = MutableStateFlow(false)
        val locationMissing: StateFlow<Boolean> = _locationMissing.asStateFlow()
        private val _saveFailed = MutableStateFlow(false)
        val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()
        private var galleryOrigin: MediaOrigin? = null
        private val _galleryLocationMissing = MutableStateFlow(false)
        val galleryLocationMissing: StateFlow<Boolean> = _galleryLocationMissing.asStateFlow()
        private val _galleryTimeNotice = MutableStateFlow<GalleryTimeNotice?>(null)
        val galleryTimeNotice: StateFlow<GalleryTimeNotice?> = _galleryTimeNotice.asStateFlow()
        private val observedAfterAi: Boolean = savedStateHandle.get<Boolean>(AFTER_AI_ARG) ?: false
        val isRouteMode: Boolean = savedStateHandle.get<Boolean>(ROUTE_ARG) ?: false
        private val _progress = MutableStateFlow<RouteProgress?>(null)
        val progress: StateFlow<RouteProgress?> = _progress.asStateFlow()
        private val _pole = MutableStateFlow<PoleListItem?>(null)
        val pole: StateFlow<PoleListItem?> = _pole.asStateFlow()
        private var routePoles: List<PoleListItem>? = null

        init {
            viewModelScope.launch {
                val poles = if (isRouteMode) loadRoutePoles() else poleListRepository.cachedPoles(workOrderId)
                routeProgressOf(poles, poleId)?.let { (position, item) ->
                    if (isRouteMode) _progress.value = position
                    _pole.value = item
                }
            }
        }

        fun onGalleryOrigin(origin: MediaOrigin) {
            galleryOrigin = origin
            _galleryLocationMissing.value = !origin.hasLocation
            _galleryTimeNotice.value = galleryTimeNotice(origin, Instant.now())
        }

        fun outputFile(filesDir: File): File {
            val dir = File(filesDir, "pole-videos/$workOrderId")
            dir.mkdirs()
            val prefix = if (source.equals("gallery", ignoreCase = true)) GALLERY_MEDIA_PREFIX else ""
            return File(dir, "$prefix$videoFileName.mp4")
        }

        fun onVideoCaptured(
            file: File,
            observation: String,
            lux: LuxCardUiState.Recorded? = null,
            onDone: (nextPoleId: String?) -> Unit,
        ) {
            _locationMissing.value = false
            _saveFailed.value = false
            viewModelScope.launch {
                val origin = galleryOrigin
                val lat: Double
                val lng: Double
                if (origin?.hasLocation == true) {
                    lat = checkNotNull(origin.lat)
                    lng = checkNotNull(origin.lng)
                } else {
                    val location = withTimeoutOrNull(LOCATION_TIMEOUT_MS) { locationTracker.getCurrentLocation() }
                    if (location == null) {
                        _locationMissing.value = true
                        return@launch
                    }
                    lat = location.latitude
                    lng = location.longitude
                }
                val saved =
                    runCatching {
                        repository.captureVideo(
                            workOrderId = workOrderId,
                            poleId = poleId,
                            filePath = file.absolutePath,
                            lat = lat,
                            lng = lng,
                            observation = observation,
                            capturedAt = origin?.capturedAt?.takeIf { it.isUsableVideoCaptureTime(Instant.now()) },
                            fileCapturedAt = origin?.capturedAt,
                            locationFromDevice = origin != null && !origin.hasLocation,
                            observedAfterAi = observedAfterAi,
                        )
                    }.getOrNull()
                if (saved == null) {
                    _saveFailed.value = true
                    return@launch
                }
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
                    }
                }
                onDone(nextPoleId())
            }
        }

        private suspend fun loadRoutePoles(): List<PoleListItem> {
            routePoles?.let { return it }
            return poleListRepository.routePoles(workOrderId).also { routePoles = it }
        }

        private suspend fun nextPoleId(): String? {
            if (!isRouteMode) return null
            return repository.nextPoleToCapture(workOrderId, loadRoutePoles(), poleId)
        }

        companion object {
            const val WORK_ORDER_ID_ARG = "workOrderId"
            const val POLE_ID_ARG = "poleId"
            const val ROUTE_ARG = "route"
            const val AFTER_AI_ARG = "afterAi"
            private const val LOCATION_TIMEOUT_MS = 10_000L
        }
    }
