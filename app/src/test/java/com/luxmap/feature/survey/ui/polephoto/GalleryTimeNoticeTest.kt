package com.luxmap.feature.survey.ui.polephoto

import com.luxmap.core.camera.MediaOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class GalleryTimeNoticeTest {
    private val now = Instant.parse("2026-12-02T12:00:00Z")

    private fun origin(takenAt: Instant?) = MediaOrigin(10.97, 106.49, takenAt)

    @Test
    fun `a file without a capture time is flagged as missing`() {
        assertEquals(GalleryTimeNotice.Missing, galleryTimeNotice(origin(null), now))
    }

    @Test
    fun `a file taken more than a day ago is flagged as old`() {
        val takenAt = now.minusSeconds(24 * 3600 + 1)

        assertEquals(GalleryTimeNotice.Old(takenAt), galleryTimeNotice(origin(takenAt), now))
    }

    @Test
    fun `a file taken exactly a day ago is not flagged`() {
        assertNull(galleryTimeNotice(origin(now.minusSeconds(24 * 3600)), now))
    }

    @Test
    fun `a file taken a few hours ago is not flagged`() {
        assertNull(galleryTimeNotice(origin(now.minusSeconds(3 * 3600)), now))
    }

    @Test
    fun `the old notice names when the file was taken`() {
        val message =
            galleryTimeNoticeMessage(
                GalleryTimeNotice.Old(Instant.parse("2026-11-28T13:15:00Z")),
                "ảnh",
                ZoneOffset.UTC,
            )

        assertEquals(
            "Ảnh này chụp lúc 28/11/2026 13:15, đã hơn 24 giờ. Chỉ dùng nếu đèn vẫn đang như lúc đó.",
            message,
        )
    }

    @Test
    fun `the missing notice names the media kind`() {
        assertEquals(
            "Không đọc được thời điểm chụp của video này. Chỉ dùng nếu video được chụp tại cột trong đợt khảo sát.",
            galleryTimeNoticeMessage(GalleryTimeNotice.Missing, "video"),
        )
    }
}
