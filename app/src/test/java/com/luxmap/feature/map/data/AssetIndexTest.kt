package com.luxmap.feature.map.data

import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.FeederHealth
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AssetIndexTest {
    private val dataset =
        GisMapDataset(
            poles = listOf(PoleMarker("POLE-56", "SEG-3", 10.0, 106.0, AssetCondition.NORMAL, null, false, false)),
            segments = listOf(RoadSegmentLine("SEG-3", "Liên thôn 3", false, 100, 1, emptyList())),
            cabinets =
                listOf(
                    CabinetMarker(
                        cabinetId = "CAB-1",
                        name = "Tủ chợ",
                        communeId = "COM-001",
                        lat = 10.0,
                        lng = 106.0,
                        feeders =
                            listOf(
                                CabinetFeeder("FDR-1", 1, FeederMode.AUTO, FeederPower.ON),
                                CabinetFeeder("FDR-9", 2, FeederMode.OFF, FeederPower.OFF),
                            ),
                        iotNodeCount = 1,
                    ),
                ),
        )

    @Test
    fun `codes and feeder health are merged by internal id`() {
        val merged =
            dataset.withAssets(
                AssetIndex(
                    poleRefs = mapOf("POLE-56" to "POLE-0002"),
                    segmentRefs = mapOf("SEG-3" to "DX-03"),
                    cabinetRefs = mapOf("CAB-1" to "TĐ-01"),
                    feeders = mapOf("FDR-1" to FeederInfo("L1", FeederHealth.NORMAL, FeederPower.OFF)),
                ),
            )

        assertEquals("POLE-0002", merged.poles.single().displayCode)
        assertEquals("DX-03", merged.segments.single().displayCode)
        assertEquals("TĐ-01", merged.cabinets.single().displayCode)
        val (known, missing) = merged.cabinets.single().feeders
        assertEquals("L1", known.displayCode)
        assertEquals(FeederHealth.NORMAL, known.health)
        assertEquals(FeederPower.OFF, known.power)
        assertEquals("FDR-9", missing.displayCode)
        assertNull(missing.health)
        assertEquals(FeederPower.OFF, missing.power)
    }

    @Test
    fun `fetchAllPages stops at total and on an empty page`() =
        runTest {
            val pages = mapOf(1 to listOf("a", "b"), 2 to listOf("c"))
            assertEquals(listOf("a", "b", "c"), fetchAllPages { AssetPage(pages[it].orEmpty(), total = 3) })
            assertEquals(
                listOf("a", "b"),
                fetchAllPages {
                    if (it == 1) {
                        AssetPage(
                            listOf("a", "b"),
                            total = 99,
                        )
                    } else {
                        AssetPage(emptyList(), total = 99)
                    }
                },
            )
        }
}
