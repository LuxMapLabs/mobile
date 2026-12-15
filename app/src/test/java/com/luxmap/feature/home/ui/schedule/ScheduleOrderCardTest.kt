package com.luxmap.feature.home.ui.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ScheduleOrderCardTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val day = LocalDate.of(2026, 12, 14)
    private val base =
        ScheduleItem(
            workOrderId = "WO-1",
            title = "Lệnh WO-1",
            taskKind = "repair",
            woStatus = "assigned",
            communeId = "COM-001",
        )

    private fun mark(
        item: ScheduleItem,
        open: Boolean,
    ) = scheduleDateMark(ScheduleEntry(item, day, isOpen = open, isPastSchedule = false), zone)

    @Test
    fun an_open_order_shows_its_due_date_or_says_it_has_none() {
        assertEquals("Hạn 16/12", mark(base.copy(dueDate = "2026-12-16"), open = true))
        assertEquals("Chưa có hạn", mark(base, open = true))
        assertEquals("Chưa có hạn", mark(base.copy(dueDate = "bad"), open = true))
    }

    @Test
    fun a_closed_order_shows_when_it_was_submitted_approved_or_cancelled_in_local_time() {
        assertEquals(
            "Nộp 14/12",
            mark(base.copy(woStatus = "done", completedAt = "2026-12-14T09:00:00Z"), open = false),
        )
        assertEquals(
            "Nghiệm thu 16/12",
            mark(base.copy(woStatus = "verified", closedAt = "2026-12-15T18:00:00Z"), open = false),
        )
        assertEquals(
            "Hủy 11/12",
            mark(base.copy(woStatus = "cancelled", closedAt = "2026-12-11T02:00:00Z"), open = false),
        )
    }

    @Test
    fun a_closed_order_without_its_timestamp_shows_no_date() {
        assertNull(mark(base.copy(woStatus = "verified"), open = false))
        assertNull(mark(base.copy(woStatus = "done", completedAt = "garbage"), open = false))
    }

    @Test
    fun the_meta_line_adds_the_fault_count_only_when_there_are_faults() {
        assertEquals("WO-1 · 4 sự cố", scheduleMetaLine(base.copy(faultCount = 4)))
        assertEquals("WO-1", scheduleMetaLine(base))
    }
}
