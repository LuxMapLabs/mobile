package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.runtime.Composable
import com.luxmap.core.location.LocationFix
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxConfirmDialog

internal data class LocationIssueText(val title: String, val message: String)

internal fun locationIssueText(issue: LocationFix): LocationIssueText =
    when (issue) {
        LocationFix.NoPermission ->
            LocationIssueText(
                title = "Chưa có quyền vị trí",
                message = "Cho phép LuxMap dùng vị trí chính xác rồi thử lại.",
            )
        LocationFix.LocationOff ->
            LocationIssueText(
                title = "Định vị đang tắt",
                message = "Bật định vị trên máy rồi thử lại.",
            )
        LocationFix.NoSignal, is LocationFix.Found ->
            LocationIssueText(
                title = "Chưa bắt được GPS",
                message = "Ra chỗ thoáng, tránh mái che rồi thử lại. Máy có thể cần nửa phút để bắt sóng.",
            )
    }

@Composable
internal fun LocatingNotice() {
    LuxBanner(message = "Đang tìm GPS… Đứng yên ở chỗ thoáng.", tone = LuxBannerTone.INFO)
}

@Composable
internal fun LocationIssueDialog(
    issue: LocationFix,
    discardLabel: String,
    onRetry: () -> Unit,
    onDiscard: () -> Unit,
) {
    val text = locationIssueText(issue)
    LuxConfirmDialog(
        title = text.title,
        message = text.message,
        confirmLabel = "Thử lại",
        onConfirm = onRetry,
        onDismiss = onDiscard,
        dismissLabel = discardLabel,
    )
}
