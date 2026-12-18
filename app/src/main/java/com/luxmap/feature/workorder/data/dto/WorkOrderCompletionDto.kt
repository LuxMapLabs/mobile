package com.luxmap.feature.workorder.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CompleteWorkOrderRequestDto(
    @SerialName("report_note") val reportNote: String,
    @SerialName("materials_used") val materialsUsed: String? = null,
    @SerialName("fault_outcomes") val faultOutcomes: List<FaultOutcomeRequestDto>? = null,
    @SerialName("pole_locations") val poleLocations: List<PoleLocationRequestDto>? = null,
    @SerialName("performed_at") val performedAt: String? = null,
    @SerialName("fixture_changes") val fixtureChanges: List<FixtureChangeRequestDto>? = null,
)

@Serializable
data class FaultOutcomeRequestDto(
    @SerialName("fault_id") val faultId: String,
    val outcome: String,
    val diagnosis: String? = null,
    @SerialName("diagnosis_note") val diagnosisNote: String? = null,
)

@Serializable
data class PoleLocationRequestDto(
    @SerialName("pole_id") val poleId: String,
    // Both null for a lamp-only report (PG-24): the pole keeps the position it already had.
    val lat: Double?,
    val lng: Double?,
    @SerialName("accuracy_m") val accuracyM: Double?,
    @SerialName("captured_at") val capturedAt: String,
    @SerialName("observed_lamp_state") val observedLampState: String? = null,
)

@Serializable
data class RequestCancellationRequestDto(
    val reason: String,
)

@Serializable
data class EvidenceItemDto(
    @SerialName("evidence_id") val evidenceId: String,
    val kind: String,
    @SerialName("captured_at") val capturedAt: String,
    val lat: Double,
    val lng: Double,
    @SerialName("thumbnail_url") val thumbnailUrl: String,
    @SerialName("original_url") val originalUrl: String,
    @SerialName("pole_id") val poleId: String? = null,
    @SerialName("asset_kind") val assetKind: String? = null,
    @SerialName("asset_id") val assetId: String? = null,
)
