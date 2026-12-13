package com.luxmap.feature.workorder.polegps.ui.measure

import androidx.lifecycle.SavedStateHandle
import com.luxmap.core.camera.PhotoGpsExif
import com.luxmap.core.camera.PhotoLocation
import com.luxmap.core.camera.PhotoLocationReader
import com.luxmap.feature.workorder.polegps.data.CorridorCheck
import com.luxmap.feature.workorder.polegps.data.GpsClock
import com.luxmap.feature.workorder.polegps.data.GpsFix
import com.luxmap.feature.workorder.polegps.data.GpsFixSource
import com.luxmap.feature.workorder.polegps.data.ObservedLampState
import com.luxmap.feature.workorder.polegps.data.PoleGpsRepository
import com.luxmap.feature.workorder.polegps.data.PoleReference
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
import java.io.File
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class PoleGpsMeasureViewModelTest {
    @get:org.junit.Rule val temp = org.junit.rules.TemporaryFolder()

    private fun testFile(name: String) = File(temp.root, name).apply { createNewFile() }

    private val repository = mockk<PoleGpsRepository>(relaxed = true)
    private val exif = mockk<PhotoGpsExif>(relaxed = true)
    private val validator = mockk<PreparedPhotoValidator>()
    private val photoLocation = mockk<PhotoLocationReader>()
    private var fixesFlow: Flow<GpsFix> = flowOf(GpsFix(10.1, 106.1, 4.0, Instant.ofEpochSecond(1), 1_000_000_000L))
    private var nowNanos = 1_000_000_000L
    private val clock =
        object : GpsClock() {
            override fun elapsedRealtimeNanos(): Long = nowNanos
        }
    private val source =
        object : GpsFixSource {
            override fun fixes(): Flow<GpsFix> = fixesFlow
        }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        coEvery { repository.poleReference("WO-1", "P-1") } returns PoleReference("P-1", 3, 10.0, 106.0)
        coEvery { validator.canDecode(any()) } returns true
        every { exif.read(any()) } returns null
        coEvery { repository.routeGeometry("WO-1") } returns null
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun handle() = SavedStateHandle(mapOf("workOrderId" to "WO-1", "poleId" to "P-1"))

    private fun restored(handle: SavedStateHandle): SavedStateHandle {
        val values = handle.keys().associateWith { handle.get<Any?>(it) }
        val bytes = java.io.ByteArrayOutputStream()
        java.io.ObjectOutputStream(bytes).use { it.writeObject(values) }
        @Suppress("UNCHECKED_CAST")
        val copy =
            java.io.ObjectInputStream(
                bytes.toByteArray().inputStream(),
            ).use { it.readObject() } as Map<String, Any?>
        return SavedStateHandle(copy)
    }

    private fun viewModel(handle: SavedStateHandle = handle()) =
        PoleGpsMeasureViewModel(
            handle,
            repository,
            source,
            exif,
            photoLocation,
            clock,
            validator,
        )

    private fun PoleGpsMeasureViewModel.captureAndConfirm(
        file: File,
        hasLocationPermission: Boolean,
        onDone: () -> Unit,
    ) {
        if (hasLocationPermission) startWatchingLocation()
        onCameraPhotoReturned(file, hasLocationPermission)
        confirmCameraPhoto(file, onDone)
    }

    @Test
    fun `starts in Loading then shows the pole label and previous position once permission is granted`() =
        runTest {
            val vm = viewModel()
            vm.onPermissionGranted()
            val state = vm.state.value as PoleGpsMeasureUiState.Success
            assertEquals("Cột 3 (P-1)", state.poleLabel)
            assertEquals(3, state.previous?.position)
        }

    @Test
    fun `a pole outside the order is Empty`() =
        runTest {
            coEvery { repository.poleReference("WO-1", "P-1") } returns null
            val vm = viewModel()
            vm.onPermissionGranted()
            assertEquals(PoleGpsMeasureUiState.Empty, vm.state.value)
        }

    @Test
    fun `denied permission is an Error that explains the cause`() =
        runTest {
            val vm = viewModel()
            vm.onPermissionDenied()
            assertTrue((vm.state.value as PoleGpsMeasureUiState.Error).message.contains("quyền vị trí"))
        }

    @Test
    fun `camera confirmation with location permission saves the fix from the gps source`() =
        runTest {
            fixesFlow = flowOf(GpsFix(10.5, 106.5, 7.0, Instant.ofEpochSecond(42), 1_000_000_000L))
            val vm = viewModel()
            val file = testFile("p1.jpg")
            var done = false
            vm.captureAndConfirm(file, hasLocationPermission = true) { done = true }
            coVerify {
                repository.saveCapturedPhoto(
                    "WO-1",
                    "P-1",
                    file.absolutePath,
                    10.5,
                    106.5,
                    7.0,
                    Instant.ofEpochSecond(42),
                )
            }
            assertTrue(done)
        }

    private fun poleAccepting(accepts: Boolean) {
        coEvery { repository.poleReference("WO-1", "P-1") } returns
            PoleReference("P-1", 3, null, null, acceptsLampState = accepts)
    }

    private fun verifySavedLabel(expected: ObservedLampState?) =
        coVerify(exactly = 1) {
            repository.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any(), expected)
        }

    @Test
    fun `the chosen lamp label is saved with the photo`() =
        runTest {
            poleAccepting(true)
            val vm = viewModel()
            assertTrue(vm.acceptsLampState.value)
            vm.onLampStateSelected(ObservedLampState.OFF)
            vm.captureAndConfirm(testFile("p1.jpg"), hasLocationPermission = true) {}
            verifySavedLabel(ObservedLampState.OFF)
        }

    @Test
    fun `no choice saves no lamp label`() =
        runTest {
            poleAccepting(true)
            viewModel().captureAndConfirm(testFile("p1.jpg"), hasLocationPermission = true) {}
            verifySavedLabel(null)
        }

    @Test
    fun `a new photo starts without the previous lamp label`() =
        runTest {
            poleAccepting(true)
            val vm = viewModel()
            vm.onLampStateSelected(ObservedLampState.ON)
            vm.clearLampState()
            assertNull(vm.lampState.value)
            vm.captureAndConfirm(testFile("p1.jpg"), hasLocationPermission = true) {}
            verifySavedLabel(null)
        }

    @Test
    fun `a pole that already had a position never saves a lamp label`() =
        runTest {
            poleAccepting(false)
            val vm = viewModel()
            assertFalse(vm.acceptsLampState.value)
            vm.onLampStateSelected(ObservedLampState.OFF)
            vm.captureAndConfirm(testFile("p1.jpg"), hasLocationPermission = true) {}
            verifySavedLabel(null)
        }

    private fun poleWithPosition() {
        coEvery { repository.routeGeometry("WO-1") } returns route
        coEvery { repository.poleReference("WO-1", "P-1") } returns
            PoleReference("P-1", 3, 10.0, 106.0, acceptsLampState = true, mayKeepPosition = true)
        fixesFlow = flowOf(GpsFix(10.0005, 106.0005, 4.0, Instant.ofEpochSecond(1), 1_000_000_000L))
    }

    @Test
    fun `a pole with a position is moved by default and checked against the corridor`() =
        runTest {
            poleWithPosition()
            val vm = viewModel()
            vm.onPermissionGranted()
            assertTrue(vm.mayKeepPosition.value)
            assertFalse(vm.keepPosition.value)
            vm.onLampStateSelected(ObservedLampState.ON)
            vm.captureAndConfirm(testFile("p1.jpg"), hasLocationPermission = true) {}
            assertTrue(vm.pendingCorridor.value is CorridorCheck.Outside)
            vm.confirmOutsideCorridor()
            coVerify(exactly = 1) {
                repository.saveCapturedPhoto("WO-1", "P-1", any(), 10.0005, 106.0005, 4.0, any(), ObservedLampState.ON)
            }
        }

    @Test
    fun `a kept position skips the corridor and needs a lamp state`() =
        runTest {
            poleWithPosition()
            val vm = viewModel()
            vm.onPermissionGranted()
            vm.onKeepPositionChanged(true)
            vm.captureAndConfirm(testFile("p1.jpg"), hasLocationPermission = true) {}
            assertNull(vm.pendingCorridor.value)
            coVerify(exactly = 0) { repository.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any()) }
            vm.onLampStateSelected(ObservedLampState.OFF)
            vm.captureAndConfirm(testFile("p2.jpg"), hasLocationPermission = true) {}
            coVerify(exactly = 1) {
                repository.saveCapturedPhoto(
                    "WO-1",
                    "P-1",
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    ObservedLampState.OFF,
                    keepPosition = true,
                )
            }
        }

    @Test
    fun `a pole without a position cannot keep one`() =
        runTest {
            poleAccepting(true)
            val vm = viewModel()
            vm.onKeepPositionChanged(true)
            assertFalse(vm.mayKeepPosition.value)
            vm.captureAndConfirm(testFile("p1.jpg"), hasLocationPermission = true) {}
            coVerify(exactly = 1) {
                repository.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any(), null, false)
            }
        }

    @Test
    fun `a library photo keeps the chosen lamp label`() =
        runTest {
            poleAccepting(true)
            every { photoLocation.read(any()) } returns PhotoLocation(10.1, 106.1, Instant.ofEpochSecond(42))
            val vm = viewModel()
            vm.onGalleryPhotoPicked(testFile("g.jpg")) {}
            vm.onLampStateSelected(ObservedLampState.ON)
            vm.acceptOldPhoto()
            vm.confirmGalleryPhoto()
            verifySavedLabel(ObservedLampState.ON)
        }

    @Test
    fun `camera confirmation without location permission saves nothing and flags the missing location`() =
        runTest {
            val vm = viewModel()
            var done = false
            vm.captureAndConfirm(testFile("p1.jpg"), hasLocationPermission = false) { done = true }
            coVerify(exactly = 0) { repository.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any()) }
            assertTrue(vm.locationMissing.value)
            assertFalse(done)
        }

    @Test
    fun `camera confirmation saves nothing and flags the missing location when no gps fix ever arrives`() =
        runTest {
            fixesFlow = flow { awaitCancellation() }
            val vm = viewModel()
            var done = false
            vm.captureAndConfirm(testFile("p1.jpg"), hasLocationPermission = true) { done = true }
            coVerify(exactly = 0) { repository.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any()) }
            assertTrue(vm.locationMissing.value)
            assertFalse(done)
        }

    @Test
    fun `retaking with location permission after a missing fix saves the new photo`() =
        runTest {
            fixesFlow = flowOf(GpsFix(10.5, 106.5, 7.0, Instant.ofEpochSecond(42), 1_000_000_000L))
            val vm = viewModel()
            val file = testFile("p1.jpg")
            var done = false
            vm.captureAndConfirm(testFile("before-permission.jpg"), hasLocationPermission = false) {}
            vm.captureAndConfirm(file, hasLocationPermission = true) { done = true }
            coVerify {
                repository.saveCapturedPhoto(
                    "WO-1",
                    "P-1",
                    file.absolutePath,
                    10.5,
                    106.5,
                    7.0,
                    Instant.ofEpochSecond(42),
                )
            }
            assertFalse(vm.locationMissing.value)
            assertTrue(done)
        }

    @Test
    fun `startWatchingLocation keeps currentFix updated with the latest gps fix`() =
        runTest {
            fixesFlow = flowOf(GpsFix(11.0, 107.0, 5.0, Instant.ofEpochSecond(99), 1_000_000_000L))
            val vm = viewModel()
            vm.startWatchingLocation()
            assertEquals(GpsFix(11.0, 107.0, 5.0, Instant.ofEpochSecond(99), 1_000_000_000L), vm.currentFix.value)
        }

    @Test
    fun `camera confirmation reuses an already-known fix without subscribing to the gps source again`() =
        runTest {
            var subscriptions = 0
            val trackedSource =
                object : GpsFixSource {
                    override fun fixes(): Flow<GpsFix> =
                        flow {
                            subscriptions++
                            emit(GpsFix(12.0, 108.0, 6.0, Instant.ofEpochSecond(7), 1_000_000_000L))
                            awaitCancellation()
                        }
                }
            val vm =
                PoleGpsMeasureViewModel(
                    handle(),
                    repository,
                    trackedSource,
                    exif,
                    photoLocation,
                    clock,
                )
            vm.startWatchingLocation()
            assertEquals(GpsFix(12.0, 108.0, 6.0, Instant.ofEpochSecond(7), 1_000_000_000L), vm.currentFix.value)

            val file = testFile("p1.jpg")
            var done = false
            vm.captureAndConfirm(file, hasLocationPermission = true) { done = true }

            assertEquals(1, subscriptions)
            coVerify {
                repository.saveCapturedPhoto(
                    "WO-1",
                    "P-1",
                    file.absolutePath,
                    12.0,
                    108.0,
                    6.0,
                    Instant.ofEpochSecond(7),
                )
            }
            assertTrue(done)
        }

    @Test
    fun `camera confirmation writes the fix into EXIF then saves the value read back from EXIF`() =
        runTest {
            fixesFlow = flowOf(GpsFix(10.5, 106.5, 7.0, Instant.ofEpochSecond(42), 1_000_000_000L))
            val vm = viewModel()
            val file = testFile("p1.jpg")
            every { exif.read(file) } returns (11.1 to 107.1)

            vm.captureAndConfirm(file, hasLocationPermission = true) {}

            verify { exif.write(file, 10.5, 106.5) }
            coVerify {
                repository.saveCapturedPhoto(
                    "WO-1",
                    "P-1",
                    file.absolutePath,
                    11.1,
                    107.1,
                    7.0,
                    Instant.ofEpochSecond(42),
                )
            }
        }

    @Test
    fun `without a gps fix, EXIF is never touched`() =
        runTest {
            val vm = viewModel()
            val file = testFile("p1.jpg")

            vm.captureAndConfirm(file, hasLocationPermission = false) {}

            verify(exactly = 0) { exif.write(any(), any(), any()) }
        }

    @Test
    fun `low accuracy requires confirmation and saves exact candidate once`() =
        runTest {
            fixesFlow = flowOf(GpsFix(10.5, 106.5, 35.0, Instant.ofEpochSecond(42), 1_000_000_000L))
            val vm = viewModel()
            val file = testFile("poor.jpg")
            vm.captureAndConfirm(file, true) {}
            assertEquals(35.0, vm.pendingConfirmation.value?.accuracyM)
            verify(exactly = 0) { exif.write(any(), any(), any()) }
            vm.confirmLowAccuracy()
            vm.confirmLowAccuracy()
            coVerify(exactly = 1) {
                repository.saveCapturedPhoto(
                    "WO-1",
                    "P-1",
                    file.absolutePath,
                    10.5,
                    106.5,
                    35.0,
                    Instant.ofEpochSecond(42),
                )
            }
        }

    @Test
    fun `late low accuracy confirmation uses the fix valid at capture`() =
        runTest {
            fixesFlow = flowOf(GpsFix(10.5, 106.5, 35.0, Instant.ofEpochSecond(42), 1_000_000_000L))
            val vm = viewModel()
            val file = testFile("poor.jpg")
            vm.captureAndConfirm(file, true) {}
            nowNanos = 11_000_000_001L
            vm.confirmLowAccuracy()

            verify { exif.write(file, 10.5, 106.5) }
            coVerify {
                repository.saveCapturedPhoto("WO-1", "P-1", file.absolutePath, 10.5, 106.5, 35.0, any())
            }
        }

    @Test
    fun `stop cancels observer and repeated start has one subscription`() =
        runTest {
            var active = 0
            fixesFlow =
                flow {
                    active++
                    try {
                        awaitCancellation()
                    } finally {
                        active--
                    }
                }
            val vm = viewModel()
            vm.startWatchingLocation()
            vm.startWatchingLocation()
            assertEquals(1, active)
            vm.stopWatchingLocation()
            assertEquals(0, active)
        }

    @Test
    fun `a photo returned after the screen was recreated keeps the fresh sample taken before`() =
        runTest {
            val beforeRotation = GpsFix(10.1, 106.1, 4.0, Instant.ofEpochSecond(1), 1_000_000_000L)
            val vm = viewModel()
            vm.startWatchingLocation()
            vm.stopWatchingLocation()
            fixesFlow = flow { awaitCancellation() }
            vm.startWatchingLocation()
            nowNanos = 3_000_000_000L
            val file = testFile("rotated.jpg")

            vm.onCameraPhotoReturned(file, true)

            assertEquals(beforeRotation, vm.cameraPhoto.value?.fix)
            vm.stopWatchingLocation()
        }

    @Test
    fun `stale sample is rejected without touching EXIF or repository`() =
        runTest {
            val vm = viewModel()
            val file = testFile("stale.jpg")
            vm.startWatchingLocation()
            nowNanos = 11_000_000_001L
            vm.onCameraPhotoReturned(file, true)
            vm.confirmCameraPhoto(file) {}
            assertTrue(vm.locationMissing.value)
            verify(exactly = 0) { exif.write(any(), any(), any()) }
            coVerify(exactly = 0) { repository.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any()) }
            vm.stopWatchingLocation()
        }

    @Test
    fun `subscription failure is recoverable without fake coordinates`() =
        runTest {
            fixesFlow = flow { throw SecurityException("revoked") }
            val vm = viewModel()
            vm.startWatchingLocation()
            assertTrue(vm.locationMissing.value)
            vm.captureAndConfirm(testFile("denied.jpg"), false) {}
            verify(exactly = 0) { exif.write(any(), any(), any()) }
        }

    @Test
    fun `confirmation keeps its candidate even when observer receives a newer fix`() =
        runTest {
            val updates = MutableSharedFlow<GpsFix>(replay = 1)
            updates.emit(GpsFix(10.5, 106.5, 35.0, Instant.ofEpochSecond(42), 1_000_000_000L))
            fixesFlow = updates
            val vm = viewModel()
            val file = testFile("original.jpg")
            vm.captureAndConfirm(file, true) {}
            updates.emit(GpsFix(11.5, 107.5, 5.0, Instant.ofEpochSecond(43), 1_000_000_000L))
            vm.confirmLowAccuracy()
            verify { exif.write(file, 10.5, 106.5) }
            coVerify(exactly = 1) {
                repository.saveCapturedPhoto(
                    "WO-1",
                    "P-1",
                    file.absolutePath,
                    10.5,
                    106.5,
                    35.0,
                    Instant.ofEpochSecond(42),
                )
            }
            vm.stopWatchingLocation()
        }

    @Test
    fun `confirmation uses the camera return fix even after processing and newer GPS samples`() =
        runTest {
            val capturedFix = GpsFix(10.5, 106.5, 7.0, Instant.ofEpochSecond(42), 1_000_000_000L)
            val newerFix = GpsFix(11.5, 107.5, 5.0, Instant.ofEpochSecond(43), 12_000_000_000L)
            val updates = MutableSharedFlow<GpsFix>(replay = 1)
            updates.emit(capturedFix)
            fixesFlow = updates
            val vm = viewModel()
            val file = testFile("original.jpg")

            vm.startWatchingLocation()
            vm.onCameraPhotoReturned(file, true)
            nowNanos = newerFix.elapsedRealtimeNanos
            updates.emit(newerFix)
            assertEquals(newerFix, vm.currentFix.value)
            assertEquals(capturedFix, vm.cameraPhoto.value?.fix)
            vm.confirmCameraPhoto(file) {}

            verify { exif.write(file, 10.5, 106.5) }
            coVerify(exactly = 1) {
                repository.saveCapturedPhoto(
                    "WO-1",
                    "P-1",
                    file.absolutePath,
                    10.5,
                    106.5,
                    7.0,
                    capturedFix.capturedAt,
                )
            }
            vm.stopWatchingLocation()
        }

    @Test
    fun `a fix received after a camera return with no sample requires a new photo`() =
        runTest {
            val updates = MutableSharedFlow<GpsFix>(replay = 1)
            fixesFlow = updates
            val vm = viewModel()
            val missingFixPhoto = testFile("no-fix.jpg")
            val retake = testFile("retake.jpg")

            vm.startWatchingLocation()
            vm.onCameraPhotoReturned(missingFixPhoto, true)
            updates.emit(GpsFix(10.5, 106.5, 7.0, Instant.ofEpochSecond(42), 1_000_000_000L))
            vm.confirmCameraPhoto(missingFixPhoto) {}

            assertTrue(vm.locationMissing.value)
            verify(exactly = 0) { exif.write(any(), any(), any()) }
            coVerify(exactly = 0) { repository.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any()) }

            vm.onCameraPhotoReturned(retake, true)
            vm.confirmCameraPhoto(retake) {}
            assertFalse(vm.locationMissing.value)
            coVerify(exactly = 1) {
                repository.saveCapturedPhoto("WO-1", "P-1", retake.absolutePath, 10.5, 106.5, 7.0, any())
            }
            vm.stopWatchingLocation()
        }

    @Test
    fun `invalid sample cannot write EXIF or Room`() =
        runTest {
            fixesFlow = flowOf(GpsFix(Double.NaN, 106.5, -1.0, Instant.ofEpochSecond(42), 1_000_000_000L))
            val vm = viewModel()
            vm.captureAndConfirm(testFile("invalid.jpg"), true) {}
            verify(exactly = 0) { exif.write(any(), any(), any()) }
            coVerify(exactly = 0) { repository.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any()) }
            assertTrue(vm.locationMissing.value)
            vm.stopWatchingLocation()
        }

    @Test
    fun `saving failure releases loading so same photo can be retried`() =
        runTest {
            coEvery { repository.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any()) } throws
                IllegalStateException("disk unavailable")
            val vm = viewModel()
            val file = testFile("retry.jpg")
            var done = false
            vm.captureAndConfirm(file, true) { done = true }
            assertFalse(vm.isSaving.value)
            assertTrue(vm.cameraSaveFailed.value)
            assertFalse(done)
            coEvery { repository.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any()) } returns Unit
            vm.confirmCameraPhoto(file) { done = true }
            assertTrue(done)
        }

    private val route = "LINESTRING (106 10, 106.001 10)"

    @Test
    fun `a fix outside the corridor waits for confirmation before saving`() =
        runTest {
            coEvery { repository.routeGeometry("WO-1") } returns route
            fixesFlow = flowOf(GpsFix(10.0005, 106.0005, 4.0, Instant.ofEpochSecond(1), 1_000_000_000L))
            val vm = viewModel()
            vm.onPermissionGranted()
            vm.captureAndConfirm(testFile("p1.jpg"), hasLocationPermission = true) {}
            assertTrue(vm.pendingCorridor.value is CorridorCheck.Outside)
            coVerify(exactly = 0) { repository.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any()) }
            vm.confirmOutsideCorridor()
            coVerify { repository.saveCapturedPhoto("WO-1", "P-1", any(), 10.0005, 106.0005, 4.0, any()) }
            assertNull(vm.pendingCorridor.value)
        }

    @Test
    fun `dismissing the corridor warning closes it without saving or measuring again`() =
        runTest {
            coEvery { repository.routeGeometry("WO-1") } returns route
            fixesFlow = flowOf(GpsFix(10.0005, 106.0005, 4.0, Instant.ofEpochSecond(1), 1_000_000_000L))
            val vm = viewModel()
            vm.onPermissionGranted()
            vm.captureAndConfirm(testFile("p1.jpg"), hasLocationPermission = true) {}
            assertTrue(vm.pendingCorridor.value is CorridorCheck.Outside)

            vm.dismissWarning()

            assertNull(vm.pendingCorridor.value)
            assertNull(vm.pendingConfirmation.value)
            assertFalse(vm.isSaving.value)
            coVerify(exactly = 0) { repository.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any()) }
        }

    @Test
    fun `a fix inside the corridor saves without asking`() =
        runTest {
            coEvery { repository.routeGeometry("WO-1") } returns route
            fixesFlow = flowOf(GpsFix(10.0001, 106.0005, 4.0, Instant.ofEpochSecond(1), 1_000_000_000L))
            val vm = viewModel()
            vm.onPermissionGranted()
            vm.captureAndConfirm(testFile("p1.jpg"), hasLocationPermission = true) {}
            assertNull(vm.pendingCorridor.value)
            coVerify { repository.saveCapturedPhoto("WO-1", "P-1", any(), 10.0001, 106.0005, 4.0, any()) }
        }

    @Test
    fun `no cached route saves without asking`() =
        runTest {
            fixesFlow = flowOf(GpsFix(10.5, 106.5, 4.0, Instant.ofEpochSecond(1), 1_000_000_000L))
            val vm = viewModel()
            vm.onPermissionGranted()
            vm.captureAndConfirm(testFile("p1.jpg"), hasLocationPermission = true) {}
            assertNull(vm.pendingCorridor.value)
            coVerify { repository.saveCapturedPhoto("WO-1", "P-1", any(), 10.5, 106.5, 4.0, any()) }
        }

    @Test
    fun `confirming outside the corridor saves the warned fix even after it went stale`() =
        runTest {
            coEvery { repository.routeGeometry("WO-1") } returns route
            fixesFlow = flowOf(GpsFix(10.0005, 106.0005, 4.0, Instant.ofEpochSecond(1), 1_000_000_000L))
            val vm = viewModel()
            vm.onPermissionGranted()
            vm.captureAndConfirm(testFile("p1.jpg"), hasLocationPermission = true) {}
            nowNanos += 11_000_000_000L
            vm.confirmOutsideCorridor()
            coVerify { repository.saveCapturedPhoto("WO-1", "P-1", any(), 10.0005, 106.0005, 4.0, any()) }
            assertFalse(vm.locationMissing.value)
        }

    @Test
    fun `changing the photo while an outside corridor warning is open discards the old warning`() =
        runTest {
            coEvery { repository.routeGeometry("WO-1") } returns route
            val updates = MutableSharedFlow<GpsFix>(replay = 1)
            updates.emit(GpsFix(10.0005, 106.0005, 4.0, Instant.ofEpochSecond(1), 1_000_000_000L))
            fixesFlow = updates
            val vm = viewModel()
            val original = testFile("outside.jpg")
            val replacement = testFile("inside.jpg")
            vm.onPermissionGranted()
            vm.captureAndConfirm(original, true) {}
            assertTrue(vm.pendingCorridor.value is CorridorCheck.Outside)

            updates.emit(GpsFix(10.0, 106.0005, 4.0, Instant.ofEpochSecond(2), 1_000_000_000L))
            vm.onCameraPhotoReturned(replacement, true)
            vm.confirmOutsideCorridor()
            assertNull(vm.pendingCorridor.value)
            coVerify(exactly = 0) { repository.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any()) }

            vm.confirmCameraPhoto(replacement) {}
            coVerify(exactly = 1) {
                repository.saveCapturedPhoto("WO-1", "P-1", replacement.absolutePath, 10.0, 106.0005, 4.0, any())
            }
            vm.stopWatchingLocation()
        }

    @Test
    fun `changing the photo while a low accuracy warning is open discards the old warning`() =
        runTest {
            val updates = MutableSharedFlow<GpsFix>(replay = 1)
            updates.emit(GpsFix(10.5, 106.5, 35.0, Instant.ofEpochSecond(42), 1_000_000_000L))
            fixesFlow = updates
            val vm = viewModel()
            val original = testFile("poor.jpg")
            val replacement = testFile("clear.jpg")
            vm.captureAndConfirm(original, true) {}
            assertEquals(35.0, vm.pendingConfirmation.value?.accuracyM)

            updates.emit(GpsFix(11.5, 107.5, 5.0, Instant.ofEpochSecond(43), 1_000_000_000L))
            vm.onCameraPhotoReturned(replacement, true)
            vm.confirmLowAccuracy()
            assertNull(vm.pendingConfirmation.value)
            verify(exactly = 0) { exif.write(any(), any(), any()) }
            vm.confirmCameraPhoto(replacement) {}
            verify(exactly = 1) { exif.write(replacement, 11.5, 107.5) }
            vm.stopWatchingLocation()
        }

    @Test
    fun `shift from the stored position is shown only when one exists`() =
        runTest {
            val fix = GpsFix(10.0001, 106.0, 4.0, Instant.ofEpochSecond(1), 1_000_000_000L)
            val vm = viewModel()
            vm.onPermissionGranted()
            assertEquals(11.1, vm.shiftFromStored(fix)!!, 0.1)
            coEvery { repository.poleReference("WO-1", "P-1") } returns PoleReference("P-1", 3, 0.0, 0.0)
            val zero = viewModel().also { it.onPermissionGranted() }
            assertNull(zero.shiftFromStored(fix))
            coEvery { repository.poleReference("WO-1", "P-1") } returns PoleReference("P-1", 3, null, null)
            val missing = viewModel().also { it.onPermissionGranted() }
            assertNull(missing.shiftFromStored(fix))
        }

    @Test
    fun `stopping GPS keeps the gallery review and rejects future EXIF`() =
        runTest {
            val file = File.createTempFile("pole", ".jpg")
            try {
                every { photoLocation.read(file) } returns PhotoLocation(10.0, 106.0, galleryTime)
                val vm = viewModel()
                vm.onGalleryPhotoPicked(file) {}
                vm.stopWatchingLocation()
                assertEquals(galleryTime, vm.galleryFix.value?.capturedAt)
                every { photoLocation.read(file) } returns PhotoLocation(10.0, 106.0, Instant.now().plusSeconds(600))
                vm.onGalleryPhotoPicked(file) {}
                assertNull(vm.galleryFix.value)
                assertTrue(vm.galleryRejection.value != null)
            } finally {
                file.delete()
            }
        }

    @Test
    fun `new viewmodel keeps original metadata and old photo consent for this file only`() =
        runTest {
            val state = handle()
            val file = galleryFile
            every { photoLocation.read(file) } returns PhotoLocation(10.0, 106.0, galleryTime)
            val first = viewModel(state)
            first.onGalleryPhotoPicked(file) { error("old navigation callback") }
            assertEquals(galleryTime, viewModel(restored(state)).oldPhotoWarning.value?.takenAt)
            first.acceptOldPhoto()
            every { photoLocation.read(file) } returns null
            val next = viewModel(restored(state))
            assertNull(next.oldPhotoWarning.value)
            assertEquals(galleryTime, next.galleryFix.value?.capturedAt)
            next.confirmGalleryPhoto()
            coVerify(exactly = 1) {
                repository.saveCapturedPhoto("WO-1", "P-1", file.absolutePath, 10.0, 106.0, null, galleryTime)
            }
            val other = testFile("other.jpg")
            every { photoLocation.read(other) } returns PhotoLocation(10.0, 106.0, galleryTime)
            first.onGalleryPhotoPicked(other) {}
            assertEquals(galleryTime, first.oldPhotoWarning.value?.takenAt)
            other.delete()
            val missing = viewModel(restored(state))
            assertNull(missing.galleryFix.value)
            assertTrue(missing.galleryRejection.value != null)
        }

    @Test
    fun `new viewmodel restores frozen camera sample without observing GPS or using a newer fix`() =
        runTest {
            val state = handle()
            val first = viewModel(state)
            val file = testFile("restored.jpg")
            first.startWatchingLocation()
            first.onCameraPhotoReturned(file, true)
            val frozen = first.cameraPhoto.value
            nowNanos += 30_000_000_000L
            val next = viewModel(restored(state))
            assertEquals(frozen, next.cameraPhoto.value)
            next.confirmCameraPhoto(file) {}
            coVerify { repository.saveCapturedPhoto("WO-1", "P-1", file.absolutePath, 10.1, 106.1, 4.0, any()) }
        }

    @Test
    fun `restored camera and gallery wait for pole and route before corridor and lamp save`() =
        runTest {
            for (gallery in listOf(false, true)) {
                val file = testFile("delayed-$gallery.jpg")
                val state = handle()
                val reference = PoleReference("P-1", 1, 10.0, 106.0, acceptsLampState = true)
                coEvery { repository.poleReference(any(), any()) } returns reference
                coEvery { repository.routeGeometry(any()) } returns route
                val first = viewModel(state)
                first.onPermissionGranted()
                first.onLampStateSelected(ObservedLampState.ON)
                if (gallery) {
                    every { photoLocation.read(file) } returns PhotoLocation(10.5, 106.5, galleryTime)
                    first.onGalleryPhotoPicked(file) {}
                    first.acceptOldPhoto()
                } else {
                    first.startWatchingLocation()
                    first.onCameraPhotoReturned(file, true)
                }
                val pole = kotlinx.coroutines.CompletableDeferred<PoleReference>()
                val geometry = kotlinx.coroutines.CompletableDeferred<String>()
                coEvery { repository.poleReference(any(), any()) } coAnswers { pole.await() }
                coEvery { repository.routeGeometry(any()) } coAnswers { geometry.await() }
                val next = viewModel(restored(state))
                next.onPermissionGranted()

                fun confirm() {
                    if (gallery) next.confirmGalleryPhoto() else next.confirmCameraPhoto(file) {}
                }
                confirm()
                pole.complete(reference)
                confirm()
                assertNull(next.pendingCorridor.value)
                coVerify(exactly = 0) {
                    repository.saveCapturedPhoto(any(), any(), file.absolutePath, any(), any(), any(), any(), any())
                }
                geometry.complete(route)
                confirm()
                assertTrue(next.pendingCorridor.value is CorridorCheck.Outside)
                next.confirmOutsideCorridor()
                coVerify(exactly = 1) {
                    repository.saveCapturedPhoto(
                        any(),
                        any(),
                        file.absolutePath,
                        any(),
                        any(),
                        any(),
                        any(),
                        ObservedLampState.ON,
                    )
                }
            }
        }

    private val galleryFile get() = testFile("gallery.jpg")
    private val galleryTime = Instant.parse("2026-09-28T14:59:34Z")

    @Test
    fun `a gallery photo is saved with its own exif position and time, even when picked long ago`() =
        runTest {
            every { photoLocation.read(galleryFile) } returns PhotoLocation(10.0, 106.0005, galleryTime)
            val vm = viewModel()
            vm.onPermissionGranted()
            var done = false
            vm.onGalleryPhotoPicked(galleryFile) { done = true }
            assertEquals(GpsFix(10.0, 106.0005, null, galleryTime, 1_000_000_000L), vm.galleryFix.value)

            nowNanos = 120_000_000_000L
            assertEquals(galleryTime, vm.oldPhotoWarning.value?.takenAt)
            vm.confirmGalleryPhoto()
            assertFalse(done)
            vm.acceptOldPhoto()
            vm.confirmGalleryPhoto()

            coVerify {
                repository.saveCapturedPhoto("WO-1", "P-1", galleryFile.absolutePath, 10.0, 106.0005, null, galleryTime)
            }
            verify(exactly = 0) { exif.write(any(), any(), any()) }
            assertTrue(done)
            assertFalse(vm.locationMissing.value)
        }

    @Test
    fun `a gallery photo without gps is rejected and nothing is saved`() =
        runTest {
            every { photoLocation.read(galleryFile) } returns null
            val vm = viewModel()
            vm.onGalleryPhotoPicked(galleryFile) {}
            vm.acceptOldPhoto()
            vm.confirmGalleryPhoto()
            assertTrue(vm.galleryRejection.value!!.contains("không có vị trí"))
            assertNull(vm.galleryFix.value)
            coVerify(exactly = 0) { repository.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any()) }
            vm.dismissGalleryRejection()
            assertNull(vm.galleryRejection.value)
        }

    @Test
    fun `a gallery photo without a capture time is rejected`() =
        runTest {
            every { photoLocation.read(galleryFile) } returns PhotoLocation(10.0, 106.0, null)
            val vm = viewModel()
            vm.onGalleryPhotoPicked(galleryFile) {}
            assertTrue(vm.galleryRejection.value!!.contains("giờ chụp"))
            assertNull(vm.galleryFix.value)
        }

    @Test
    fun `an unreadable gallery photo is rejected instead of crashing`() =
        runTest {
            every { photoLocation.read(galleryFile) } throws IllegalStateException("broken")
            val vm = viewModel()
            vm.onGalleryPhotoPicked(galleryFile) {}
            assertTrue(vm.galleryRejection.value!!.contains("không có vị trí"))
        }

    @Test
    fun `a gallery photo outside the corridor asks first and then saves without touching its exif`() =
        runTest {
            coEvery { repository.routeGeometry("WO-1") } returns route
            every { photoLocation.read(galleryFile) } returns PhotoLocation(10.0005, 106.0005, galleryTime)
            val vm = viewModel()
            vm.onPermissionGranted()
            vm.onGalleryPhotoPicked(galleryFile) {}
            vm.acceptOldPhoto()
            vm.confirmGalleryPhoto()
            assertTrue(vm.pendingCorridor.value is CorridorCheck.Outside)
            coVerify(exactly = 0) { repository.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any()) }

            vm.confirmOutsideCorridor()

            coVerify {
                repository.saveCapturedPhoto(
                    "WO-1",
                    "P-1",
                    galleryFile.absolutePath,
                    10.0005,
                    106.0005,
                    null,
                    galleryTime,
                )
            }
            verify(exactly = 0) { exif.write(any(), any(), any()) }
        }
}
