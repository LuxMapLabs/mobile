package com.luxmap.feature.map.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FixtureLifetimeTest {
    @Test
    fun `nothing to say while lifetime is healthy or unknown`() {
        assertNull(fixtureLifetimeAlert(50_000.0, 10_000.0, 40_000.0))
        assertNull(fixtureLifetimeAlert(null, 10_000.0, 40_000.0))
        assertNull(fixtureLifetimeAlert(50_000.0, null, null))
        assertNull(fixtureLifetimeAlert(0.0, 10.0, -10.0))
        assertNull(fixtureLifetimeAlert(50_000.0, Double.NaN, 1.0))
    }

    @Test
    fun `low and over lifetime use the web wording`() {
        assertEquals("Còn 4.000 giờ (8%)", fixtureLifetimeAlert(50_000.0, 46_000.0, 4_000.0))
        assertEquals("Quá tuổi thọ 1.250 giờ", fixtureLifetimeAlert(50_000.0, 51_250.0, -1_250.0))
    }
}
