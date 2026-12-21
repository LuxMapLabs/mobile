package com.luxmap.feature.workorder.polegps.ui

import com.luxmap.feature.workorder.polegps.data.CorridorCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CorridorTextTest {
    @Test
    fun `inside shows the distance to the road`() {
        assertEquals("Cách tuyến đường 12.3 m", corridorListLabel(CorridorCheck.Inside(12.34)))
    }

    @Test
    fun `outside says how far from the road and the limit`() {
        assertEquals(
            "Cách tuyến đường 31.0 m, xa quá 25 m",
            corridorListLabel(CorridorCheck.Outside(31.0)),
        )
        assertEquals("Xa tuyến đường quá 25 m", farFromRouteTitle())
        assertEquals("P-2, cách tuyến đường 31.4 m", outsideCorridorLabel("P-2", 31.4))
    }

    @Test
    fun `unknown shows nothing in the list but explains itself on the measure screen`() {
        assertNull(corridorListLabel(CorridorCheck.Unknown))
        assertEquals("Chưa so được với tuyến đường", corridorPreviewLabel(CorridorCheck.Unknown))
    }

    @Test
    fun `pole shift is measured from the old position`() {
        assertEquals("Cách vị trí cũ 30.7 m", poleShiftLabel(30.66))
        assertEquals(
            "Cách vị trí cũ của cột 30.7 m.",
            poleShiftWarning(30.66),
        )
    }

    @Test
    fun `previous distance is optional`() {
        assertNull(previousDistanceLabel(null))
        assertEquals("Lệch vị trí cũ 40.0 m", previousDistanceLabel(40.0))
    }
}
