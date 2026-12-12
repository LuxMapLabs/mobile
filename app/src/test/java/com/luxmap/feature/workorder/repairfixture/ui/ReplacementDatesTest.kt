package com.luxmap.feature.workorder.repairfixture.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ReplacementDatesTest {
    private val today = LocalDate.of(2026, 12, 11)
    private val assigned = LocalDate.of(2026, 12, 9)

    private fun millis(date: LocalDate) = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test
    fun `only days from the assignment day to today can be picked`() {
        val dates = ReplacementDates(assigned, today)
        assertFalse(dates.isSelectableDate(millis(assigned.minusDays(1))))
        assertTrue(dates.isSelectableDate(millis(assigned)))
        assertTrue(dates.isSelectableDate(millis(today)))
        assertFalse(dates.isSelectableDate(millis(today.plusDays(1))))
        assertFalse(dates.isSelectableYear(2027))
    }

    @Test
    fun `without an assignment day only future days are blocked`() {
        val dates = ReplacementDates(null, today)
        assertTrue(dates.isSelectableDate(millis(LocalDate.of(2020, 1, 1))))
        assertFalse(dates.isSelectableDate(millis(today.plusDays(1))))
    }
}
