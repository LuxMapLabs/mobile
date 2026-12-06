package com.luxmap.feature.workorder.polegps.ui.measure

import android.Manifest
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Parcel
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.SavedStateHandle
import androidx.test.platform.app.InstrumentationRegistry
import com.luxmap.core.camera.ExifPhotoLocationReader
import com.luxmap.core.camera.PhotoGpsExif
import com.luxmap.core.camera.PhotoLocationReader
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.feature.workorder.polegps.data.GpsClock
import com.luxmap.feature.workorder.polegps.data.GpsFix
import com.luxmap.feature.workorder.polegps.data.GpsFixSource
import com.luxmap.feature.workorder.polegps.data.PoleGpsRepository
import com.luxmap.feature.workorder.polegps.data.PoleReference
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.io.OutputStream
import java.time.Instant

class PoleGpsMeasureLifecycleTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun denied_permission_then_retry_and_disposal_manage_exactly_one_observer() {
        var active = 0
        val permission = mutableStateOf(false)
        val visible = mutableStateOf(true)
        val source =
            object : GpsFixSource {
                override fun fixes() =
                    flow<GpsFix> {
                        active++
                        try {
                            awaitCancellation()
                        } finally {
                            active--
                        }
                    }
            }
        lateinit var vm: PoleGpsMeasureViewModel
        rule.runOnUiThread {
            vm =
                PoleGpsMeasureViewModel(
                    SavedStateHandle(mapOf("workOrderId" to "WO-1", "poleId" to "P-1")),
                    mockk<PoleGpsRepository>(relaxed = true), source, mockk<PhotoGpsExif>(relaxed = true),
                    mockk<PhotoLocationReader>(relaxed = true), GpsClock(),
                )
        }
        rule.setContent { if (visible.value) LocationWatchingEffect(permission.value, vm) }
        rule.runOnIdle {
            assertEquals(0, active)
            permission.value = true
        }
        rule.waitForIdle()
        rule.runOnIdle {
            assertEquals(1, active)
            vm.startWatchingLocation()
            assertEquals(1, active)
        }
        rule.runOnIdle { permission.value = false }
        rule.waitForIdle()
        rule.runOnIdle {
            assertEquals(0, active)
            permission.value = true
        }
        rule.waitForIdle()
        rule.runOnIdle {
            assertEquals(1, active)
            visible.value = false
        }
        rule.waitForIdle()
        rule.runOnIdle { assertEquals(0, active) }
    }

    @Test
    fun denied_permission_retry_starts_GPS_before_camera_and_cancel_saves_nothing() {
        var active = 0
        var activeAtCamera = 0
        var cameraLaunches = 0
        var grant = false
        var backed = 0
        val visible = mutableStateOf(true)
        val source =
            object : GpsFixSource {
                override fun fixes() =
                    flow<GpsFix> {
                        active++
                        try {
                            awaitCancellation()
                        } finally {
                            active--
                        }
                    }
            }
        val repository = mockk<PoleGpsRepository>(relaxed = true)
        coEvery { repository.poleReference("WO-1", "P-1") } returns PoleReference("P-1", 1, 10.0, 106.0)
        lateinit var vm: PoleGpsMeasureViewModel
        rule.runOnUiThread {
            vm =
                PoleGpsMeasureViewModel(
                    SavedStateHandle(mapOf("workOrderId" to "WO-1", "poleId" to "P-1")),
                    repository, source, mockk<PhotoGpsExif>(relaxed = true),
                    mockk<PhotoLocationReader>(relaxed = true), GpsClock(),
                )
        }
        val registry =
            object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int,
                    contract: ActivityResultContract<I, O>,
                    input: I,
                    options: ActivityOptionsCompat?,
                ) {
                    when (contract) {
                        is ActivityResultContracts.RequestMultiplePermissions ->
                            dispatchResult(
                                requestCode,
                                mapOf(
                                    Manifest.permission.CAMERA to grant,
                                    Manifest.permission.ACCESS_FINE_LOCATION to grant,
                                ),
                            )
                        is ActivityResultContracts.TakePicture -> {
                            cameraLaunches++
                            activeAtCamera = active
                            dispatchResult(requestCode, false)
                        }
                    }
                }
            }
        val owner =
            object : ActivityResultRegistryOwner {
                override val activityResultRegistry = registry
            }
        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        val deniedContext =
            object : ContextWrapper(targetContext) {
                override fun checkPermission(
                    permission: String,
                    pid: Int,
                    uid: Int,
                ) = PackageManager.PERMISSION_DENIED
            }
        rule.setContent {
            CompositionLocalProvider(
                LocalContext provides deniedContext,
                LocalActivityResultRegistryOwner provides owner,
            ) {
                LuxMapTheme {
                    if (visible.value) {
                        PoleGpsMeasureRoute(onBack = {
                            backed++
                            visible.value = false
                        }, viewModel = vm)
                    }
                }
            }
        }
        rule.onNodeWithText("Chụp ảnh").performClick()
        rule.onNodeWithText("Cần cấp quyền vị trí", substring = true).assertExists()
        rule.runOnIdle {
            assertEquals(0, cameraLaunches)
            assertEquals(0, active)
            grant = true
        }
        rule.onNodeWithText("Thử lại").performClick()
        rule.waitForIdle()
        rule.runOnIdle {
            assertEquals(1, cameraLaunches)
            assertEquals(1, activeAtCamera)
            assertEquals(1, backed)
            assertEquals(0, active)
        }
        coVerify(exactly = 0) { repository.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun restoring_preview_retains_camera_fix_and_retake_cancels_without_saving() {
        var active = 0
        var cameras = 0
        var cameraRequest = 0
        var done = 0
        val visible = mutableStateOf(true)
        val repository = mockk<PoleGpsRepository>(relaxed = true)
        val exif = mockk<PhotoGpsExif>(relaxed = true)
        io.mockk.every { exif.read(any()) } returns null
        coEvery { repository.poleReference("WO-1", "P-1") } returns PoleReference("P-1", 1, 10.0, 106.0)
        val clock =
            object : GpsClock() {
                override fun elapsedRealtimeNanos() = 1_000_000_000L
            }
        val fixes = MutableStateFlow(GpsFix(10.5, 106.5, 5.0, Instant.ofEpochSecond(42), 1_000_000_000L))
        val source =
            object : GpsFixSource {
                override fun fixes() =
                    flow {
                        active++
                        try {
                            fixes.collect { emit(it) }
                        } finally {
                            active--
                        }
                    }
            }
        lateinit var vm: PoleGpsMeasureViewModel
        rule.runOnUiThread {
            vm =
                PoleGpsMeasureViewModel(
                    SavedStateHandle(mapOf("workOrderId" to "WO-1", "poleId" to "P-1")),
                    repository, source, exif, mockk<PhotoLocationReader>(relaxed = true), clock,
                )
        }
        val registry =
            object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int,
                    contract: ActivityResultContract<I, O>,
                    input: I,
                    options: ActivityOptionsCompat?,
                ) {
                    when (contract) {
                        is ActivityResultContracts.RequestMultiplePermissions ->
                            dispatchResult(
                                requestCode,
                                mapOf(
                                    Manifest.permission.CAMERA to true,
                                    Manifest.permission.ACCESS_FINE_LOCATION to true,
                                ),
                            )
                        is ActivityResultContracts.TakePicture -> {
                            val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
                            checkNotNull(resolver.openOutputStream(input as Uri)).use(::writeJpeg)
                            cameras++
                            cameraRequest = requestCode
                        }
                    }
                }
            }
        val owner =
            object : ActivityResultRegistryOwner {
                override val activityResultRegistry = registry
            }
        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        val deniedContext =
            object : ContextWrapper(targetContext) {
                override fun checkPermission(
                    permission: String,
                    pid: Int,
                    uid: Int,
                ) = PackageManager.PERMISSION_DENIED
            }
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            CompositionLocalProvider(
                LocalContext provides deniedContext,
                LocalActivityResultRegistryOwner provides owner,
            ) {
                LuxMapTheme {
                    if (visible.value) {
                        PoleGpsMeasureRoute(onBack = {
                            done++
                            visible.value = false
                        }, viewModel = vm)
                    }
                }
            }
        }
        rule.onNodeWithText("Chụp ảnh").performClick()
        rule.runOnIdle {
            assertEquals(1, cameras)
            registry.dispatchResult(cameraRequest, true)
        }
        rule.waitUntil(10_000) { vm.draft.value?.phase == PhotoPhase.REVIEW }
        rule.onNodeWithText("Dùng ảnh này").assertExists()
        rule.runOnIdle {
            fixes.value = GpsFix(11.5, 107.5, 12.0, Instant.ofEpochSecond(43), 1_000_000_000L)
        }
        rule.onNodeWithText("±5.0 m").assertExists()
        rule.onNodeWithText("±12.0 m").assertDoesNotExist()
        restoration.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("±5.0 m").assertExists()
        rule.runOnIdle {
            assertEquals(1, cameras)
            assertEquals(1, active)
        }
        // Restored preview retains the photo; disposal never writes an invented position.
        coVerify(exactly = 0) { repository.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any()) }
        rule.onNodeWithText("Chụp lại").performClick()
        rule.runOnIdle {
            assertEquals(2, cameras)
            registry.dispatchResult(cameraRequest, false)
        }
        rule.runOnIdle {
            assertEquals(1, done)
            assertEquals(0, active)
        }
        coVerify(exactly = 0) { repository.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any()) }
    }

    private fun writeJpeg(output: OutputStream) {
        val bitmap = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888)
        try {
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output))
        } finally {
            bitmap.recycle()
        }
    }

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun newHandle() = SavedStateHandle(mapOf("workOrderId" to "WO-1", "poleId" to "P-1"))

    private fun restore(handle: SavedStateHandle): SavedStateHandle {
        val saved = Bundle()
        for (key in handle.keys()) saved.putSerializable(key, handle.get<java.io.Serializable>(key))
        val parcel = Parcel.obtain()
        try {
            parcel.writeBundle(saved)
            parcel.setDataPosition(0)
            val values = checkNotNull(parcel.readBundle(javaClass.classLoader))
            @Suppress("DEPRECATION")
            return SavedStateHandle(values.keySet().associateWith { values.get(it) })
        } finally {
            parcel.recycle()
        }
    }

    private fun galleryVm(
        handle: SavedStateHandle,
        repository: PoleGpsRepository,
    ) = PoleGpsMeasureViewModel(
        handle,
        repository,
        mockk<GpsFixSource>(relaxed = true),
        mockk<PhotoGpsExif>(relaxed = true),
        ExifPhotoLocationReader(),
        GpsClock(),
    )

    @Test
    fun restored_picker_result_reads_original_exif_then_new_viewmodel_saves_compressed_photo() {
        val image = File.createTempFile("gallery", ".jpg", context.cacheDir)
        image.outputStream().use(::writeJpeg)
        ExifInterface(image).apply {
            setLatLong(10.5, 106.5)
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2020:01:01 03:00:00")
            setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, "+03:00")
            saveAttributes()
        }
        // Enough bytes to exercise the production re-encoder, which strips metadata.
        java.io.RandomAccessFile(image, "rw").use { it.setLength(11L * 1024 * 1024) }
        val repository = mockk<PoleGpsRepository>(relaxed = true)
        coEvery { repository.poleReference("WO-1", "P-1") } returns PoleReference("P-1", 1, 10.0, 106.0)
        val handle = newHandle()
        val vm = mutableStateOf<PoleGpsMeasureViewModel?>(null)
        rule.runOnUiThread { vm.value = galleryVm(handle, repository) }
        var request = 0
        var launches = 0
        val registry =
            object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int,
                    contract: ActivityResultContract<I, O>,
                    input: I,
                    options: ActivityOptionsCompat?,
                ) {
                    when (contract) {
                        is ActivityResultContracts.RequestPermission -> dispatchResult(requestCode, true)
                        is ActivityResultContracts.OpenDocument -> {
                            request = requestCode
                            launches++
                        }
                    }
                }
            }
        val owner =
            object : ActivityResultRegistryOwner {
                override val activityResultRegistry = registry
            }
        val restoration = StateRestorationTester(rule)
        var backs = 0
        restoration.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalActivityResultRegistryOwner provides owner,
                LocalDensity provides Density(density.density, 1.3f),
            ) {
                Box(Modifier.size(320.dp, 568.dp)) {
                    LuxMapTheme { PoleGpsMeasureRoute({ backs++ }, checkNotNull(vm.value)) }
                }
            }
        }
        rule.onNodeWithText("Chọn từ thư viện").performClick()
        restoration.emulateSavedInstanceStateRestore()
        rule.runOnIdle {
            assertEquals(1, launches)
            registry.dispatchResult(request, Uri.fromFile(image))
        }
        rule.waitUntil(15_000) { vm.value?.draft?.value?.phase == PhotoPhase.REVIEW }
        rule.onNodeWithText("Vẫn dùng ảnh này").performClick()
        val output = File(checkNotNull(vm.value?.draft?.value?.path))
        org.junit.Assert.assertNull(ExifPhotoLocationReader().read(output))
        val geometry = kotlinx.coroutines.CompletableDeferred<String?>()
        coEvery { repository.routeGeometry(any()) } coAnswers { geometry.await() }
        rule.runOnIdle { vm.value = galleryVm(restore(handle), repository) }
        restoration.emulateSavedInstanceStateRestore()
        rule.waitUntil(10_000) { vm.value?.galleryFix?.value != null }
        rule.onNodeWithText("GPS trong ảnh").assertExists()
        rule.onNodeWithText("Dùng ảnh này").assertIsNotEnabled()
        rule.runOnIdle { geometry.completeExceptionally(java.io.IOException("temporarily unavailable")) }
        rule.onNodeWithText("Không tải được thông tin cột và tuyến.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Dùng ảnh này").assertIsNotEnabled()
        coEvery { repository.routeGeometry(any()) } returns null
        rule.onNodeWithText("Thử tải lại").performScrollTo().assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals(output.absolutePath, vm.value?.draft?.value?.path) }
        rule.onNodeWithText("Dùng ảnh này").assertIsEnabled()
        rule.onNodeWithText("Vẫn dùng ảnh này").assertDoesNotExist()
        rule.onNodeWithText("Dùng ảnh này").performClick()
        rule.waitUntil(10_000) { backs == 1 }
        coVerify {
            repository.saveCapturedPhoto(
                "WO-1",
                "P-1",
                output.absolutePath,
                10.5,
                106.5,
                null,
                Instant.parse("2020-01-01T00:00:00Z"),
            )
        }
        image.delete()
        output.delete()
    }

    @Test
    fun restored_interrupted_copy_replaces_partial_file_and_offers_reselection_for_stripped_photo() {
        val image = File.createTempFile("stripped", ".jpg", context.cacheDir)
        image.outputStream().use(::writeJpeg)
        val output = File.createTempFile("partial", ".jpg", context.cacheDir).apply { writeText("partial") }
        val state = newHandle()
        val repo = mockk<PoleGpsRepository>(relaxed = true)
        lateinit var vm: PoleGpsMeasureViewModel
        rule.runOnUiThread {
            galleryVm(state, repo).beginGalleryImport(output, Uri.fromFile(image))
            vm = galleryVm(restore(state), repo)
        }
        rule.setContent { LuxMapTheme { PoleGpsMeasureRoute({}, vm) } }
        rule.waitUntil(10_000) { vm.draft.value?.phase == PhotoPhase.REJECTED }
        rule.onNodeWithText("Không dùng được ảnh này").assertExists()
        assertEquals(image.length(), output.length())
        org.junit.Assert.assertNull(vm.galleryFix.value)
        image.delete()
        output.delete()
    }

    @Test
    fun truncated_gallery_upload_is_rejected_when_restoring_a_valid_review() {
        val output = File.createTempFile("truncated", ".jpg", context.cacheDir)
        output.outputStream().use(::writeJpeg)
        ExifInterface(output).apply {
            setLatLong(10.5, 106.5)
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2020:01:01 03:00:00")
            saveAttributes()
        }
        val state = newHandle()
        val repo = mockk<PoleGpsRepository>(relaxed = true)
        coEvery { repo.poleReference(any(), any()) } returns PoleReference("P-1", 1, 10.0, 106.0)
        lateinit var vm: PoleGpsMeasureViewModel
        rule.runOnUiThread {
            galleryVm(state, repo).apply {
                onGalleryPhotoPicked(output) {}
                acceptOldPhoto()
                assertEquals(PhotoPhase.REVIEW, draft.value?.phase)
            }
            output.writeBytes(byteArrayOf())
            vm = galleryVm(restore(state), repo)
            vm.onPermissionGranted()
            vm.confirmGalleryPhoto()
        }
        rule.setContent { LuxMapTheme { PoleGpsMeasureRoute({}, vm) } }
        rule.waitUntil(5_000) { vm.draft.value?.phase == PhotoPhase.REJECTED }
        rule.onNodeWithText("Không dùng được ảnh này").assertExists()
        coVerify(exactly = 0) { repo.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any()) }
        output.delete()
    }

    @Test
    fun invalid_camera_file_cannot_be_confirmed_after_failed_compression() {
        val output = File.createTempFile("invalid", ".jpg", context.cacheDir).apply { writeText("broken") }
        val repo = mockk<PoleGpsRepository>(relaxed = true)
        lateinit var vm: PoleGpsMeasureViewModel
        rule.runOnUiThread {
            vm = galleryVm(newHandle(), repo)
            vm.onCameraPhotoReturned(output, false, prepareForUpload = true)
        }
        rule.setContent { LuxMapTheme { PoleGpsMeasureRoute({}, vm) } }
        rule.waitUntil(10_000) { vm.draft.value?.phase == PhotoPhase.REJECTED }
        rule.onNodeWithText("Không dùng được ảnh này").assertExists()
        rule.runOnIdle { vm.confirmCameraPhoto(output) { error("invalid photo saved") } }
        coVerify(exactly = 0) { repo.saveCapturedPhoto(any(), any(), any(), any(), any(), any(), any()) }
        output.delete()
    }
}
