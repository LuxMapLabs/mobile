package com.luxmap.feature.map.ui

import com.luxmap.core.theme.AssetCondition
import com.luxmap.feature.map.data.FeederPower
import com.luxmap.feature.map.data.PoleMarker
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class PoleGeoJsonRendererTest {
    private fun pole(
        id: String,
        status: AssetCondition,
        power: FeederPower,
    ) = PoleMarker(id, null, 10.0, 106.0, status, null, false, false, powerState = power)

    @Test
    fun `each pole carries its lamp state for the marker`() {
        val json =
            listOf(
                pole("P-1", AssetCondition.NORMAL, FeederPower.OFF),
                pole("P-2", AssetCondition.NORMAL, FeederPower.ON),
                pole("P-3", AssetCondition.OUT, FeederPower.ON),
            ).toGeoJson()

        val states =
            Json.parseToJsonElement(json).jsonObject.getValue("features").jsonArray.map {
                it.jsonObject.getValue("properties").jsonObject.getValue("lamp_state").jsonPrimitive.content
            }
        assertEquals(listOf("off", "on", "out"), states)
    }
}
