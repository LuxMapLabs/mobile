package com.luxmap.feature.home.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.label
import com.luxmap.core.theme.workOrderTaskKindFromWire
import com.luxmap.core.ui.components.LuxFilterChip
import com.luxmap.core.ui.components.LuxPreviews
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

data class ScheduleDayInfo(val count: Int, val hasOverdue: Boolean)

fun Schedule.dayInfo(
    day: LocalDate,
    kind: String? = null,
) = ScheduleDayInfo(count = countOn(day, kind), hasOverdue = hasOverdueOn(day, kind))

fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

private val FILTER_ORDER = listOf("repair", "inspection", "survey", "pole_gps_update", "maintenance")

fun scheduleFilterKinds(kinds: Set<String>): List<String> = FILTER_ORDER.filter { it in kinds }

fun weekTitle(
    monday: LocalDate,
    today: LocalDate,
) = if (mondayOf(today) == monday) "Tuần này" else "Tuần làm việc"

fun weekRange(monday: LocalDate): String {
    val sunday = monday.plusDays(6)
    val start = if (monday.year == sunday.year) shortDayMonth(monday) else fullDate(monday)
    return "$start – ${fullDate(sunday)}"
}

fun shortDayMonth(day: LocalDate) = "%02d/%02d".format(day.dayOfMonth, day.monthValue)

fun fullDate(day: LocalDate) = "${shortDayMonth(day)}/${day.year}"

private const val WEEKS_EACH_SIDE = 104
private const val PAGE_COUNT = WEEKS_EACH_SIDE * 2 + 1

private val WEEKDAY_SHORT =
    mapOf(
        DayOfWeek.MONDAY to "T2",
        DayOfWeek.TUESDAY to "T3",
        DayOfWeek.WEDNESDAY to "T4",
        DayOfWeek.THURSDAY to "T5",
        DayOfWeek.FRIDAY to "T6",
        DayOfWeek.SATURDAY to "T7",
        DayOfWeek.SUNDAY to "CN",
    )

val WEEKDAY_FULL =
    mapOf(
        DayOfWeek.MONDAY to "Thứ Hai",
        DayOfWeek.TUESDAY to "Thứ Ba",
        DayOfWeek.WEDNESDAY to "Thứ Tư",
        DayOfWeek.THURSDAY to "Thứ Năm",
        DayOfWeek.FRIDAY to "Thứ Sáu",
        DayOfWeek.SATURDAY to "Thứ Bảy",
        DayOfWeek.SUNDAY to "Chủ nhật",
    )

@Composable
fun ScheduleCalendar(
    selected: LocalDate,
    today: LocalDate,
    kinds: List<String>,
    filter: String?,
    dayInfo: (LocalDate) -> ScheduleDayInfo,
    onSelect: (LocalDate) -> Unit,
    onFilterChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val anchor = remember { mondayOf(today) }
    val weekOf = { page: Int -> anchor.plusWeeks((page - WEEKS_EACH_SIDE).toLong()) }
    val pageOf = { date: LocalDate ->
        (WEEKS_EACH_SIDE + ChronoUnit.WEEKS.between(anchor, mondayOf(date)).toInt()).coerceIn(0, PAGE_COUNT - 1)
    }
    val pagerState = rememberPagerState(initialPage = pageOf(selected)) { PAGE_COUNT }
    val scope = rememberCoroutineScope()
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentToday by rememberUpdatedState(today)

    LaunchedEffect(selected) {
        val target = pageOf(selected)
        if (pagerState.currentPage != target) pagerState.animateScrollToPage(target)
    }
    LaunchedEffect(pagerState, anchor) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val week = weekOf(page)
            if (mondayOf(currentSelected) != week) {
                currentOnSelect(if (mondayOf(currentToday) == week) currentToday else week)
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        if (kinds.isNotEmpty()) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = Spacing.md),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                LuxFilterChip(
                    label = "Tất cả",
                    selected = filter == null,
                    onClick = { onFilterChange(null) },
                    branded = true,
                )
                for (kind in kinds) {
                    LuxFilterChip(
                        label = workOrderTaskKindFromWire(kind).label(),
                        selected = filter == kind,
                        onClick = { onFilterChange(kind) },
                        branded = true,
                    )
                }
            }
        }
        val shownWeek = weekOf(pagerState.currentPage)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) } },
                enabled = pagerState.currentPage > 0,
            ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Tuần trước")
            }
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = weekTitle(shownWeek, today),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
                Text(
                    text = weekRange(shownWeek),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
            IconButton(
                onClick = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) } },
                enabled = pagerState.currentPage < PAGE_COUNT - 1,
            ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Tuần sau")
            }
        }
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { page ->
            val monday = weekOf(page)
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.xs)) {
                for (offset in 0L..6L) {
                    val day = monday.plusDays(offset)
                    DayCell(
                        day = day,
                        info = dayInfo(day),
                        isSelected = day == selected,
                        isToday = day == today,
                        onClick = { onSelect(day) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun DayCell(
    day: LocalDate,
    info: ScheduleDayInfo,
    isSelected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description =
        buildString {
            append("${WEEKDAY_FULL.getValue(day.dayOfWeek)}, ${fullDate(day)}")
            if (isToday) append(", hôm nay")
            append(if (info.count > 0) ", ${info.count} lệnh" else ", không có lệnh")
            if (info.hasOverdue) append(", có lệnh quá lịch")
        }
    val circle =
        when {
            isSelected -> Modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
            isToday -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
            else -> Modifier
        }
    Column(
        modifier =
            modifier
                .heightIn(min = 64.dp)
                .clip(RoundedCornerShape(8.dp))
                .selectable(selected = isSelected, role = Role.Tab, onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = description }
                .padding(vertical = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            text = WEEKDAY_SHORT.getValue(day.dayOfWeek),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Box(
            modifier = Modifier.sizeIn(minWidth = 38.dp, minHeight = 38.dp).clip(CircleShape).then(circle),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "${day.dayOfMonth}",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
        DayMarker(info)
    }
}

@Composable
private fun DayMarker(info: ScheduleDayInfo) {
    when {
        info.hasOverdue ->
            Box(
                modifier =
                    Modifier
                        .size(6.dp)
                        .rotate(45f)
                        .background(LuxTheme.colors.dueOverdue),
            )
        info.count > 0 -> Box(modifier = Modifier.size(6.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
        else -> Box(modifier = Modifier.size(6.dp))
    }
}

@LuxPreviews
@Composable
private fun ScheduleCalendarPreview() {
    val today = LocalDate.of(2026, 12, 15)
    val counts = mapOf(14 to 2, 15 to 2, 16 to 1, 18 to 1, 20 to 1)
    var selected by remember { mutableStateOf(today) }
    var filter by remember { mutableStateOf<String?>(null) }
    LuxMapTheme {
        ScheduleCalendar(
            selected = selected,
            today = today,
            kinds = listOf("repair", "inspection", "survey"),
            filter = filter,
            dayInfo = { ScheduleDayInfo(count = counts[it.dayOfMonth] ?: 0, hasOverdue = it.dayOfMonth == 14) },
            onSelect = { selected = it },
            onFilterChange = { filter = it },
        )
    }
}
