package com.luxmap.feature.workorder.ui.detail

import org.junit.Assert.assertEquals
import org.junit.Test

class SegmentLabelsTextTest {
    @Test
    fun `up to three roads are listed in full`() {
        assertEquals("A", segmentLabelsText(listOf("A")))
        assertEquals("A, B, C", segmentLabelsText(listOf("A", "B", "C")))
    }

    @Test
    fun `more roads are summarised so the card stays short`() {
        assertEquals("A, B, C và 2 tuyến khác", segmentLabelsText(listOf("A", "B", "C", "D", "E")))
    }
}
