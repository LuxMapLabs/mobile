package com.luxmap.core.camera

import android.graphics.Bitmap
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class MediaOriginDeviceTest {
    private fun jpeg(configure: (ExifInterface) -> Unit): File {
        val file = File.createTempFile("origin-test", ".jpg")
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bitmap.recycle()
        ExifInterface(file.absolutePath).apply {
            configure(this)
            saveAttributes()
        }
        return file
    }

    @Test
    fun a_photo_with_gps_and_time_reports_both() {
        val file =
            jpeg {
                it.setLatLong(10.97, 106.49)
                it.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:11:30 21:05:00")
            }

        val origin = readPhotoOrigin(file)

        assertEquals(10.97, origin.lat!!, 0.0001)
        assertEquals(106.49, origin.lng!!, 0.0001)
        assertNotNull(origin.capturedAt)
    }

    @Test
    fun a_photo_without_metadata_reports_nothing() {
        val origin = readPhotoOrigin(jpeg {})

        assertFalse(origin.hasLocation)
        assertNull(origin.capturedAt)
    }

    @Test
    fun a_file_that_is_not_an_image_reports_nothing() {
        val file = File.createTempFile("origin-test", ".jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        assertEquals(MediaOrigin(null, null, null), readPhotoOrigin(file))
        assertEquals(MediaOrigin(null, null, null), readVideoOrigin(file))
    }
}
