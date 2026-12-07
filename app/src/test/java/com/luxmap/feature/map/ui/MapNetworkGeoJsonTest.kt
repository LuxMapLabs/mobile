package com.luxmap.feature.map.ui

import com.luxmap.core.theme.FeederHealth
import com.luxmap.feature.map.data.CabinetFeeder
import com.luxmap.feature.map.data.CabinetMarker
import com.luxmap.feature.map.data.CabinetTopology
import com.luxmap.feature.map.data.CommuneOutline
import com.luxmap.feature.map.data.FeederMode
import com.luxmap.feature.map.data.FeederPower
import com.luxmap.feature.map.data.TopologyEdge
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class MapNetworkGeoJsonTest {
    private fun features(geoJson: String) =
        Json.parseToJsonElement(geoJson).jsonObject["features"]!!.jsonArray.map { it.jsonObject }

    private fun JsonObject.prop(name: String) = this["properties"]!!.jsonObject[name]!!.jsonPrimitive.content

    private val cabinet =
        CabinetMarker(
            cabinetId = "CAB-1",
            name = "Tủ chợ",
            communeId = "COM-1",
            lat = 10.8,
            lng = 106.7,
            feeders =
                listOf(
                    CabinetFeeder("F-ON", 1, FeederMode.AUTO, FeederPower.ON),
                    CabinetFeeder("F-OFF", 2, FeederMode.OFF, FeederPower.OFF),
                ),
            iotNodeCount = 0,
        )

    @Test
    fun `cabinets carry only their id`() {
        val feature = features(listOf(cabinet).toCabinetGeoJson()).single()
        assertEquals("CAB-1", feature.prop("cabinet_id"))
        assertEquals(setOf("cabinet_id"), feature["properties"]!!.jsonObject.keys)
        assertEquals("[106.7,10.8]", feature["geometry"]!!.jsonObject["coordinates"].toString())
    }

    @Test
    fun `diagram edges take the web colour of their feeder`() {
        val cab =
            cabinet.copy(
                feeders =
                    listOf(
                        CabinetFeeder("F-ON", 1, FeederMode.AUTO, FeederPower.ON, health = FeederHealth.NORMAL),
                        CabinetFeeder("F-OFF", 2, FeederMode.OFF, FeederPower.OFF, health = FeederHealth.NORMAL),
                        CabinetFeeder("F-BAD", 3, FeederMode.ON, FeederPower.OFF, health = FeederHealth.INCIDENT),
                        CabinetFeeder("F-NEW", 4, FeederMode.ON, FeederPower.ON),
                    ),
            )
        val topology =
            CabinetTopology(
                edges =
                    listOf("F-ON", "F-OFF", "F-BAD", "F-NEW", "F-MISSING").map {
                        TopologyEdge(it, "P-$it", listOf(106.7 to 10.8, 106.71 to 10.81))
                    },
                unlocatedPoleCount = 0,
                unroutedPoleCount = 0,
            )
        val colors = features(topology.toTopologyGeoJson(cab)).map { it.prop("line_color") }
        assertEquals(listOf("#10B981", "#F8FAFC", "#EF4444", "#94A3B8", "#94A3B8"), colors)
    }

    @Test
    fun `communes become multipolygons with their id`() {
        val ring = listOf(106.0 to 10.0, 106.1 to 10.0, 106.1 to 10.1, 106.0 to 10.0)
        val feature =
            features(
                listOf(CommuneOutline("COM-1", "Phước Hiệp", listOf(listOf(ring)))).toCommuneGeoJson(),
            ).single()
        assertEquals("COM-1", feature.prop("commune_id"))
        assertEquals("MultiPolygon", feature["geometry"]!!.jsonObject["type"]!!.jsonPrimitive.content)
    }
}
