package com.luxmap.feature.workorder.data.sync

import com.luxmap.feature.workorder.data.DIAGNOSIS_IOT_MEASUREMENT_FAULT
import com.luxmap.feature.workorder.data.dto.FixtureChangeRequestDto
import com.luxmap.feature.workorder.data.dto.PoleLocationRequestDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FaultOutcome(
    @SerialName("fault_id") val faultId: String,
    val outcome: String,
    val diagnosis: String? = null,
    @SerialName("diagnosis_note") val diagnosisNote: String? = null,
)

internal fun FaultOutcome.forCurrentContract(): FaultOutcome =
    when {
        outcome == "fault_absent" && diagnosis == DIAGNOSIS_IOT_MEASUREMENT_FAULT -> copy(outcome = "fault_present")
        outcome != "fault_present" && (diagnosis != null || diagnosisNote != null) ->
            copy(diagnosis = null, diagnosisNote = null)
        else -> this
    }

@Serializable
data class EvidenceSyncPayload(
    @SerialName("client_op_id") val clientOpId: String,
)

@Serializable
data class CompletionSyncPayload(
    @SerialName("work_order_id") val workOrderId: String,
    @SerialName("evidence_client_op_ids") val evidenceClientOpIds: List<String>? = null,
    @SerialName("pole_review_client_op_ids") val poleReviewClientOpIds: List<String>? = null,
    // Upload ops of each pole's latest photo/video. A survey can now complete before every
    // upload has finished, and the server refuses uploads once the work order is completed.
    @SerialName("pole_media_client_op_ids") val poleMediaClientOpIds: List<String>? = null,
    @SerialName("pole_locations") val poleLocations: List<PoleLocationRequestDto>? = null,
    @SerialName("post_started") val postStarted: Boolean = false,
    @SerialName("baseline_updated_at") val baselineUpdatedAt: String? = null,
    @SerialName("performed_at") val performedAt: String? = null,
    @SerialName("fixture_changes") val fixtureChanges: List<FixtureChangeRequestDto>? = null,
)
