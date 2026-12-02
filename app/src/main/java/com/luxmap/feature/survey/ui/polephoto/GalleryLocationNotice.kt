package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.runtime.Composable
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone

@Composable
internal fun GalleryLocationNotice(mediaLabel: String) {
    LuxBanner(
        message =
            "Không đọc được vị trí chụp của $mediaLabel này. Vị trí lưu sẽ là vị trí hiện tại của bạn, " +
                "không phải nơi chụp. Chỉ dùng nếu bạn đang đứng đúng cột.",
        tone = LuxBannerTone.WARNING,
    )
}
