package com.luxmap.feature.survey.data

import com.luxmap.feature.survey.data.dto.PoleListItemDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class PoleListItemMappingTest {
    @Test
    fun `maps the fixture identity and warranty of the lamp in service`() {
        val dto =
            Json { ignoreUnknownKeys = true }.decodeFromString<PoleListItemDto>(
                """
                {"pole_id":"P-1","fixture_status":"out","fixture_id":"FX-9","warranty_expiry":"2027-01-31",
                 "manufacturer":"Philips","lamp_model":"BRP131","lamp_watt":60,"lamp_count":2}
                """.trimIndent(),
            )
        val item = dto.toDomain()
        assertEquals("FX-9", item.fixtureId)
        assertEquals("2027-01-31", item.warrantyExpiry)
        assertEquals("Philips", item.manufacturer)
        assertEquals("BRP131", item.lampModel)
    }
}
