package com.luxmap.feature.survey.ui.polephoto

import android.Manifest
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone

@Composable
internal fun GalleryOriginNotices(
    mediaLabel: String,
    locationMissing: Boolean,
    timeNotice: GalleryTimeNotice?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        if (locationMissing && timeNotice == GalleryTimeNotice.Missing) {
            LuxBanner(
                message =
                    "Không đọc được vị trí & thời điểm chụp của $mediaLabel này. " +
                        "Chỉ dùng nếu bạn đang đứng đúng cột trong đợt khảo sát.",
                tone = LuxBannerTone.WARNING,
            )
        } else {
            if (locationMissing) GalleryLocationNotice(mediaLabel)
            if (timeNotice != null) {
                LuxBanner(message = galleryTimeNoticeMessage(timeNotice, mediaLabel), tone = LuxBannerTone.WARNING)
            }
        }
    }
}

@Composable
private fun GalleryLocationNotice(mediaLabel: String) {
    LuxBanner(
        message =
            "Không đọc được vị trí chụp của $mediaLabel này. Vị trí lưu sẽ là vị trí hiện tại của bạn, " +
                "không phải nơi chụp. Chỉ dùng nếu bạn đang đứng đúng cột.",
        tone = LuxBannerTone.WARNING,
    )
}

// Reading where a gallery photo or clip was taken needs ACCESS_MEDIA_LOCATION on Android 10+,
// otherwise the system hands the file over with its location removed.
internal fun galleryPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_MEDIA_LOCATION)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
