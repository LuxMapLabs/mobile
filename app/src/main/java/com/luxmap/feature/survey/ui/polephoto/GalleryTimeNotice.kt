package com.luxmap.feature.survey.ui.polephoto

import com.luxmap.core.camera.MediaOrigin
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val STALE_AFTER: Duration = Duration.ofHours(24)
private val NOTICE_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm, dd/MM/yyyy")

sealed interface GalleryTimeNotice {
    data object Missing : GalleryTimeNotice

    data class Old(val takenAt: Instant) : GalleryTimeNotice
}

internal fun galleryTimeNotice(
    origin: MediaOrigin,
    now: Instant,
): GalleryTimeNotice? {
    val takenAt = origin.capturedAt ?: return GalleryTimeNotice.Missing
    return if (takenAt.isBefore(now.minus(STALE_AFTER))) GalleryTimeNotice.Old(takenAt) else null
}

internal fun galleryTimeNoticeMessage(
    notice: GalleryTimeNotice,
    mediaLabel: String,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val subject = mediaLabel.replaceFirstChar { it.uppercase() }
    return when (notice) {
        GalleryTimeNotice.Missing ->
            "Không đọc được thời điểm chụp của $mediaLabel này. Chỉ dùng nếu $mediaLabel được chụp tại cột " +
                "trong đợt khảo sát."
        is GalleryTimeNotice.Old ->
            "$subject chụp lúc ${NOTICE_TIME_FORMAT.format(notice.takenAt.atZone(zone))}. " +
                "Chỉ dùng nếu trạng thái đèn vẫn như lúc chụp."
    }
}
