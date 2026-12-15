package com.luxmap.feature.home.ui.schedule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luxmap.core.common.communeLabel
import com.luxmap.core.theme.BadgeColors
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.SyncStatus
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.theme.icon
import com.luxmap.core.theme.label
import com.luxmap.core.theme.workOrderStatusFromWire
import com.luxmap.core.theme.workOrderTaskKindFromWire
import com.luxmap.core.ui.components.LuxPreviews
import com.luxmap.core.ui.components.StatusBadge
import com.luxmap.feature.workorder.data.CompletionSyncState
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

fun scheduleDateMark(
    entry: ScheduleEntry,
    zone: ZoneId = ZoneId.systemDefault(),
): String? {
    val item = entry.item
    if (entry.isOpen) return parseDate(item.dueDate)?.let { "Hạn ${shortDayMonth(it)}" } ?: "Chưa có hạn"
    val (label, stamp) =
        when (item.woStatus) {
            "done" -> "Nộp" to item.completedAt
            "verified" -> "Nghiệm thu" to item.closedAt
            "cancelled" -> "Hủy" to item.closedAt
            else -> return null
        }
    return parseInstantDay(stamp, zone)?.let { "$label ${shortDayMonth(it)}" }
}

fun scheduleMetaLine(item: ScheduleItem): String =
    if (item.faultCount > 0) "${item.workOrderId} · ${item.faultCount} sự cố" else item.workOrderId

private val SYNC_STATUS =
    mapOf(
        CompletionSyncState.PENDING to SyncStatus.QUEUED_ONLINE,
        CompletionSyncState.FAILED to SyncStatus.FAILED,
        CompletionSyncState.CONFLICT to SyncStatus.CONFLICT,
    )

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleOrderCard(
    entry: ScheduleEntry,
    syncState: CompletionSyncState?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = entry.item
    val status = workOrderStatusFromWire(item.woStatus)
    val overdueColors = BadgeColors(MaterialTheme.colorScheme.errorContainer, LuxTheme.colors.dueOverdue)
    val accent = if (entry.isPastSchedule) LuxTheme.colors.dueOverdue else status.badgeColors().text
    Surface(
        onClick = onClick,
        modifier =
            modifier.fillMaxWidth().semantics {
                onClick(label = "Mở lệnh ${item.workOrderId}") {
                    onClick()
                    true
                }
            },
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Box(modifier = Modifier.width(3.dp).fillMaxHeight().background(accent))
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = Spacing.md, vertical = Spacing.sm + Spacing.xxs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = workOrderTaskKindFromWire(item.taskKind).label(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    scheduleDateMark(entry)?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(start = Spacing.sm),
                        )
                    }
                }
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Place,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = communeLabel(item.communeId, item.communeName),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = Spacing.xs),
                    )
                }
                Text(
                    text = scheduleMetaLine(item),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                FlowRow(
                    modifier = Modifier.padding(top = Spacing.xxs),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    StatusBadge(text = status.label(), colors = status.badgeColors(), icon = status.icon())
                    if (entry.isPastSchedule) {
                        StatusBadge(text = "Quá lịch", colors = overdueColors, icon = Icons.Rounded.EventBusy)
                    }
                    syncState?.let { SyncBadge(it) }
                }
            }
        }
    }
}

@Composable
private fun SyncBadge(state: CompletionSyncState) {
    val status = SYNC_STATUS.getValue(state)
    val text = if (state == CompletionSyncState.PENDING) "Đã nộp, chờ đồng bộ" else status.label()
    StatusBadge(text = text, colors = status.badgeColors(), icon = status.icon())
}

private fun parseDate(value: String?): LocalDate? =
    try {
        value?.let(LocalDate::parse)
    } catch (e: DateTimeException) {
        null
    }

private fun parseInstantDay(
    value: String?,
    zone: ZoneId,
): LocalDate? =
    try {
        value?.let { Instant.parse(it).atZone(zone).toLocalDate() }
    } catch (e: DateTimeException) {
        null
    }

@LuxPreviews
@Composable
private fun ScheduleOrderCardPreview() {
    val late =
        ScheduleItem(
            workOrderId = "WO-0090",
            title = "Kiểm tra 4 cột thôn Đông báo mờ",
            taskKind = "inspection",
            woStatus = "assigned",
            communeId = "COM-001",
            communeName = "Xã Tân Lập",
            scheduledDate = "2026-12-14",
            dueDate = "2026-12-16",
            faultCount = 4,
        )
    val done =
        late.copy(
            workOrderId = "WO-0089",
            title = "Sửa mạch nhánh 2 tủ T-01",
            taskKind = "repair",
            woStatus = "done",
            completedAt = "2026-12-14T09:00:00Z",
        )
    LuxMapTheme {
        Column(modifier = Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            ScheduleOrderCard(
                entry = ScheduleEntry(late, LocalDate.of(2026, 12, 14), isOpen = true, isPastSchedule = true),
                syncState = null,
                onClick = {},
            )
            ScheduleOrderCard(
                entry = ScheduleEntry(done, LocalDate.of(2026, 12, 14), isOpen = false, isPastSchedule = false),
                syncState = CompletionSyncState.PENDING,
                onClick = {},
            )
        }
    }
}
