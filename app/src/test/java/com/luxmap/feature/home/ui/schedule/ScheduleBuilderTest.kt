package com.luxmap.feature.home.ui.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ScheduleBuilderTest {
    private val today = LocalDate.of(2026, 12, 15)
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")

    private fun item(
        id: String,
        status: String = "assigned",
        kind: String = "repair",
        scheduled: String? = null,
        completedAt: String? = null,
        closedAt: String? = null,
    ) = ScheduleItem(
        workOrderId = id,
        title = "Lệnh $id",
        taskKind = kind,
        woStatus = status,
        communeId = "COM-001",
        scheduledDate = scheduled,
        completedAt = completedAt,
        closedAt = closedAt,
    )

    private fun build(
        open: List<ScheduleItem> = emptyList(),
        closed: List<ScheduleItem> = emptyList(),
    ) = buildSchedule(open, closed, today, zone)

    private fun Schedule.idsOn(
        day: LocalDate,
        kind: String? = null,
    ) = entriesOn(day, kind).map { it.item.workOrderId }

    @Test
    fun an_open_order_lands_on_its_scheduled_date() {
        val schedule = build(open = listOf(item("WO-1", scheduled = "2026-12-16")))

        assertEquals(listOf("WO-1"), schedule.idsOn(LocalDate.of(2026, 12, 16)))
        assertTrue(schedule.entriesOn(LocalDate.of(2026, 12, 16)).single().isOpen)
    }

    @Test
    fun an_open_order_without_a_valid_scheduled_date_is_left_off_the_calendar() {
        val schedule =
            build(open = listOf(item("WO-1", scheduled = null), item("WO-2", scheduled = "not-a-date")))

        assertTrue(schedule.isEmpty)
        assertTrue(schedule.overdue.isEmpty())
    }

    @Test
    fun a_closed_order_without_a_scheduled_date_falls_back_to_closed_at_then_completed_at_in_local_time() {
        val schedule =
            build(
                closed =
                    listOf(
                        item(
                            "WO-1",
                            status = "verified",
                            closedAt = "2026-12-14T18:30:00Z",
                            completedAt = "2026-12-10T01:00:00Z",
                        ),
                        item("WO-2", status = "done", completedAt = "2026-12-12T03:00:00Z"),
                    ),
            )

        assertEquals(listOf("WO-1"), schedule.idsOn(LocalDate.of(2026, 12, 15)))
        assertEquals(listOf("WO-2"), schedule.idsOn(LocalDate.of(2026, 12, 12)))
    }

    @Test
    fun a_closed_order_with_a_scheduled_date_stays_on_that_date() {
        val schedule =
            build(
                closed =
                    listOf(
                        item("WO-1", status = "done", scheduled = "2026-12-09", completedAt = "2026-12-11T02:00:00Z"),
                    ),
            )

        assertEquals(listOf("WO-1"), schedule.idsOn(LocalDate.of(2026, 12, 9)))
    }

    @Test
    fun a_closed_order_with_no_usable_date_is_dropped() {
        val schedule = build(closed = listOf(item("WO-1", status = "cancelled", closedAt = "garbage")))

        assertTrue(schedule.isEmpty)
    }

    @Test
    fun an_order_in_both_sources_keeps_only_the_open_copy() {
        val schedule =
            build(
                open = listOf(item("WO-1", status = "in_progress", scheduled = "2026-12-15")),
                closed = listOf(item("WO-1", status = "done", scheduled = "2026-12-15")),
            )

        val entries = schedule.entriesOn(today)
        assertEquals(1, entries.size)
        assertTrue(entries.single().isOpen)
        assertEquals("in_progress", entries.single().item.woStatus)
    }

    @Test
    fun only_open_orders_before_today_are_overdue_and_they_are_listed_oldest_first() {
        val schedule =
            build(
                open =
                    listOf(
                        item("WO-1", scheduled = "2026-12-14"),
                        item("WO-2", scheduled = "2026-12-10"),
                        item("WO-3", scheduled = "2026-12-15"),
                    ),
                closed = listOf(item("WO-4", status = "done", scheduled = "2026-12-11")),
            )

        assertEquals(listOf("WO-2", "WO-1"), schedule.overdue.map { it.item.workOrderId })
        assertTrue(schedule.hasOverdueOn(LocalDate.of(2026, 12, 14)))
        assertFalse(schedule.hasOverdueOn(today))
        assertFalse(schedule.hasOverdueOn(LocalDate.of(2026, 12, 11)))
    }

    @Test
    fun a_day_lists_overdue_then_in_progress_then_assigned_then_done_verified_cancelled() {
        val day = "2026-12-14"
        val schedule =
            buildSchedule(
                open =
                    listOf(
                        item("assigned", status = "assigned", scheduled = "2026-12-16"),
                        item("in-progress", status = "in_progress", scheduled = "2026-12-16"),
                    ),
                closed =
                    listOf(
                        item("cancelled", status = "cancelled", scheduled = "2026-12-16"),
                        item("verified", status = "verified", scheduled = "2026-12-16"),
                        item("done", status = "done", scheduled = "2026-12-16"),
                    ),
                today = today,
                zone = zone,
            )
        val withOverdue =
            build(
                open =
                    listOf(
                        item("assigned", scheduled = day),
                        item("in-progress-late", status = "in_progress", scheduled = day),
                    ),
                closed = listOf(item("done", status = "done", scheduled = day)),
            )

        assertEquals(
            listOf("in-progress", "assigned", "done", "verified", "cancelled"),
            schedule.idsOn(LocalDate.of(2026, 12, 16)),
        )
        assertEquals(listOf("assigned", "in-progress-late", "done"), withOverdue.idsOn(LocalDate.of(2026, 12, 14)))
    }

    @Test
    fun the_kind_filter_narrows_entries_counts_overdue_and_kinds() {
        val schedule =
            build(
                open =
                    listOf(
                        item("WO-1", kind = "repair", scheduled = "2026-12-14"),
                        item("WO-2", kind = "inspection", scheduled = "2026-12-15"),
                        item("WO-3", kind = "inspection", scheduled = "2026-12-15"),
                    ),
            )

        assertEquals(setOf("repair", "inspection"), schedule.kinds)
        assertEquals(2, schedule.countOn(today))
        assertEquals(0, schedule.countOn(today, kind = "repair"))
        assertEquals(listOf("WO-2", "WO-3"), schedule.idsOn(today, kind = "inspection"))
        assertTrue(schedule.hasOverdueOn(LocalDate.of(2026, 12, 14), kind = "repair"))
        assertFalse(schedule.hasOverdueOn(LocalDate.of(2026, 12, 14), kind = "inspection"))
        assertTrue(schedule.overdue(kind = "inspection").isEmpty())
    }

    @Test
    fun the_nearest_day_with_orders_prefers_later_days_then_earlier_ones() {
        val schedule =
            build(
                open =
                    listOf(
                        item("WO-1", scheduled = "2026-12-12"),
                        item("WO-2", kind = "survey", scheduled = "2026-12-18"),
                        item("WO-3", scheduled = "2026-12-22"),
                    ),
            )

        assertEquals(LocalDate.of(2026, 12, 18), schedule.nearestDayWithItems(LocalDate.of(2026, 12, 17)))
        assertEquals(
            LocalDate.of(2026, 12, 22),
            schedule.nearestDayWithItems(LocalDate.of(2026, 12, 17), kind = "repair"),
        )
        assertEquals(LocalDate.of(2026, 12, 22), schedule.nearestDayWithItems(LocalDate.of(2026, 12, 25)))
        assertEquals(
            LocalDate.of(2026, 12, 18),
            schedule.nearestDayWithItems(LocalDate.of(2026, 12, 20), kind = "survey"),
        )
        assertNull(schedule.nearestDayWithItems(today, kind = "maintenance"))
    }
}
