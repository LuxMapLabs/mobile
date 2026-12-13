package com.luxmap.feature.history.ui

import com.luxmap.feature.history.data.HistoryItem
import org.junit.Assert.assertEquals
import org.junit.Test

private fun item(
    id: String,
    kind: String,
) = HistoryItem(
    workOrderId = id,
    title = "Lệnh $id",
    taskKind = kind,
    woStatus = "verified",
    communeId = "COM-001",
    updatedAt = "2026-12-01T00:00:00Z",
    scheduledDate = null,
)

class HistoryFilterTest {
    @Test
    fun `maintenance orders get their own filter`() {
        val items = listOf(item("R", "repair"), item("M1", "maintenance"), item("M2", "maintenance"))
        assertEquals(
            listOf(HistoryFilter.ALL, HistoryFilter.REPAIR, HistoryFilter.MAINTENANCE),
            items.availableFilters(),
        )
        assertEquals(2, items.countFor(HistoryFilter.MAINTENANCE))
        assertEquals(listOf("M1", "M2"), items.filteredBy(HistoryFilter.MAINTENANCE).map { it.workOrderId })
    }

    @Test
    fun `an unknown kind only shows under all`() {
        val items = listOf(item("X", "audit"))
        assertEquals(listOf(HistoryFilter.ALL), items.availableFilters())
        assertEquals(1, items.countFor(HistoryFilter.ALL))
    }
}
