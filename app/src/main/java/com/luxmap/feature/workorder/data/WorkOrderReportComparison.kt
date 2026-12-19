package com.luxmap.feature.workorder.data

import com.luxmap.feature.workorder.data.dto.FixtureChangeRequestDto
import com.luxmap.feature.workorder.data.dto.PoleLocationRequestDto
import com.luxmap.feature.workorder.data.dto.WorkOrderDetailDto
import com.luxmap.feature.workorder.data.dto.asRequest
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.sync.CompletionSyncPayload
import com.luxmap.feature.workorder.data.sync.FaultOutcome
import com.luxmap.feature.workorder.data.sync.forCurrentContract
import com.luxmap.feature.workorder.polegps.data.ObservedLampState
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit

internal fun WorkOrderDetailDto.holdsReportOf(
    completion: LocalWorkOrderCompletionEntity,
    payload: CompletionSyncPayload? = null,
): Boolean {
    if (reportNote?.trim() != completion.reportNote.trim() ||
        materialsUsed.orEmpty().trim() != completion.materialsUsed.orEmpty().trim()
    ) {
        return false
    }
    if (taskKind == "pole_gps_update") {
        val expected = payload?.poleLocations ?: return false
        return workOrderId == completion.workOrderId && payload.workOrderId == workOrderId &&
            payload.hasValidGpsSnapshot() && matchesGpsReport(expected)
    }
    if (payload?.poleLocations != null) return false
    if (taskKind == "repair" && payload?.fixtureChanges != null) return matchesFixtureReport(payload.fixtureChanges)
    if (taskKind != "inspection") return true
    val expected =
        try {
            completion.faultOutcomesJson?.let { Json.decodeFromString<List<FaultOutcome>>(it) }.orEmpty()
        } catch (_: SerializationException) {
            return false
        }
    val outcomesMatch =
        expected.size == faults.size && expected.map { it.faultId }.distinct().size == expected.size &&
            faults.all { fault ->
                val sent = expected.firstOrNull { it.faultId == fault.faultId }
                sent != null && fault.inspectionOutcome in setOf(sent.outcome, sent.forCurrentContract().outcome)
            }
    if (!outcomesMatch) return false
    val expectedDiagnoses = expected.filter { it.diagnosis != null }
    val relevantReports =
        if (woStatus == "in_progress") {
            val latestSupersededAt = inspectionReports.mapNotNull { it.supersededAt }.maxOrNull()
            if (latestSupersededAt == null) {
                emptyList()
            } else {
                inspectionReports.filter { it.supersededAt == latestSupersededAt }
            }
        } else {
            inspectionReports.filter { it.status != "superseded" }
        }
    val reportsByFault = relevantReports.associateBy { it.faultId }
    return relevantReports.size == expectedDiagnoses.size && reportsByFault.size == relevantReports.size &&
        expectedDiagnoses.all { sent ->
            val received = reportsByFault[sent.faultId]
            received != null &&
                received.diagnosis == sent.diagnosis &&
                received.diagnosisNote.trim() == sent.diagnosisNote.orEmpty().trim()
        }
}

internal fun CompletionSyncPayload.hasValidGpsSnapshot(): Boolean {
    val locations = poleLocations ?: return false
    return locations.isNotEmpty() && locations.map { it.poleId }.toSet().size == locations.size &&
        locations.all { pole ->
            val lat = pole.lat
            val lng = pole.lng
            val position =
                if (lat == null && lng == null) {
                    // PG-24: a lamp-only report carries a state and no accuracy.
                    pole.accuracyM == null && pole.observedLampState != null
                } else {
                    lat != null && lat in -90.0..90.0 && lng != null && lng in -180.0..180.0 &&
                        pole.accuracyM.let { it == null || (it.isFinite() && it >= 0) }
                }
            pole.poleId.isNotBlank() && position && normalizedGpsTime(pole.capturedAt) != null &&
                (pole.observedLampState == null || ObservedLampState.fromWire(pole.observedLampState) != null)
        }
}

private fun WorkOrderDetailDto.matchesGpsReport(expected: List<PoleLocationRequestDto>): Boolean {
    // PG-24: the server keeps lamp-only reports apart from the reports with a position.
    val (positioned, lampOnly) = expected.partition { it.lat != null }
    if (poleLocations.size != positioned.size || poleLampReports.size != lampOnly.size) {
        return false
    }
    val actual = poleLocations.associateBy { it.poleId }
    val lampReports = poleLampReports.associateBy { it.poleId }
    return actual.size == positioned.size && lampReports.size == lampOnly.size &&
        lampOnly.all { sent ->
            val received = lampReports[sent.poleId]
            val sentAt = normalizedGpsTime(sent.capturedAt)
            received != null && sentAt != null && normalizedGpsTime(received.capturedAt) == sentAt &&
                received.observedLampState == sent.observedLampState
        } &&
        positioned.all { sent ->
            val received = actual[sent.poleId]
            val sentAt = normalizedGpsTime(sent.capturedAt)
            received != null && sentAt != null && received.lat == sent.lat && received.lng == sent.lng &&
                received.accuracyM == sent.accuracyM && normalizedGpsTime(received.capturedAt) == sentAt &&
                received.observedLampState == sent.observedLampState
        }
}

private fun normalizedGpsTime(value: String) =
    runCatching { OffsetDateTime.parse(value).toInstant().truncatedTo(ChronoUnit.MICROS) }.getOrNull()

private fun WorkOrderDetailDto.matchesFixtureReport(expected: List<FixtureChangeRequestDto>): Boolean {
    val received = fixtureChanges.associateBy { it.poleId }
    return received.size == fixtureChanges.size && fixtureChanges.size == expected.size &&
        expected.all { sent -> received[sent.poleId]?.asRequest() == sent }
}
