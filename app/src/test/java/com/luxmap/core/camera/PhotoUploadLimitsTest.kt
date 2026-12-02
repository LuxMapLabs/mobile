package com.luxmap.core.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoUploadLimitsTest {
    @Test
    fun `an ordinary photo is left alone`() {
        assertFalse(photoNeedsShrinking(4000, 3000, 4L * 1024 * 1024))
        assertFalse(photoNeedsShrinking(4624, 3468, 9L * 1024 * 1024))
    }

    @Test
    fun `a photo over the byte or pixel bound is shrunk`() {
        assertTrue(photoNeedsShrinking(4000, 3000, MAX_PHOTO_BYTES + 1))
        assertTrue(photoNeedsShrinking(8160, 6120, 6L * 1024 * 1024))
    }

    @Test
    fun `the shrunk size keeps the aspect ratio and the long side at the target`() {
        assertEquals(4096 to 3072, shrunkSize(8160, 6120))
        assertEquals(3072 to 4096, shrunkSize(6120, 8160))
    }

    @Test
    fun `a photo already within the long side is not scaled`() {
        assertEquals(4000 to 3000, shrunkSize(4000, 3000))
    }

    @Test
    fun `decoding samples as coarsely as possible without going under the target`() {
        assertEquals(1, decodeSampleSize(4000, 3000))
        assertEquals(1, decodeSampleSize(8000, 6000))
        assertEquals(2, decodeSampleSize(8192, 6144))
        assertEquals(4, decodeSampleSize(16384, 12288))
    }

    @Test
    fun `a 50 megapixel photo ends well under the server limit of 40 million pixels`() {
        val (width, height) = shrunkSize(8160, 6120)
        assertTrue(width.toLong() * height < 40_000_000L)
    }
}
