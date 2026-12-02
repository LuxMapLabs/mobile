package com.luxmap.core.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PhotoUploadLimitsDeviceTest {
    private fun writeJpeg(
        width: Int,
        height: Int,
        orientation: Int? = null,
    ): File {
        val file = File.createTempFile("shrink-test", ".jpg")
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(40, 90, 160))
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bitmap.recycle()
        if (orientation != null) {
            ExifInterface(file.absolutePath).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                saveAttributes()
            }
        }
        return file
    }

    private fun sizeOf(file: File): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        return options.outWidth to options.outHeight
    }

    @Test
    fun a_photo_within_the_limits_is_not_touched() =
        runTest {
            val file = writeJpeg(1600, 1200)
            val before = file.readBytes()

            assertTrue(shrinkPhotoForUpload(file))

            assertTrue(before.contentEquals(file.readBytes()))
        }

    @Test
    fun a_photo_with_too_many_pixels_is_scaled_down_to_a_decodable_jpeg() =
        runTest {
            val file = writeJpeg(6000, 4500)

            assertTrue(shrinkPhotoForUpload(file))

            val (width, height) = sizeOf(file)
            assertEquals(4096, maxOf(width, height))
            assertTrue(width.toLong() * height < 24_000_000L)
            assertTrue(file.length() <= MAX_PHOTO_BYTES)
        }

    @Test
    fun a_rotated_photo_keeps_its_upright_orientation_after_shrinking() =
        runTest {
            val file = writeJpeg(6000, 4500, ExifInterface.ORIENTATION_ROTATE_90)

            assertTrue(shrinkPhotoForUpload(file))

            val (width, height) = sizeOf(file)
            assertTrue("expected portrait, got ${width}x$height", height > width)
        }

    @Test
    fun a_file_that_is_not_an_image_is_left_as_it_is() =
        runTest {
            val file = File.createTempFile("shrink-test", ".jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }

            assertEquals(false, shrinkPhotoForUpload(file))

            assertEquals(listOf<Byte>(1, 2, 3), file.readBytes().toList())
        }
}
