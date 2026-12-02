package com.luxmap.feature.survey.ui.polephoto

import androidx.lifecycle.SavedStateHandle
import com.luxmap.core.camera.MediaOrigin
import com.luxmap.core.location.LocationTracker
import com.luxmap.feature.survey.data.LuxReadingRepository
import com.luxmap.feature.survey.data.PoleListItem
import com.luxmap.feature.survey.data.PoleListRepository
import com.luxmap.feature.survey.data.PolePhotoRepository
import com.luxmap.feature.survey.data.entity.LocalPolePhotoEntity
import com.luxmap.feature.survey.ui.polephoto.lux.LuxCardUiState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.maplibre.android.geometry.LatLng
import java.io.File
import java.time.Instant

private const val WORK_ORDER_ID = "WO-1"
private const val POLE_ID = "POLE-1"

private fun savedStateHandle(afterAi: Boolean = false) =
    SavedStateHandle(
        mapOf(
            PoleVideoCaptureViewModel.WORK_ORDER_ID_ARG to WORK_ORDER_ID,
            PoleVideoCaptureViewModel.POLE_ID_ARG to POLE_ID,
            PoleVideoCaptureViewModel.AFTER_AI_ARG to afterAi,
        ),
    )

@OptIn(ExperimentalCoroutinesApi::class)
class PoleVideoCaptureViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `onVideoCaptured sends the real GPS fix to the repository and calls onDone`() =
        runTest {
            val repository = mockk<PolePhotoRepository>(relaxed = true)
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.getCurrentLocation() } returns LatLng(10.0, 106.0)
            val vm =
                PoleVideoCaptureViewModel(
                    savedStateHandle(),
                    repository,
                    locationTracker,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                )
            val file = File("x.mp4")
            var done = false

            vm.onVideoCaptured(file, "on") { done = true }
            dispatcher.scheduler.advanceUntilIdle()

            coVerify {
                repository.captureVideo(
                    workOrderId = WORK_ORDER_ID,
                    poleId = POLE_ID,
                    filePath = file.absolutePath,
                    lat = 10.0,
                    lng = 106.0,
                    observation = "on",
                )
            }
            assertTrue(done)
        }

    @Test
    fun `onVideoCaptured does not save fake coordinates when the GPS fix is unavailable`() =
        runTest {
            val repository = mockk<PolePhotoRepository>(relaxed = true)
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.getCurrentLocation() } returns null
            val vm =
                PoleVideoCaptureViewModel(
                    savedStateHandle(),
                    repository,
                    locationTracker,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                )
            var done = false

            vm.onVideoCaptured(File("x.mp4"), "on") { done = true }
            dispatcher.scheduler.advanceUntilIdle()

            coVerify(exactly = 0) {
                repository.captureVideo(any(), any(), any(), any(), any(), any())
            }
            assertTrue(vm.locationMissing.value)
            assertFalse(done)
        }

    @Test
    fun `retrying after a missing GPS fix saves the real location and clears the flag`() =
        runTest {
            val repository = mockk<PolePhotoRepository>(relaxed = true)
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.getCurrentLocation() } returnsMany listOf(null, LatLng(10.0, 106.0))
            val vm =
                PoleVideoCaptureViewModel(
                    savedStateHandle(),
                    repository,
                    locationTracker,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                )
            val file = File("x.mp4")
            var done = false

            vm.onVideoCaptured(file, "on") {}
            dispatcher.scheduler.advanceUntilIdle()
            vm.onVideoCaptured(file, "on") { done = true }
            dispatcher.scheduler.advanceUntilIdle()

            coVerify {
                repository.captureVideo(
                    workOrderId = WORK_ORDER_ID,
                    poleId = POLE_ID,
                    filePath = file.absolutePath,
                    lat = 10.0,
                    lng = 106.0,
                    observation = "on",
                )
            }
            assertFalse(vm.locationMissing.value)
            assertTrue(done)
        }

    @Test
    fun `onVideoCaptured flags a save failure and keeps the clip open when the repository write throws`() =
        runTest {
            val repository = mockk<PolePhotoRepository>()
            coEvery {
                repository.captureVideo(any(), any(), any(), any(), any(), any())
            } throws RuntimeException("disk full")
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.getCurrentLocation() } returns LatLng(10.0, 106.0)
            val vm =
                PoleVideoCaptureViewModel(
                    savedStateHandle(),
                    repository,
                    locationTracker,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                )
            var done = false

            vm.onVideoCaptured(File("x.mp4"), "on") { done = true }
            dispatcher.scheduler.advanceUntilIdle()

            assertFalse(done)
            assertTrue(vm.saveFailed.value)
        }

    @Test
    fun `retrying after a save failure clears the flag and finishes`() =
        runTest {
            val repository = mockk<PolePhotoRepository>()
            coEvery {
                repository.captureVideo(any(), any(), any(), any(), any(), any())
            } throws RuntimeException("disk full") andThen savedMedia()
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.getCurrentLocation() } returns LatLng(10.0, 106.0)
            val vm =
                PoleVideoCaptureViewModel(
                    savedStateHandle(),
                    repository,
                    locationTracker,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                )
            var done = false

            vm.onVideoCaptured(File("x.mp4"), "on") {}
            dispatcher.scheduler.advanceUntilIdle()
            vm.onVideoCaptured(File("x.mp4"), "on") { done = true }
            dispatcher.scheduler.advanceUntilIdle()

            assertFalse(vm.saveFailed.value)
            assertTrue(done)
        }

    private val luxReading = LuxCardUiState.Recorded(12.3, Instant.parse("2026-11-24T12:00:00Z"))

    private fun savedMedia() =
        LocalPolePhotoEntity(
            photoId = "PHOTO-9",
            workOrderId = WORK_ORDER_ID,
            poleId = POLE_ID,
            filePath = "x.mp4",
            capturedAt = Instant.EPOCH,
            lat = 10.0,
            lng = 106.0,
        )

    @Test
    fun `onVideoCaptured records the lux reading against the saved media`() =
        runTest {
            val repository = mockk<PolePhotoRepository>()
            coEvery {
                repository.captureVideo(any(), any(), any(), any(), any(), any())
            } returns savedMedia()
            val luxRepository = mockk<LuxReadingRepository>(relaxed = true)
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.getCurrentLocation() } returns LatLng(10.0, 106.0)
            val vm =
                PoleVideoCaptureViewModel(
                    savedStateHandle(),
                    repository,
                    locationTracker,
                    luxRepository,
                    mockk(relaxed = true),
                )

            vm.onVideoCaptured(File("x.mp4"), "on", luxReading) {}
            dispatcher.scheduler.advanceUntilIdle()

            coVerify { luxRepository.record(WORK_ORDER_ID, POLE_ID, "PHOTO-9", 12.3, luxReading.measuredAt) }
        }

    @Test
    fun `onVideoCaptured records no lux when none was measured`() =
        runTest {
            val repository = mockk<PolePhotoRepository>()
            coEvery {
                repository.captureVideo(any(), any(), any(), any(), any(), any())
            } returns savedMedia()
            val luxRepository = mockk<LuxReadingRepository>(relaxed = true)
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.getCurrentLocation() } returns LatLng(10.0, 106.0)
            val vm =
                PoleVideoCaptureViewModel(
                    savedStateHandle(),
                    repository,
                    locationTracker,
                    luxRepository,
                    mockk(relaxed = true),
                )

            vm.onVideoCaptured(File("x.mp4"), "on") {}
            dispatcher.scheduler.advanceUntilIdle()

            coVerify(exactly = 0) { luxRepository.record(any(), any(), any(), any(), any()) }
        }

    @Test
    fun `onVideoCaptured records no lux when saving the media fails`() =
        runTest {
            val repository = mockk<PolePhotoRepository>()
            coEvery {
                repository.captureVideo(any(), any(), any(), any(), any(), any())
            } throws RuntimeException("disk full")
            val luxRepository = mockk<LuxReadingRepository>(relaxed = true)
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.getCurrentLocation() } returns LatLng(10.0, 106.0)
            val vm =
                PoleVideoCaptureViewModel(
                    savedStateHandle(),
                    repository,
                    locationTracker,
                    luxRepository,
                    mockk(relaxed = true),
                )
            var done = false

            vm.onVideoCaptured(File("x.mp4"), "on", luxReading) { done = true }
            dispatcher.scheduler.advanceUntilIdle()

            coVerify(exactly = 0) { luxRepository.record(any(), any(), any(), any(), any()) }
            assertFalse(done)
        }

    @Test
    fun `in route mode a saved video hands back the next pole still missing`() =
        runTest {
            val repository = mockk<PolePhotoRepository>()
            coEvery {
                repository.captureVideo(any(), any(), any(), any(), any(), any())
            } returns savedMedia()
            val labelled = savedMedia().copy(engineerObservation = "on")
            every { repository.observePhotos(any()) } returns flowOf(listOf(labelled))
            every { repository.observeUploadStatuses(any()) } returns flowOf(emptyMap())
            every { repository.observeSkips(any()) } returns flowOf(emptyList())
            val poleList = mockk<PoleListRepository>()
            coEvery { poleList.cachedPoles(any()) } returns
                listOf(POLE_ID, "POLE-NEXT").mapIndexed { index, id ->
                    PoleListItem(id, index + 1, 10.0, 106.0, "ok")
                }
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.getCurrentLocation() } returns LatLng(10.0, 106.0)
            val handle =
                SavedStateHandle(
                    mapOf(
                        PoleVideoCaptureViewModel.WORK_ORDER_ID_ARG to WORK_ORDER_ID,
                        PoleVideoCaptureViewModel.POLE_ID_ARG to POLE_ID,
                        PoleVideoCaptureViewModel.ROUTE_ARG to true,
                    ),
                )
            val vm = PoleVideoCaptureViewModel(handle, repository, locationTracker, mockk(relaxed = true), poleList)
            var next: String? = null

            vm.onVideoCaptured(File("x.mp4"), "on") { next = it }
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals("POLE-NEXT", next)
        }

    @Test
    fun `outside route mode a saved video hands back no next pole`() =
        runTest {
            val repository = mockk<PolePhotoRepository>()
            coEvery {
                repository.captureVideo(any(), any(), any(), any(), any(), any())
            } returns savedMedia()
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.getCurrentLocation() } returns LatLng(10.0, 106.0)
            val vm =
                PoleVideoCaptureViewModel(
                    savedStateHandle(),
                    repository,
                    locationTracker,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                )
            var next: String? = "unset"

            vm.onVideoCaptured(File("x.mp4"), "on") { next = it }
            dispatcher.scheduler.advanceUntilIdle()

            assertNull(next)
        }

    private fun videoViewModel(
        repository: PolePhotoRepository,
        locationTracker: LocationTracker,
    ) = PoleVideoCaptureViewModel(
        savedStateHandle(),
        repository,
        locationTracker,
        mockk(relaxed = true),
        mockk(relaxed = true),
    )

    @Test
    fun `a gallery clip recorded recently keeps its own recording time`() =
        runTest {
            val repository = mockk<PolePhotoRepository>(relaxed = true)
            val vm = videoViewModel(repository, mockk())
            val takenAt = Instant.now().minusSeconds(3 * 3600)
            vm.onGalleryOrigin(MediaOrigin(10.97, 106.49, takenAt))
            val file = File("x.mp4")

            vm.onVideoCaptured(file, "on") {}
            dispatcher.scheduler.advanceUntilIdle()

            coVerify {
                repository.captureVideo(
                    workOrderId = WORK_ORDER_ID,
                    poleId = POLE_ID,
                    filePath = file.absolutePath,
                    lat = 10.97,
                    lng = 106.49,
                    observation = "on",
                    capturedAt = takenAt,
                    fileCapturedAt = takenAt,
                )
            }
        }

    @Test
    fun `a gallery clip older than the server accepts is saved with the time of saving`() =
        runTest {
            val repository = mockk<PolePhotoRepository>(relaxed = true)
            val vm = videoViewModel(repository, mockk())
            val takenAt = Instant.now().minusSeconds(10 * 24 * 3600)
            vm.onGalleryOrigin(MediaOrigin(10.97, 106.49, takenAt))
            val file = File("x.mp4")

            vm.onVideoCaptured(file, "on") {}
            dispatcher.scheduler.advanceUntilIdle()

            coVerify {
                repository.captureVideo(
                    workOrderId = WORK_ORDER_ID,
                    poleId = POLE_ID,
                    filePath = file.absolutePath,
                    lat = 10.97,
                    lng = 106.49,
                    observation = "on",
                    capturedAt = null,
                    fileCapturedAt = takenAt,
                )
            }
        }

    @Test
    fun `a gallery clip stamped in the future is saved with the time of saving`() =
        runTest {
            val repository = mockk<PolePhotoRepository>(relaxed = true)
            val vm = videoViewModel(repository, mockk())
            val takenAt = Instant.now().plusSeconds(7 * 3600)
            vm.onGalleryOrigin(MediaOrigin(10.97, 106.49, takenAt))
            val file = File("x.mp4")

            vm.onVideoCaptured(file, "on") {}
            dispatcher.scheduler.advanceUntilIdle()

            coVerify {
                repository.captureVideo(
                    workOrderId = WORK_ORDER_ID,
                    poleId = POLE_ID,
                    filePath = file.absolutePath,
                    lat = 10.97,
                    lng = 106.49,
                    observation = "on",
                    capturedAt = null,
                    fileCapturedAt = takenAt,
                )
            }
        }

    @Test
    fun `a gallery clip without a location records that the phone's fix was used`() =
        runTest {
            val repository = mockk<PolePhotoRepository>(relaxed = true)
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.getCurrentLocation() } returns LatLng(10.0, 106.0)
            val vm = videoViewModel(repository, locationTracker)
            vm.onGalleryOrigin(MediaOrigin(null, null, null))
            val file = File("x.mp4")

            vm.onVideoCaptured(file, "off") {}
            dispatcher.scheduler.advanceUntilIdle()

            coVerify {
                repository.captureVideo(
                    workOrderId = WORK_ORDER_ID,
                    poleId = POLE_ID,
                    filePath = file.absolutePath,
                    lat = 10.0,
                    lng = 106.0,
                    observation = "off",
                    locationFromDevice = true,
                )
            }
        }

    @Test
    fun `a gallery clip older than a day raises the time notice`() =
        runTest {
            val vm = videoViewModel(mockk(relaxed = true), mockk())
            val takenAt = Instant.now().minusSeconds(3 * 24 * 3600)

            vm.onGalleryOrigin(MediaOrigin(10.97, 106.49, takenAt))

            assertEquals(GalleryTimeNotice.Old(takenAt), vm.galleryTimeNotice.value)
        }

    @Test
    fun `a clip recorded after seeing the AI is saved flagged as such`() =
        runTest {
            val repository = mockk<PolePhotoRepository>(relaxed = true)
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.getCurrentLocation() } returns LatLng(10.0, 106.0)
            val vm =
                PoleVideoCaptureViewModel(
                    savedStateHandle(afterAi = true),
                    repository,
                    locationTracker,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                )
            val file = File("x.mp4")

            vm.onVideoCaptured(file, "on") {}
            dispatcher.scheduler.advanceUntilIdle()

            coVerify {
                repository.captureVideo(
                    workOrderId = WORK_ORDER_ID,
                    poleId = POLE_ID,
                    filePath = file.absolutePath,
                    lat = 10.0,
                    lng = 106.0,
                    observation = "on",
                    observedAfterAi = true,
                )
            }
        }
}
