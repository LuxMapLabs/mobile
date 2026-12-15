package com.luxmap.feature.home.ui.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ScheduleAgendaTest {
    private val today = LocalDate.of(2026, 12, 15)
    private val thisWeek = LocalDate.of(2026, 12, 14)

    private fun open(
        id: String,
        scheduled: String,
        kind: String = "repair",
    ) = ScheduleItem(
        workOrderId = id,
        title = id,
        taskKind = kind,
        woStatus = "assigned",
        communeId = "C",
        scheduledDate = scheduled,
    )

    private val schedule =
        buildSchedule(
            open =
                listOf(
                    open("WO-old", "2026-12-08", kind = "inspection"),
                    open("WO-older", "2026-12-03"),
                    open("WO-this-week", "2026-12-14"),
                    open("WO-today", "2026-12-15"),
                ),
            closed = emptyList(),
            today = today,
            zone = ZoneId.of("Asia/Ho_Chi_Minh"),
        )

    @Test
    fun only_overdue_orders_from_earlier_weeks_are_listed_oldest_first() {
        assertEquals(
            listOf("WO-older", "WO-old"),
            olderOverdue(schedule, thisWeek, today, kind = null).map { it.item.workOrderId },
        )
    }

    @Test
    fun the_list_is_empty_when_looking_at_another_week() {
        assertTrue(olderOverdue(schedule, LocalDate.of(2026, 12, 7), today, kind = null).isEmpty())
        assertTrue(olderOverdue(schedule, LocalDate.of(2026, 12, 21), today, kind = null).isEmpty())
    }

    @Test
    fun the_kind_filter_applies_to_the_overdue_list() {
        assertEquals(
            listOf("WO-old"),
            olderOverdue(schedule, thisWeek, today, kind = "inspection").map { it.item.workOrderId },
        )
    }
}
