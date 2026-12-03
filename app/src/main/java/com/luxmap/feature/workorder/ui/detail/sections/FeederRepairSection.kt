package com.luxmap.feature.workorder.ui.detail.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ElectricalServices
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.luxmap.core.common.DateFormatUtils
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.WorkOrderStatus
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxBottomSheet
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.core.ui.components.LuxConfirmDialog
import com.luxmap.core.ui.components.LuxListItem
import com.luxmap.core.ui.components.LuxSecondaryButton
import com.luxmap.core.ui.components.LuxSectionHeader
import com.luxmap.core.ui.components.StatusBadge
import com.luxmap.feature.workorder.data.FeederRepair
import com.luxmap.feature.workorder.ui.detail.FeederRepairAction
import com.luxmap.feature.workorder.ui.detail.FeederRepairAvailability
import com.luxmap.feature.workorder.ui.detail.FeederRepairUiState
import com.luxmap.feature.workorder.ui.detail.message

@Composable
internal fun FeederRepairSection(
    state: FeederRepairUiState,
    availability: FeederRepairAvailability,
    onStart: (String?) -> Unit,
    onFinish: (String) -> Unit,
    onStartAnother: () -> Unit,
    onFeederChosen: (String) -> Unit,
    onDismissChoice: () -> Unit,
) {
    if (availability == FeederRepairAvailability.HIDDEN) return
    var finishing by rememberSaveable { mutableStateOf<String?>(null) }
    val enabled = availability == FeederRepairAvailability.AVAILABLE && !state.isSending
    val repairs = state.repairs.sortedByDescending { it.isRepairing }

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        LuxSectionHeader(title = "Thông báo sửa chữa")
        LuxCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Text(
                    text = "Hệ thống ghi nhận thời gian sửa chữa và tạm ngưng chẩn đoán mạch liên quan.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                repairs.forEach { repair ->
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    FeederRepairRow(
                        repair = repair,
                        enabled = enabled,
                        onFinish = { finishing = repair.feederId },
                        onRestart = { onStart(repair.feederId) },
                    )
                }
                if (repairs.isEmpty()) {
                    LuxSecondaryButton(
                        text = if (state.isSending) "Đang gửi…" else "Báo bắt đầu sửa chữa",
                        onClick = { onStart(null) },
                        enabled = enabled,
                        leadingIcon = Icons.Rounded.ElectricalServices,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (state.otherFeeders.isNotEmpty()) {
                    LuxSecondaryButton(
                        text = "Báo sửa chữa mạch khác",
                        onClick = onStartAnother,
                        enabled = enabled,
                        leadingIcon = Icons.Rounded.ElectricalServices,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                availability.message()?.let { LuxBanner(message = it, tone = LuxBannerTone.INFO) }
                state.error?.let { LuxBanner(message = it, tone = LuxBannerTone.ERROR) }
            }
        }
    }

    finishing?.let { feederId ->
        LuxConfirmDialog(
            title = "Báo sửa xong?",
            message = "Hệ thống sẽ ghi nhận kết thúc sửa chữa mạch $feederId và tiếp tục chẩn đoán mạch.",
            confirmLabel = "Báo sửa xong",
            dismissLabel = "Chưa xong",
            onConfirm = {
                finishing = null
                onFinish(feederId)
            },
            onDismiss = { finishing = null },
        )
    }

    state.choice?.let { choice ->
        LuxBottomSheet(
            title =
                when (choice.action) {
                    FeederRepairAction.START -> "Chọn mạch để báo sửa chữa"
                    FeederRepairAction.FINISH -> "Chọn mạch để báo sửa xong"
                },
            onDismiss = onDismissChoice,
        ) {
            choice.feederIds.forEach { feederId ->
                LuxListItem(
                    headline = "Mạch $feederId",
                    leadingIcon = Icons.Rounded.ElectricalServices,
                    onClick = { onFeederChosen(feederId) },
                )
            }
        }
    }
}

@Composable
private fun FeederRepairRow(
    repair: FeederRepair,
    enabled: Boolean,
    onFinish: () -> Unit,
    onRestart: () -> Unit,
) {
    val status = if (repair.isRepairing) WorkOrderStatus.IN_PROGRESS else WorkOrderStatus.VERIFIED
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Mạch ${repair.feederId}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            StatusBadge(
                text = if (repair.isRepairing) "Đang sửa chữa" else "Đã sửa xong",
                colors = status.badgeColors(),
                icon = if (repair.isRepairing) Icons.Rounded.Engineering else Icons.Rounded.CheckCircle,
            )
        }
        Text(
            text =
                buildString {
                    append("Từ ").append(DateFormatUtils.formatIsoInstant(repair.startedAt))
                    repair.endedAt?.let { append("\nĐến ").append(DateFormatUtils.formatIsoInstant(it)) }
                },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (repair.isRepairing) {
            LuxSecondaryButton(
                text = "Báo sửa xong",
                onClick = onFinish,
                enabled = enabled,
                leadingIcon = Icons.Rounded.Check,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            LuxSecondaryButton(
                text = "Báo sửa lại",
                onClick = onRestart,
                enabled = enabled,
                leadingIcon = Icons.Rounded.Replay,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
