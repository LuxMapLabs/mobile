package com.luxmap.feature.map.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.luxmap.core.common.openInMaps
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.WorkOrderStatus
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.theme.label
import com.luxmap.core.ui.components.LuxActionPair
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxSecondaryButton
import com.luxmap.core.ui.components.PrimaryButton
import com.luxmap.core.ui.components.StatusBadge
import com.luxmap.core.ui.icons.LuxIcons
import com.luxmap.feature.map.data.PoleMarker
import java.util.Locale

// Xem nhanh khi chạm marker (F12) — chỉ hiển thị field cần cho quyết định "có đáng ghé qua
// không". Panel chi tiết đầy đủ (lịch sử luminance/runtime, ảnh khảo sát) là FM-27, mở qua
// onOpenDetail.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PoleQuickViewBottomSheet(
    pole: PoleMarker,
    onDismiss: () -> Unit,
    onOpenDetail: () -> Unit,
    onNavigate: (() -> Unit)? = null,
    isProposedGps: Boolean = false,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = CornerSize(0), bottomEnd = CornerSize(0)),
        containerColor = LuxTheme.colors.cardContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.lg)
                    .padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            QuickViewHeader(title = pole.displayCode, onClose = onDismiss)
            if (isProposedGps) {
                StatusBadge(
                    text = "GPS đề xuất — chưa duyệt",
                    colors = WorkOrderStatus.IN_PROGRESS.badgeColors(),
                    icon = LuxIcons.LocateFixed,
                )
                LuxBanner(
                    title = "Tọa độ chưa duyệt",
                    message =
                        "Vị trí được hiển thị theo dữ liệu GPS mới đo, " +
                            "đang chờ Quản lý duyệt vào GIS chính thức.",
                    tone = LuxBannerTone.WARNING,
                )
            } else {
                StatusBadge(
                    text = pole.lampState.label(),
                    colors = pole.lampState.badgeColors(),
                    icon = LuxIcons.Lightbulb,
                )
            }
            Column {
                if (isProposedGps) {
                    QuickViewFactRow(
                        label = "Tọa độ GPS đề xuất",
                        value = "%.6f, %.6f".format(Locale.ROOT, pole.lat, pole.lng),
                    )
                }
                QuickViewFactRow(
                    label = "Nguồn điện",
                    value =
                        when (pole.powerSource) {
                            "solar" -> "Năng lượng mặt trời"
                            "grid" -> "Lưới điện"
                            else -> "Chưa xác định"
                        },
                )
            }
            if (pole.nearSensitivePoi) {
                LuxBanner(
                    message = "Gần khu vực nhạy cảm (trường học/chợ/cầu/ngã ba)",
                    tone = LuxBannerTone.WARNING,
                )
            }
            LuxActionPair(
                secondary = { actionModifier ->
                    LuxSecondaryButton(
                        text = "Đường đi",
                        onClick = onNavigate ?: { openInMaps(context, pole.lat, pole.lng) },
                        leadingIcon = LuxIcons.Navigation,
                        modifier = actionModifier,
                    )
                },
                primary = { actionModifier ->
                    PrimaryButton(text = "Chi tiết", onClick = onOpenDetail, modifier = actionModifier)
                },
            )
        }
    }
}
