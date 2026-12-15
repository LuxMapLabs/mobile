package com.luxmap.feature.home.ui.schedule

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ScheduleCalendarTest {
    private val today = LocalDate.of(2026, 12, 15)

    @Test
    fun a_week_starts_on_monday_even_from_a_sunday() {
        assertEquals(LocalDate.of(2026, 12, 14), mondayOf(LocalDate.of(2026, 12, 20)))
        assertEquals(LocalDate.of(2026, 12, 14), mondayOf(LocalDate.of(2026, 12, 14)))
    }

    @Test
    fun the_current_week_is_called_this_week_and_others_work_week() {
        assertEquals("Tuần này", weekTitle(LocalDate.of(2026, 12, 14), today))
        assertEquals("Tuần làm việc", weekTitle(LocalDate.of(2026, 12, 21), today))
    }

    @Test
    fun the_week_range_shows_the_year_once_unless_the_week_crosses_a_year() {
        assertEquals("14/12 – 20/12/2026", weekRange(LocalDate.of(2026, 12, 14)))
        assertEquals("28/12/2026 – 03/01/2027", weekRange(LocalDate.of(2026, 12, 28)))
    }

    @Test
    fun filter_chips_follow_a_fixed_order_and_skip_unknown_kinds() {
        assertEquals(
            listOf("repair", "survey", "maintenance"),
            scheduleFilterKinds(setOf("maintenance", "weird_kind", "survey", "repair")),
        )
    }
}
