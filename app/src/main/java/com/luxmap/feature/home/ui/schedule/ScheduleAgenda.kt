package com.luxmap.feature.home.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.luxmap.core.common.DateFormatUtils
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxPreviews
import com.luxmap.core.ui.icons.LuxIcons
import com.luxmap.feature.workorder.data.CompletionSyncState
import java.time.Instant
import java.time.LocalDate

private val DATE_COLUMN_WIDTH = 76.dp

fun olderOverdue(
    schedule: Schedule,
    weekStart: LocalDate,
    today: LocalDate,
    kind: String?,
): List<ScheduleEntry> =
    if (mondayOf(today) != weekStart) emptyList() else schedule.overdue(kind).filter { it.day.isBefore(weekStart) }

@Composable
fun ScheduleAgenda(
    schedule: Schedule,
    weekStart: LocalDate,
    today: LocalDate,
    filter: String?,
    selected: LocalDate,
    scrollRequest: Int,
    syncStates: Map<String, CompletionSyncState>,
    savedAt: Instant?,
    onOpenOrder: (workOrderId: String, taskKind: String) -> Unit,
    onJumpTo: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    val days = (0L..6L).map { weekStart.plusDays(it) }
    val late = olderOverdue(schedule, weekStart, today, filter)
    val bannerCount = (if (savedAt != null) 1 else 0) + (if (late.isNotEmpty()) 1 else 0)

    var handledRequest by remember { mutableIntStateOf(scrollRequest) }
    var shownWeek by remember { mutableStateOf(weekStart) }
    var didInitialScroll by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(weekStart, scrollRequest) {
        val dayIndex = days.indexOf(selected)
        when {
            scrollRequest != handledRequest && dayIndex >= 0 ->
                listState.animateScrollToItem(bannerCount + dayIndex)
            !didInitialScroll && bannerCount == 0 && dayIndex > 0 ->
                listState.scrollToItem(dayIndex)
            shownWeek != weekStart -> listState.scrollToItem(0)
        }
        didInitialScroll = true
        handledRequest = scrollRequest
        shownWeek = weekStart
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(start = Spacing.md, end = Spacing.md, top = Spacing.md, bottom = Spacing.xl),
    ) {
        if (savedAt != null) {
            item(key = "saved") {
                LuxBanner(
                    message = "Đang xem dữ liệu đã lưu, cập nhật lúc ${DateFormatUtils.formatInstant(savedAt)}",
                    tone = LuxBannerTone.INFO,
                    modifier = Modifier.padding(bottom = Spacing.sm),
                )
            }
        }
        if (late.isNotEmpty()) {
            item(key = "late") {
                val first = late.first().day
                LuxBanner(
                    title = "${late.size} lệnh quá lịch từ các tuần trước",
                    message = "Sớm nhất ${WEEKDAY_FULL.getValue(first.dayOfWeek)} ${shortDayMonth(first)}",
                    tone = LuxBannerTone.WARNING,
                    actionLabel = "Xem ngày ${shortDayMonth(first)}",
                    actionTrailingIcon = LuxIcons.ArrowRight,
                    onAction = { onJumpTo(first) },
                    modifier = Modifier.padding(bottom = Spacing.sm),
                )
            }
        }
        days.forEachIndexed { index, day ->
            item(key = day.toString()) {
                DayRow(
                    day = day,
                    isToday = day == today,
                    entries = schedule.entriesOn(day, filter),
                    syncStates = syncStates,
                    showDivider = index > 0,
                    onOpenOrder = onOpenOrder,
                )
            }
        }
    }
}

@Composable
private fun DayRow(
    day: LocalDate,
    isToday: Boolean,
    entries: List<ScheduleEntry>,
    syncStates: Map<String, CompletionSyncState>,
    showDivider: Boolean,
    onOpenOrder: (workOrderId: String, taskKind: String) -> Unit,
) {
    Column {
        if (showDivider) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Column(
                modifier =
                    Modifier
                        .width(DATE_COLUMN_WIDTH)
                        .padding(top = Spacing.xs)
                        .semantics(mergeDescendants = true) { heading() },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = shortDayMonth(day),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = WEEKDAY_FULL.getValue(day.dayOfWeek),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                if (isToday) {
                    Text(
                        text = "Hôm nay",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        softWrap = false,
                        modifier =
                            Modifier
                                .padding(top = Spacing.xs)
                                .background(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.shapes.extraSmall,
                                )
                                .padding(horizontal = Spacing.xs),
                    )
                }
            }
            if (entries.isEmpty()) {
                Box(
                    modifier =
                        Modifier.weight(
                            1f,
                        ).heightIn(min = 48.dp).semantics { contentDescription = "Không có lệnh" },
                )
            } else {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    for (entry in entries) {
                        ScheduleOrderCard(
                            entry = entry,
                            syncState = syncStates[entry.item.workOrderId],
                            onClick = { onOpenOrder(entry.item.workOrderId, entry.item.taskKind) },
                        )
                    }
                }
            }
        }
    }
}

@LuxPreviews
@Composable
private fun ScheduleAgendaPreview() {
    val today = LocalDate.of(2026, 12, 15)
    val schedule =
        buildSchedule(
            open =
                listOf(
                    ScheduleItem(
                        "WO-0079",
                        "Sửa đèn chập chờn xóm Chùa",
                        "repair",
                        "assigned",
                        "COM-1",
                        "Xã Tân Lập",
                        "2026-12-11",
                    ),
                    ScheduleItem(
                        "WO-0092",
                        "Sửa mạch tủ điện T-03",
                        "repair",
                        "in_progress",
                        "COM-1",
                        "Xã Tân Lập",
                        "2026-12-15",
                    ),
                    ScheduleItem(
                        "WO-0095",
                        "Khảo sát tuyến ĐT-742",
                        "survey",
                        "assigned",
                        "COM-2",
                        "Xã Phú Mỹ",
                        "2026-12-16",
                    ),
                ),
            closed = emptyList(),
            today = today,
        )
    LuxMapTheme {
        ScheduleAgenda(
            schedule = schedule,
            weekStart = mondayOf(today),
            today = today,
            filter = null,
            selected = today,
            scrollRequest = 0,
            syncStates = emptyMap(),
            savedAt = null,
            onOpenOrder = { _, _ -> },
            onJumpTo = {},
        )
    }
}
