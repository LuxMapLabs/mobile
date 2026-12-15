package com.luxmap.feature.home.ui.schedule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LuxPreviews
import com.luxmap.core.ui.components.LuxTextButton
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

fun shortDayMonth(day: LocalDate) = "%02d/%02d".format(day.dayOfMonth, day.monthValue)

@Composable
fun WeekStrip(
    selected: LocalDate,
    today: LocalDate,
    dayInfo: (LocalDate) -> ScheduleDayInfo,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val anchor = remember(today) { mondayOf(today) }
    val weekOf = { page: Int -> anchor.plusWeeks((page - WEEKS_EACH_SIDE).toLong()) }
    val pageOf = { date: LocalDate ->
        (WEEKS_EACH_SIDE + ChronoUnit.WEEKS.between(anchor, mondayOf(date)).toInt()).coerceIn(0, PAGE_COUNT - 1)
    }
    val pagerState = rememberPagerState(initialPage = pageOf(selected)) { PAGE_COUNT }
    val scope = rememberCoroutineScope()
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)

    LaunchedEffect(selected) {
        val target = pageOf(selected)
        if (pagerState.currentPage != target) pagerState.animateScrollToPage(target)
    }
    LaunchedEffect(pagerState, anchor) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val week = weekOf(page)
            if (mondayOf(currentSelected) != week) currentOnSelect(if (mondayOf(today) == week) today else week)
        }
    }

    val night = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = if (night) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface,
        border = if (night) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        shadowElevation = if (night) 0.dp else 4.dp,
    ) {
        Column(modifier = Modifier.padding(vertical = Spacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val shownWeek = weekOf(pagerState.currentPage).plusDays(3)
                Text(
                    text = "Tháng ${shownWeek.monthValue}, ${shownWeek.year}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (selected != today) LuxTextButton(text = "Hôm nay", onClick = { onSelect(today) })
                IconButton(
                    onClick = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) } },
                    enabled = pagerState.currentPage > 0,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Tuần trước")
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
                Row(modifier = Modifier.fillMaxWidth()) {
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
        }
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
            append("${WEEKDAY_FULL.getValue(day.dayOfWeek)} ${shortDayMonth(day)}")
            if (isToday) append(", hôm nay")
            append(if (info.count > 0) ", ${info.count} lệnh" else ", không có lệnh")
            if (info.hasOverdue) append(", có lệnh quá lịch")
        }
    val numberColor =
        when {
            isSelected -> LuxTheme.brand.onLumen
            else -> MaterialTheme.colorScheme.onSurface
        }
    val circle =
        when {
            isSelected -> Modifier.background(LuxTheme.brand.lumen, CircleShape)
            isToday -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
            else -> Modifier
        }
    Column(
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .selectable(selected = isSelected, role = Role.Tab, onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = description }
                .padding(vertical = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
    ) {
        Text(
            text = WEEKDAY_SHORT.getValue(day.dayOfWeek),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Box(
            modifier = Modifier.sizeIn(minWidth = 36.dp, minHeight = 36.dp).clip(CircleShape).then(circle),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "${day.dayOfMonth}",
                style = MaterialTheme.typography.titleMedium,
                color = numberColor,
                maxLines = 1,
            )
        }
        val countColor =
            if (info.count > 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outline
        Row(modifier = Modifier.height(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (info.count > 0) "${info.count}" else "–",
                style = MaterialTheme.typography.labelMedium,
                color = countColor,
                maxLines = 1,
            )
            if (info.hasOverdue) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = LuxTheme.colors.dueOverdue,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@LuxPreviews
@Composable
private fun WeekStripPreview() {
    val today = LocalDate.of(2026, 12, 15)
    val counts = mapOf(14 to 2, 15 to 2, 16 to 1, 18 to 1, 20 to 2)
    var selected by remember { mutableStateOf(today) }
    LuxMapTheme {
        WeekStrip(
            selected = selected,
            today = today,
            dayInfo = { ScheduleDayInfo(count = counts[it.dayOfMonth] ?: 0, hasOverdue = it.dayOfMonth == 14) },
            onSelect = { selected = it },
            modifier = Modifier.padding(Spacing.md),
        )
    }
}
