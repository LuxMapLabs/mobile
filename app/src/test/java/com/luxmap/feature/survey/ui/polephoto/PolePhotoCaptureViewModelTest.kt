package com.luxmap.feature.survey.ui.polephoto

import androidx.lifecycle.SavedStateHandle
import com.luxmap.core.camera.MediaOrigin
import com.luxmap.core.location.LocationFix
import com.luxmap.core.location.LocationTracker
import com.luxmap.feature.survey.data.LuxReadingRepository
import com.luxmap.feature.survey.data.PoleListItem
import com.luxmap.feature.survey.data.PoleListRepository
import com.luxmap.feature.survey.data.PoleListResult
import com.luxmap.feature.survey.data.PolePhotoRepository
import com.luxmap.feature.survey.data.entity.LocalPolePhotoEntity
import com.luxmap.feature.survey.ui.polephoto.lux.LuxCardUiState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

private fun pole(id: String) =
    PoleListItem(
        poleId = id,
        position = null,
        lat = null,
        lng = null,
        fixtureStatus = "normal",
    )

private fun poleListRepository(
    poleIds: List<String> = emptyList(),
    cachedIds: List<String> = emptyList(),
): PoleListRepository =
    mockk {
        coEvery { cachedPoles(WORK_ORDER_ID) } returns cachedIds.map(::pole)
        coEvery { poles(WORK_ORDER_ID) } returns
            Result.success(PoleListResult(poleIds.map(::pole), isStale = false))
    }

private fun savedStateHandle(
    afterAi: Boolean = false,
    source: String? = null,
) = SavedStateHandle(
    mapOf(
        PolePhotoCaptureViewModel.WORK_ORDER_ID_ARG to WORK_ORDER_ID,
        PolePhotoCaptureViewModel.POLE_ID_ARG to POLE_ID,
        PolePhotoCaptureViewModel.AFTER_AI_ARG to afterAi,
        "source" to source,
    ),
)

@OptIn(ExperimentalCoroutinesApi::class)
class PolePhotoCaptureViewModelTest {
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
    fun `onPhotoCaptured sends the real GPS fix to the repository and calls onDone`() =
        runTest {
            val repository = mockk<PolePhotoRepository>(relaxed = true)
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.locate(any()) } returns LocationFix.Found(LatLng(10.0, 106.0))
            val vm =
                PolePhotoCaptureViewModel(
                    savedStateHandle(),
                    repository,
                    locationTracker,
                    mockk(relaxed = true),
                    poleListRepository(),
                )
            val file = File("x.jpg")
            var done = false

            vm.onPhotoCaptured(file, "on") { done = true }
            dispatcher.scheduler.advanceUntilIdle()

            coVerify {
                repository.capture(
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
    fun `onPhotoCaptured does not save fake coordinates when the GPS fix is unavailable`() =
        runTest {
            val repository = mockk<PolePhotoRepository>(relaxed = true)
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.locate(any()) } returns LocationFix.NoSignal
            val vm =
                PolePhotoCaptureViewModel(
                    savedStateHandle(),
                    repository,
                    locationTracker,
                    mockk(relaxed = true),
                    poleListRepository(),
                )
            var done = false

            vm.onPhotoCaptured(File("x.jpg"), "on") { done = true }
            dispatcher.scheduler.advanceUntilIdle()

            coVerify(exactly = 0) {
                repository.capture(
                    workOrderId = any(),
                    poleId = any(),
                    filePath = any(),
                    lat = any(),
                    lng = any(),
                    observation = any(),
                )
            }
            assertEquals(LocationFix.NoSignal, vm.locationIssue.value)
            assertFalse(done)
        }

    @Test
    fun `retrying after a missing GPS fix saves the real location and clears the flag`() =
        runTest {
            val repository = mockk<PolePhotoRepository>(relaxed = true)
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.locate(any()) } returnsMany
                listOf(LocationFix.NoSignal, LocationFix.Found(LatLng(10.0, 106.0)))
            val vm =
                PolePhotoCaptureViewModel(
                    savedStateHandle(),
                    repository,
                    locationTracker,
                    mockk(relaxed = true),
                    poleListRepository(),
                )
            val file = File("x.jpg")
            var done = false

            vm.onPhotoCaptured(file, "on") {}
            dispatcher.scheduler.advanceUntilIdle()
            vm.onPhotoCaptured(file, "on") { done = true }
            dispatcher.scheduler.advanceUntilIdle()

            coVerify {
                repository.capture(
                    workOrderId = WORK_ORDER_ID,
                    poleId = POLE_ID,
                    filePath = file.absolutePath,
                    lat = 10.0,
                    lng = 106.0,
                    observation = "on",
                )
            }
            assertNull(vm.locationIssue.value)
            assertTrue(done)
        }

    @Test
    fun `a photo that could not be written keeps the preview open and flags the failure`() =
        runTest {
            val repository = mockk<PolePhotoRepository>()
            coEvery {
                repository.capture(
                    workOrderId = any(),
                    poleId = any(),
                    filePath = any(),
                    lat = any(),
                    lng = any(),
                    observation = any(),
                )
            } throws RuntimeException("disk full")
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.locate(any()) } returns LocationFix.Found(LatLng(10.0, 106.0))
            val vm =
                PolePhotoCaptureViewModel(
                    savedStateHandle(),
                    repository,
                    locationTracker,
                    mockk(relaxed = true),
                    poleListRepository(),
                )
            var done = false

            vm.onPhotoCaptured(File("x.jpg"), "on") { done = true }
            dispatcher.scheduler.advanceUntilIdle()

            assertFalse(done)
            assertTrue(vm.saveFailed.value)
        }

    private val luxReading = LuxCardUiState.Recorded(12.3, Instant.parse("2026-11-24T12:00:00Z"))

    private fun savedMedia() =
        LocalPolePhotoEntity(
            photoId = "PHOTO-9",
            workOrderId = WORK_ORDER_ID,
            poleId = POLE_ID,
            filePath = "x.jpg",
            capturedAt = Instant.EPOCH,
            lat = 10.0,
            lng = 106.0,
        )

    @Test
    fun `onPhotoCaptured records the lux reading against the saved media`() =
        runTest {
            val repository = mockk<PolePhotoRepository>()
            coEvery {
                repository.capture(
                    workOrderId = any(),
                    poleId = any(),
                    filePath = any(),
                    lat = any(),
                    lng = any(),
                    observation = any(),
                )
            } returns savedMedia()
            val luxRepository = mockk<LuxReadingRepository>(relaxed = true)
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.locate(any()) } returns LocationFix.Found(LatLng(10.0, 106.0))
            val vm =
                PolePhotoCaptureViewModel(
                    savedStateHandle(),
                    repository,
                    locationTracker,
                    luxRepository,
                    poleListRepository(),
                )

            vm.onPhotoCaptured(File("x.jpg"), "on", luxReading) {}
            dispatcher.scheduler.advanceUntilIdle()

            coVerify { luxRepository.record(WORK_ORDER_ID, POLE_ID, "PHOTO-9", 12.3, luxReading.measuredAt) }
        }

    @Test
    fun `onPhotoCaptured records no lux when none was measured`() =
        runTest {
            val repository = mockk<PolePhotoRepository>()
            coEvery {
                repository.capture(
                    workOrderId = any(),
                    poleId = any(),
                    filePath = any(),
                    lat = any(),
                    lng = any(),
                    observation = any(),
                )
            } returns savedMedia()
            val luxRepository = mockk<LuxReadingRepository>(relaxed = true)
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.locate(any()) } returns LocationFix.Found(LatLng(10.0, 106.0))
            val vm =
                PolePhotoCaptureViewModel(
                    savedStateHandle(),
                    repository,
                    locationTracker,
                    luxRepository,
                    poleListRepository(),
                )

            vm.onPhotoCaptured(File("x.jpg"), "on") {}
            dispatcher.scheduler.advanceUntilIdle()

            coVerify(exactly = 0) { luxRepository.record(any(), any(), any(), any(), any()) }
        }

    @Test
    fun `onPhotoCaptured records no lux when saving the media fails`() =
        runTest {
            val repository = mockk<PolePhotoRepository>()
            coEvery {
                repository.capture(
                    workOrderId = any(),
                    poleId = any(),
                    filePath = any(),
                    lat = any(),
                    lng = any(),
                    observation = any(),
                )
            } throws RuntimeException("disk full")
            val luxRepository = mockk<LuxReadingRepository>(relaxed = true)
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.locate(any()) } returns LocationFix.Found(LatLng(10.0, 106.0))
            val vm =
                PolePhotoCaptureViewModel(
                    savedStateHandle(),
                    repository,
                    locationTracker,
                    luxRepository,
                    poleListRepository(),
                )
            var done = false

            vm.onPhotoCaptured(File("x.jpg"), "on", luxReading) { done = true }
            dispatcher.scheduler.advanceUntilIdle()

            coVerify(exactly = 0) { luxRepository.record(any(), any(), any(), any(), any()) }
            assertFalse(done)
        }

    @Test
    fun `the review title reads the pole saved on the device without waiting for the network`() =
        runTest {
            val poles = mockk<PoleListRepository>()
            coEvery { poles.cachedPoles(WORK_ORDER_ID) } returns listOf(pole("POLE-0"), pole(POLE_ID))
            val vm =
                PolePhotoCaptureViewModel(
                    savedStateHandle(),
                    mockk(relaxed = true),
                    mockk(),
                    mockk(relaxed = true),
                    poles,
                )
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(POLE_ID, vm.pole.value?.poleId)
            assertEquals(RouteProgress(index = 2, total = 2), vm.progress.value)
            coVerify(exactly = 0) { poles.poles(any()) }
        }

    @Test
    fun `a gallery photo with its own location and time is saved with those, not the phone's`() =
        runTest {
            val repository = mockk<PolePhotoRepository>(relaxed = true)
            val locationTracker = mockk<LocationTracker>()
            val vm =
                PolePhotoCaptureViewModel(
                    savedStateHandle(),
                    repository,
                    locationTracker,
                    mockk(relaxed = true),
                    poleListRepository(),
                )
            val takenAt = Instant.parse("2026-11-30T14:05:00Z")
            vm.onGalleryOrigin(MediaOrigin(10.97, 106.49, takenAt))
            val file = File("x.jpg")

            vm.onPhotoCaptured(file, "on") {}
            dispatcher.scheduler.advanceUntilIdle()

            assertFalse(vm.galleryLocationMissing.value)
            coVerify(exactly = 0) { locationTracker.locate(any()) }
            coVerify {
                repository.capture(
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
    fun `a gallery photo without a location falls back to the phone's fix and raises the notice`() =
        runTest {
            val repository = mockk<PolePhotoRepository>(relaxed = true)
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.locate(any()) } returns LocationFix.Found(LatLng(10.0, 106.0))
            val vm =
                PolePhotoCaptureViewModel(
                    savedStateHandle(),
                    repository,
                    locationTracker,
                    mockk(relaxed = true),
                    poleListRepository(),
                )
            vm.onGalleryOrigin(MediaOrigin(null, null, null))
            val file = File("x.jpg")

            vm.onPhotoCaptured(file, "off") {}
            dispatcher.scheduler.advanceUntilIdle()

            assertTrue(vm.galleryLocationMissing.value)
            coVerify {
                repository.capture(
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
    fun `when location is switched off the engineer is told that, not that GPS is missing`() =
        runTest {
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.locate(any()) } returns LocationFix.LocationOff
            val vm =
                PolePhotoCaptureViewModel(
                    savedStateHandle(),
                    mockk(relaxed = true),
                    locationTracker,
                    mockk(relaxed = true),
                    poleListRepository(),
                )

            vm.onPhotoCaptured(File("x.jpg"), "on") {}
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(LocationFix.LocationOff, vm.locationIssue.value)
            assertFalse(vm.locating.value)
        }

    @Test
    fun `a gallery photo older than a day raises the time notice`() =
        runTest {
            val vm =
                PolePhotoCaptureViewModel(
                    savedStateHandle(),
                    mockk(relaxed = true),
                    mockk(),
                    mockk(relaxed = true),
                    poleListRepository(),
                )
            val takenAt = Instant.now().minusSeconds(3 * 24 * 3600)

            vm.onGalleryOrigin(MediaOrigin(10.97, 106.49, takenAt))

            assertEquals(GalleryTimeNotice.Old(takenAt), vm.galleryTimeNotice.value)
        }

    @Test
    fun `a gallery photo without a time raises the missing time notice`() =
        runTest {
            val vm =
                PolePhotoCaptureViewModel(
                    savedStateHandle(),
                    mockk(relaxed = true),
                    mockk(),
                    mockk(relaxed = true),
                    poleListRepository(),
                )

            vm.onGalleryOrigin(MediaOrigin(10.97, 106.49, null))

            assertEquals(GalleryTimeNotice.Missing, vm.galleryTimeNotice.value)
        }

    @Test
    fun `a gallery photo without a time is still saved, stamped with the save time`() =
        runTest {
            val repository = mockk<PolePhotoRepository>(relaxed = true)
            val vm =
                PolePhotoCaptureViewModel(
                    savedStateHandle(source = "gallery"),
                    repository,
                    mockk(),
                    mockk(relaxed = true),
                    poleListRepository(),
                )
            vm.onGalleryOrigin(MediaOrigin(10.97, 106.49, null))
            val file = File("x.jpg")

            vm.onPhotoCaptured(file, "on") {}
            dispatcher.scheduler.advanceUntilIdle()

            assertFalse(vm.saveFailed.value)
            coVerify {
                repository.capture(
                    workOrderId = WORK_ORDER_ID,
                    poleId = POLE_ID,
                    filePath = file.absolutePath,
                    lat = 10.97,
                    lng = 106.49,
                    observation = "on",
                    capturedAt = null,
                    fileCapturedAt = null,
                )
            }
        }

    @Test
    fun `a gallery photo whose metadata was never read is not saved`() =
        runTest {
            val repository = mockk<PolePhotoRepository>(relaxed = true)
            val vm =
                PolePhotoCaptureViewModel(
                    savedStateHandle(source = "gallery"),
                    repository,
                    mockk(),
                    mockk(relaxed = true),
                    poleListRepository(),
                )

            vm.onPhotoCaptured(File("x.jpg"), "on") {}
            dispatcher.scheduler.advanceUntilIdle()

            assertTrue(vm.saveFailed.value)
            coVerify(exactly = 0) {
                repository.capture(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
            }
        }

    @Test
    fun `a recent gallery photo raises no time notice`() =
        runTest {
            val vm =
                PolePhotoCaptureViewModel(
                    savedStateHandle(),
                    mockk(relaxed = true),
                    mockk(),
                    mockk(relaxed = true),
                    poleListRepository(),
                )

            vm.onGalleryOrigin(MediaOrigin(10.97, 106.49, Instant.now().minusSeconds(3600)))

            assertNull(vm.galleryTimeNotice.value)
        }

    @Test
    fun `a photo retaken after seeing the AI is saved flagged as such`() =
        runTest {
            val repository = mockk<PolePhotoRepository>(relaxed = true)
            val locationTracker = mockk<LocationTracker>()
            coEvery { locationTracker.locate(any()) } returns LocationFix.Found(LatLng(10.0, 106.0))
            val vm =
                PolePhotoCaptureViewModel(
                    savedStateHandle(afterAi = true),
                    repository,
                    locationTracker,
                    mockk(relaxed = true),
                    poleListRepository(),
                )
            val file = File("x.jpg")

            vm.onPhotoCaptured(file, "on") {}
            dispatcher.scheduler.advanceUntilIdle()

            coVerify {
                repository.capture(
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
