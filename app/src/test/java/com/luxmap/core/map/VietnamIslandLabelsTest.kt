package com.luxmap.core.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VietnamIslandLabelsTest {
    @Test
    fun `both archipelagos are labelled as Vietnamese at the same points as LuxMap Web`() {
        assertEquals(
            listOf(
                MapPlaceLabel("QUẦN ĐẢO HOÀNG SA\n(TP. Đà Nẵng - Việt Nam)", 112.03, 16.41),
                MapPlaceLabel("QUẦN ĐẢO TRƯỜNG SA\n(Tỉnh Khánh Hòa - Việt Nam)", 113.16, 9.67),
            ),
            VN_ARCHIPELAGO_LABELS,
        )
    }

    @Test
    fun `the eleven island special zones are labelled`() {
        assertEquals(11, VN_SPECIAL_ZONE_LABELS.size)
        assertTrue(VN_SPECIAL_ZONE_LABELS.all { it.text.startsWith("ĐẶC KHU ") })
    }

    @Test
    fun `each archipelago label sits inside the box that hides foreign basemap names`() {
        VN_ARCHIPELAGO_LABELS.forEach { label ->
            assertTrue(
                label.text,
                VN_ARCHIPELAGO_MASK.any {
                    label.lng in it.minLng..it.maxLng && label.lat in it.minLat..it.maxLat
                },
            )
        }
    }
}
