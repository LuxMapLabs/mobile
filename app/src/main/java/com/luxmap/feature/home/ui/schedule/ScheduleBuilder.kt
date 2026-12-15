package com.luxmap.feature.home.ui.schedule

import com.luxmap.feature.workorder.ui.detail.workOrderScheduleWindow
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class ScheduleItem(
    val workOrderId: String,
    val title: String,
    val taskKind: String,
    val woStatus: String,
    val communeId: String,
    val communeName: String? = null,
    val scheduledDate: String? = null,
    val dueDate: String? = null,
    val faultCount: Int = 0,
    val completedAt: String? = null,
    val closedAt: String? = null,
)

data class ScheduleEntry(
    val item: ScheduleItem,
    val day: LocalDate,
    val isOpen: Boolean,
    val isPastSchedule: Boolean,
)

data class Schedule(
    val days: Map<LocalDate, List<ScheduleEntry>>,
    val overdue: List<ScheduleEntry>,
) {
    val isEmpty: Boolean get() = days.isEmpty()

    val kinds: Set<String> get() = days.values.flatten().mapTo(mutableSetOf()) { it.item.taskKind }

    fun entriesOn(
        day: LocalDate,
        kind: String? = null,
    ): List<ScheduleEntry> = days[day].orEmpty().filter { kind == null || it.item.taskKind == kind }

    fun countOn(
        day: LocalDate,
        kind: String? = null,
    ): Int = entriesOn(day, kind).size

    fun hasOverdueOn(
        day: LocalDate,
        kind: String? = null,
    ): Boolean = entriesOn(day, kind).any { it.isPastSchedule }

    fun overdue(kind: String? = null): List<ScheduleEntry> = overdue.filter { kind == null || it.item.taskKind == kind }

    fun nearestDayWithItems(
        from: LocalDate,
        kind: String? = null,
    ): LocalDate? {
        val withItems = days.keys.filter { countOn(it, kind) > 0 }
        return withItems.filter { it.isAfter(from) }.minOrNull()
            ?: withItems.filter { it.isBefore(from) }.maxOrNull()
    }
}

fun buildSchedule(
    open: List<ScheduleItem>,
    closed: List<ScheduleItem>,
    today: LocalDate,
    zone: ZoneId = ZoneId.systemDefault(),
): Schedule {
    val openIds = open.mapTo(mutableSetOf()) { it.workOrderId }
    val openEntries =
        open.mapNotNull { item ->
            val day = parseDate(item.scheduledDate) ?: return@mapNotNull null
            ScheduleEntry(
                item = item,
                day = day,
                isOpen = true,
                isPastSchedule = workOrderScheduleWindow(item.scheduledDate, today).isPastSchedule,
            )
        }
    val closedEntries =
        closed
            .filter { it.workOrderId !in openIds }
            .mapNotNull { item ->
                val day =
                    parseDate(item.scheduledDate)
                        ?: parseDay(item.closedAt, zone)
                        ?: parseDay(item.completedAt, zone)
                        ?: return@mapNotNull null
                ScheduleEntry(item = item, day = day, isOpen = false, isPastSchedule = false)
            }
    val all = openEntries + closedEntries
    return Schedule(
        days =
            all
                .groupBy { it.day }
                .mapValues { (_, entries) -> entries.sortedBy(::rank) },
        overdue = openEntries.filter { it.isPastSchedule }.sortedBy { it.day },
    )
}

private fun rank(entry: ScheduleEntry): Int =
    when {
        entry.isPastSchedule -> 0
        entry.isOpen && entry.item.woStatus == "in_progress" -> 1
        entry.isOpen -> 2
        entry.item.woStatus == "done" -> 3
        entry.item.woStatus == "verified" -> 4
        entry.item.woStatus == "cancelled" -> 5
        else -> 6
    }

private fun parseDate(value: String?): LocalDate? =
    try {
        value?.let(LocalDate::parse)
    } catch (e: DateTimeException) {
        null
    }

private fun parseDay(
    value: String?,
    zone: ZoneId,
): LocalDate? =
    try {
        value?.let { Instant.parse(it).atZone(zone).toLocalDate() }
    } catch (e: DateTimeException) {
        null
    }
