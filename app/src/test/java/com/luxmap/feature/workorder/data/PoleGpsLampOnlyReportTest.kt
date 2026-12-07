package com.luxmap.feature.workorder.data

import com.luxmap.feature.workorder.data.dto.PoleLocationRequestDto
import com.luxmap.feature.workorder.data.dto.WorkOrderDetailDto
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.sync.CompletionSyncPayload
import com.luxmap.feature.workorder.polegps.data.MeasurementSource
import com.luxmap.feature.workorder.polegps.data.ObservedLampState
import com.luxmap.feature.workorder.polegps.data.PoleMeasurement
import com.luxmap.feature.workorder.polegps.data.isRetained
import com.luxmap.feature.workorder.polegps.data.keepsPosition
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

// PG-24: a pole that had a position is reported with its lamp state only when the engineer keeps that position.
class PoleGpsLampOnlyReportTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val capturedAt = "2026-12-07T12:00:00Z"
    private val note = "Đã ghi trạng thái đèn các cột."

    private val detail =
        json.decodeFromString<WorkOrderDetailDto>(
            """
            {
              "work_order_id": "WO-1", "title": "GPS", "task_kind": "pole_gps_update", "wo_status": "done",
              "report_note": "$note",
              "pole_ids": ["P-NEW", "P-OLD"],
              "lamp_state_pole_ids": ["P-NEW", "P-OLD"],
              "gps_optional_pole_ids": ["P-OLD"],
              "pole_locations": [
                {"pole_id": "P-NEW", "lat": 10.5, "lng": 106.5, "accuracy_m": 3.0,
                 "captured_at": "$capturedAt", "observed_lamp_state": "on"}
              ],
              "pole_lamp_reports": [
                {"pole_id": "P-OLD", "captured_at": "$capturedAt", "observed_lamp_state": "off"}
              ]
            }
            """.trimIndent(),
        )

    private val sent =
        listOf(
            PoleLocationRequestDto("P-NEW", 10.5, 106.5, 3.0, capturedAt, "on"),
            PoleLocationRequestDto("P-OLD", null, null, null, capturedAt, "off"),
        )

    private val completion = LocalWorkOrderCompletionEntity("WO-1", note, null, null, "COMP-1", "pending")

    @Test
    fun `detail keeps lamp-only reports beside the positioned ones`() {
        assertEquals(listOf("P-OLD"), detail.gpsOptionalPoleIds)
        val domain = detail.toWorkOrderDetail()
        assertEquals(listOf("P-OLD"), domain.gpsOptionalPoleIds)
        val lampOnly = domain.poleLocations.single { it.poleId == "P-OLD" }
        assertNull(lampOnly.lat)
        assertNull(lampOnly.lng)
        assertEquals("off", lampOnly.observedLampState)
        assertEquals(Instant.parse(capturedAt), lampOnly.capturedAt)
    }

    @Test
    fun `a lamp-only request encodes no position`() {
        val encoded = Json.encodeToString(sent[1])
        assertTrue(encoded.contains("\"lat\":null"))
        assertTrue(encoded.contains("\"observed_lamp_state\":\"off\""))
    }

    @Test
    fun `a server report holding the lamp-only report matches what was sent`() {
        val payload = CompletionSyncPayload("WO-1", poleLocations = sent)
        assertTrue(payload.hasValidGpsSnapshot())
        assertTrue(detail.holdsReportOf(completion, payload))
    }

    @Test
    fun `a server report with another lamp state does not match`() {
        val otherState = listOf(sent[0], sent[1].copy(observedLampState = "on"))
        val payload = CompletionSyncPayload("WO-1", poleLocations = otherState)
        assertFalse(detail.holdsReportOf(completion, payload))
    }

    @Test
    fun `a server report missing the lamp-only report does not match`() {
        val payload = CompletionSyncPayload("WO-1", poleLocations = sent)
        assertFalse(detail.copy(poleLampReports = emptyList()).holdsReportOf(completion, payload))
    }

    @Test
    fun `a lamp-only snapshot needs a state and no accuracy`() {
        val noState = sent[1].copy(observedLampState = null)
        val withAccuracy = sent[1].copy(accuracyM = 2.0)
        val halfPosition = sent[1].copy(lat = 10.5)
        for (bad in listOf(noState, withAccuracy, halfPosition)) {
            assertFalse(CompletionSyncPayload("WO-1", poleLocations = listOf(bad)).hasValidGpsSnapshot())
        }
    }

    @Test
    fun `a kept measurement is retained against a lamp-only report whatever its photo position`() {
        val prior = detail.toWorkOrderDetail().poleLocations.single { it.poleId == "P-OLD" }
        val measurement =
            PoleMeasurement(
                poleId = "P-OLD",
                lat = 10.7,
                lng = 106.7,
                accuracyM = 4.0,
                capturedAt = Instant.parse(capturedAt),
                source = MeasurementSource.DEVICE,
                observedLampState = ObservedLampState.OFF,
                keepPosition = true,
            )
        assertTrue(measurement.isRetained(prior))
        assertFalse(measurement.copy(observedLampState = ObservedLampState.ON).isRetained(prior))
        assertFalse(measurement.copy(keepPosition = false).isRetained(prior))
    }

    @Test
    fun `a kept measurement is not retained against a positioned report`() {
        val prior = detail.toWorkOrderDetail().poleLocations.single { it.poleId == "P-NEW" }
        val measurement =
            PoleMeasurement(
                poleId = "P-NEW",
                lat = 10.5,
                lng = 106.5,
                accuracyM = 3.0,
                capturedAt = Instant.parse(capturedAt),
                source = MeasurementSource.DEVICE,
                observedLampState = ObservedLampState.ON,
            )
        assertTrue(measurement.isRetained(prior))
        assertFalse(measurement.copy(keepPosition = true).isRetained(prior))
    }

    @Test
    fun `the prior reports a rework is judged against include the lamp-only ones`() {
        val prior = detail.reportedPoleLocations().associateBy { it.poleId }
        assertEquals(setOf("P-NEW", "P-OLD"), prior.keys)
        assertNull(prior.getValue("P-OLD").lat)
    }

    @Test
    fun `only a kept measurement with a lamp state keeps the old position`() {
        val kept =
            PoleMeasurement(
                poleId = "P-OLD",
                lat = 10.7,
                lng = 106.7,
                accuracyM = 4.0,
                capturedAt = Instant.parse(capturedAt),
                source = MeasurementSource.DEVICE,
                observedLampState = ObservedLampState.ON,
                keepPosition = true,
            )
        assertTrue(kept.keepsPosition(gpsOptional = true))
        assertFalse(kept.copy(keepPosition = false).keepsPosition(gpsOptional = true))
        assertFalse(kept.keepsPosition(gpsOptional = false))
        assertFalse(kept.copy(observedLampState = null).keepsPosition(gpsOptional = true))
    }
}
