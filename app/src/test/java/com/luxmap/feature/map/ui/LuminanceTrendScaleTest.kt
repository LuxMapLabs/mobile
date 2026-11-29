package com.luxmap.feature.map.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class LuminanceTrendScaleTest {
    @Test
    fun `scale includes the baseline, data and the dim threshold`() {
        val scale = luminanceTrendScale(values = listOf(90.0, 98.0), thresholdPercent = 70.0)

        assertEquals(70.0, scale.minPercent, 0.0)
        assertEquals(100.0, scale.maxPercent, 0.0)
    }

    @Test
    fun `data above the baseline expands the top of the scale`() {
        val scale = luminanceTrendScale(values = listOf(96.0, 104.0), thresholdPercent = 80.0)

        assertEquals(80.0, scale.minPercent, 0.0)
        assertEquals(104.0, scale.maxPercent, 0.0)
    }

    @Test
    fun `no threshold with all values at baseline keeps a non-zero range`() {
        val scale = luminanceTrendScale(values = listOf(100.0, 100.0), thresholdPercent = null)

        assertEquals(100.0, scale.minPercent, 0.0)
        assertEquals(100.0, scale.maxPercent, 0.0)
        assertEquals(1.0, scale.rangePercent, 0.0)
    }
}
