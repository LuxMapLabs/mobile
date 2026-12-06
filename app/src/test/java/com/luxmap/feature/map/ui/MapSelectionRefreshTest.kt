package com.luxmap.feature.map.ui

import com.luxmap.core.theme.AssetCondition
import com.luxmap.feature.map.data.PoleMarker
import com.luxmap.feature.map.data.RoadSegmentLine
import org.junit.Assert.assertEquals
import org.junit.Test

class MapSelectionRefreshTest {
    private fun pole(
        id: String,
        ref: String? = null,
        lat: Double = 10.0,
    ) = PoleMarker(id, null, lat, 106.0, AssetCondition.NORMAL, null, false, false, externalRef = ref)

    private fun segment(
        id: String,
        ref: String? = null,
    ) = RoadSegmentLine(id, "Tuyến", false, 100, 1, emptyList(), externalRef = ref)

    @Test
    fun `a picked pole takes the latest copy with its field code`() {
        val picked = pole("P-1")
        val latest = listOf(pole("P-1", ref = "TB-1"), pole("P-2"))

        assertEquals("TB-1", picked.refreshedFrom(latest, proposed = false).externalRef)
    }

    @Test
    fun `a proposed position keeps its own coordinates and only borrows the code`() {
        val picked = pole("P-1", lat = 11.0)
        val latest = listOf(pole("P-1", ref = "TB-1", lat = 10.0))

        val refreshed = picked.refreshedFrom(latest, proposed = true)

        assertEquals(11.0, refreshed.lat, 0.0)
        assertEquals("TB-1", refreshed.externalRef)
    }

    @Test
    fun `a pole missing from the latest data is kept as picked`() {
        val picked = pole("P-1", ref = "TB-1")

        assertEquals(picked, picked.refreshedFrom(emptyList(), proposed = false))
    }

    @Test
    fun `a picked segment takes the latest copy`() {
        val picked = segment("S-1")

        assertEquals("DX-03", picked.refreshedFrom(listOf(segment("S-1", "DX-03"))).externalRef)
        assertEquals(picked, picked.refreshedFrom(emptyList()))
    }
}
