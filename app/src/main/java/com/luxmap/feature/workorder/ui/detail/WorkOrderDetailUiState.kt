package com.luxmap.feature.workorder.ui.detail

import com.luxmap.core.theme.SyncStatus
import com.luxmap.feature.survey.data.PoleListItem
import com.luxmap.feature.workorder.data.ELECTRICAL_IOT_DIAGNOSES
import com.luxmap.feature.workorder.data.EvidenceReconciliation
import com.luxmap.feature.workorder.data.MAX_DIAGNOSIS_NOTE_LENGTH
import com.luxmap.feature.workorder.data.WorkOrderDetail
import com.luxmap.feature.workorder.data.WorkOrderFaultDetail
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import com.luxmap.feature.workorder.data.isElectricalIot
import com.luxmap.feature.workorder.data.sync.REOPEN_ONLY_ERRORS
import com.luxmap.feature.workorder.polegps.data.CorridorCheck
import com.luxmap.feature.workorder.polegps.data.PoleGpsAttachment
import com.luxmap.feature.workorder.polegps.data.PoleMeasurement
import com.luxmap.feature.workorder.polegps.data.PolePhotoStatus
import com.luxmap.feature.workorder.polegps.data.PoleReference
import com.luxmap.feature.workorder.polegps.data.isRetained
import com.luxmap.feature.workorder.polegps.data.keepsPosition
import com.luxmap.feature.workorder.polegps.data.photoStatus
import com.luxmap.feature.workorder.repairfixture.data.FixtureChangeAction
import com.luxmap.feature.workorder.repairfixture.data.FixtureContext
import com.luxmap.feature.workorder.repairfixture.data.FixtureDeclaration
import com.luxmap.feature.workorder.repairfixture.data.problems
import java.time.LocalDate
import java.time.ZoneId

sealed interface WorkOrderDetailUiState {
    data object Loading : WorkOrderDetailUiState

    data class Success(
        val detail: WorkOrderDetail,
        val localEvidence: List<LocalWorkOrderEvidenceEntity> = emptyList(),
        val localCompletion: LocalWorkOrderCompletionEntity? = null,
        val isOnline: Boolean = true,
        val reportNote: String = detail.reportNote.orEmpty(),
        val materialsUsed: String = detail.materialsUsed.orEmpty(),
        val faultOutcomes: Map<String, String> = emptyMap(),
        val faultDiagnoses: Map<String, String> = emptyMap(),
        val faultDiagnosisNotes: Map<String, String> = emptyMap(),
        val isStarting: Boolean = false,
        val startError: String? = null,
        val isSubmitting: Boolean = false,
        val submitError: String? = null,
        val isRequestingCancellation: Boolean = false,
        val cancellationError: String? = null,
        val justSubmitted: Boolean = false,
        val hasDraft: Boolean = false,
        val draftError: String? = null,
        val poleReferences: List<PoleReference> = emptyList(),
        val poleMeasurements: List<PoleMeasurement> = emptyList(),
        val poleAttachments: List<PoleGpsAttachment> = emptyList(),
        val poleLabels: OrderPoleLabels = OrderPoleLabels(),
        val serverAfterEvidenceCount: Int = 0,
        val evidenceReconciliation: EvidenceReconciliation? = null,
        val serverObservationPoleIds: Set<String>? = null,
        val fixtureDeclarations: List<FixtureDeclaration> = emptyList(),
        val orderPoles: List<PoleListItem> = emptyList(),
        val serverLabelPoleIds: Set<String> = emptySet(),
        val serverAfterPoleIds: Set<String> = emptySet(),
        val today: LocalDate = serverToday(),
        val submissionError: String? = null,
        val isSyncing: Boolean = false,
    ) : WorkOrderDetailUiState

    data object Empty : WorkOrderDetailUiState

    data class Error(val message: String, val isNetworkError: Boolean = false) : WorkOrderDetailUiState
}

internal const val MAX_REPORT_NOTE_LENGTH = 2000

fun WorkOrderDetailUiState.Success.faultRequiresDiagnosis(fault: WorkOrderFaultDetail): Boolean =
    fault.isElectricalIot() && faultOutcomes[fault.faultId] == "fault_present"

fun WorkOrderDetailUiState.Success.electricalDiagnosisFor(fault: WorkOrderFaultDetail): String? =
    if (faultRequiresDiagnosis(
            fault,
        )
    ) {
        faultDiagnoses[fault.faultId]?.takeIf { it in ELECTRICAL_IOT_DIAGNOSES }
    } else {
        null
    }

fun WorkOrderDetailUiState.Success.faultRequiresDiagnosisNote(fault: WorkOrderFaultDetail): Boolean =
    electricalDiagnosisFor(fault) != null

fun WorkOrderDetailUiState.Success.diagnosisNoteError(fault: WorkOrderFaultDetail): String? {
    if (!faultRequiresDiagnosisNote(fault)) return null
    val length = faultDiagnosisNotes[fault.faultId].orEmpty().trim().length
    return when {
        length == 0 -> "Bắt buộc nhập ghi chú kết luận"
        length > MAX_DIAGNOSIS_NOTE_LENGTH -> "Ghi chú kết luận tối đa $MAX_DIAGNOSIS_NOTE_LENGTH ký tự"
        else -> null
    }
}

fun WorkOrderDetailUiState.Success.isFaultOutcomeSelected(fault: WorkOrderFaultDetail): Boolean {
    return when (faultOutcomes[fault.faultId]) {
        "fault_absent" -> true
        "fault_present" -> !fault.isElectricalIot() || electricalDiagnosisFor(fault) != null
        else -> false
    }
}

fun WorkOrderDetailUiState.Success.isFaultOutcomeComplete(fault: WorkOrderFaultDetail): Boolean =
    isFaultOutcomeSelected(fault) && diagnosisNoteError(fault) == null

fun WorkOrderDetailUiState.Success.canSubmit(): Boolean {
    val requirements = submissionRequirements() ?: return false
    return requirements.all { it.met }
}

fun WorkOrderDetailUiState.Success.unsentPhotosWithoutAsset(): Int =
    localEvidence.count {
        it.kind == "observation" && it.assetId == null && it.uploadStatus != "synced" && it.uploadStatus != "superseded"
    }

private val serverZone: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

internal fun serverToday(): LocalDate = LocalDate.now(serverZone)

fun WorkOrderDetailUiState.Success.fixturePoleIds(): List<String> =
    if (detail.taskKind == "repair") detail.faults.mapNotNull { it.poleId }.distinct() else emptyList()

fun WorkOrderDetailUiState.Success.fixtureContext(poleId: String): FixtureContext {
    val pole = orderPoles.firstOrNull { it.poleId == poleId }
    val hasLabel =
        poleId in serverLabelPoleIds ||
            localEvidence.any { it.kind == "fixture_label" && it.poleId == poleId && it.uploadStatus != "superseded" }
    val hasAfter =
        poleId in serverAfterPoleIds ||
            localEvidence.any { it.kind == "after" && it.poleId == poleId && it.uploadStatus != "superseded" }
    return FixtureContext(
        today = today,
        assignedOn = detail.assignedAt?.atZone(serverZone)?.toLocalDate(),
        hasFixture = pole?.let { it.fixtureId != null },
        hasLabelPhoto = hasLabel,
        hasAfterPhoto = hasAfter,
    )
}

fun WorkOrderDetailUiState.Success.isFixturePoleDone(poleId: String): Boolean {
    val declaration = fixtureDeclarations.firstOrNull { it.poleId == poleId }
    return declaration != null && declaration.serverErrorCode == null &&
        declaration.problems(fixtureContext(poleId)).isEmpty()
}

fun WorkOrderDetailUiState.Success.fixtureDeclarationsReady(): Boolean = fixturePoleIds().all(::isFixturePoleDone)

fun WorkOrderDetailUiState.Success.firstIncompleteFixturePole(): String? =
    fixturePoleIds().firstOrNull { !isFixturePoleDone(it) }

fun WorkOrderDetailUiState.Success.repairPhotosPerPole(): Boolean {
    val poleIds = fixturePoleIds()
    if (poleIds.isEmpty()) return false
    return !poleIds.all { poleId ->
        fixtureDeclarations.any { it.poleId == poleId && it.action == FixtureChangeAction.NOT_FIXED }
    }
}

data class FixtureOutcomeCounts(val fixed: Int, val notFixed: Int)

fun WorkOrderDetailUiState.Success.fixtureOutcomeCounts(): FixtureOutcomeCounts {
    val declared = fixtureDeclarations.filter { it.poleId in fixturePoleIds() }
    val notFixed = declared.count { it.action == FixtureChangeAction.NOT_FIXED }
    return FixtureOutcomeCounts(fixed = declared.size - notFixed, notFixed = notFixed)
}

fun WorkOrderDetailUiState.Success.staleFixturePoleIds(): List<String> {
    val current = fixturePoleIds().toSet()
    return fixtureDeclarations.map { it.poleId }.filterNot { it in current }
}

fun WorkOrderDetailUiState.Success.hasFixtureServerError(): Boolean =
    fixtureDeclarations.any { it.serverErrorCode != null }

fun WorkOrderDetailUiState.Success.resendBlocked(): Boolean =
    hasFixtureServerError() || submissionError in REOPEN_ONLY_ERRORS

internal fun WorkOrderDetailUiState.Success.hasAfterEvidence(): Boolean =
    serverAfterEvidenceCount > 0 || localEvidence.any { it.kind == "after" && it.uploadStatus != "superseded" }

fun WorkOrderDetailUiState.Success.polePhotoStatus(poleId: String): PolePhotoStatus? =
    poleMeasurements.firstOrNull { it.poleId == poleId && poleId in detail.poleIds }?.let { measurement ->
        measurement.photoStatus(
            detail.poleLocations.firstOrNull { it.poleId == poleId },
            serverObservationPoleIds,
            localEvidence,
        )
    }

fun WorkOrderDetailUiState.Success.polesMissingPhoto(): List<String> = polesWithPhotoStatus(PolePhotoStatus.MISSING)

fun WorkOrderDetailUiState.Success.polesWithUnverifiedPhoto(): List<String> =
    polesWithPhotoStatus(PolePhotoStatus.UNVERIFIED)

private fun WorkOrderDetailUiState.Success.polesWithPhotoStatus(status: PolePhotoStatus): List<String> =
    poleMeasurements.map { it.poleId }.distinct().filter { polePhotoStatus(it) == status }

data class PoleGpsOutsidePole(val poleId: String, val distanceM: Double)

data class PoleGpsReportSummary(
    val assignedPoleIds: List<String>,
    val newPoleIds: List<String>,
    val retainedPoleIds: List<String>,
    val notIncludedPoleIds: List<String>,
    val missingPhotoPoleIds: List<String>,
    val unverifiedPhotoPoleIds: List<String>,
    val outsideCorridor: List<PoleGpsOutsidePole>,
    val keptPositionPoleIds: List<String> = emptyList(),
) {
    val includedCount: Int get() = newPoleIds.size + retainedPoleIds.size

    val movedPoleIds: List<String> get() = newPoleIds - keptPositionPoleIds.toSet()

    fun isReady(poleId: String): Boolean =
        (poleId in newPoleIds || poleId in retainedPoleIds) &&
            poleId !in missingPhotoPoleIds && poleId !in unverifiedPhotoPoleIds
}

fun WorkOrderDetailUiState.Success.poleGpsReportSummary(): PoleGpsReportSummary {
    val assigned = detail.poleIds.distinct()
    val measurements = poleMeasurements.filter { it.poleId in assigned }.associateBy { it.poleId }
    val included = assigned.filter { it in measurements }
    val retained =
        included.filter { poleId ->
            measurements.getValue(
                poleId,
            ).isRetained(detail.poleLocations.firstOrNull { it.poleId == poleId }, localEvidence)
        }
    val statuses = included.associateWith { polePhotoStatus(it) }
    val newPoles = included - retained.toSet()
    return PoleGpsReportSummary(
        assignedPoleIds = assigned,
        newPoleIds = newPoles,
        retainedPoleIds = retained,
        keptPositionPoleIds =
            newPoles.filter { measurements.getValue(it).keepsPosition(it in detail.gpsOptionalPoleIds) },
        notIncludedPoleIds = assigned - included.toSet(),
        missingPhotoPoleIds = included.filter { statuses[it] == PolePhotoStatus.MISSING },
        unverifiedPhotoPoleIds = included.filter { statuses[it] == PolePhotoStatus.UNVERIFIED },
        // PG-24: a pole that keeps its position is not moved, so the corridor does not apply to it.
        outsideCorridor =
            included.mapNotNull { poleId ->
                val measurement = measurements.getValue(poleId)
                if (measurement.keepsPosition(poleId in detail.gpsOptionalPoleIds)) return@mapNotNull null
                (measurement.corridor as? CorridorCheck.Outside)?.let {
                    PoleGpsOutsidePole(poleId, it.distanceM)
                }
            },
    )
}

internal fun WorkOrderDetail.isClosed(): Boolean = woStatus == "verified" || woStatus == "cancelled"

internal fun WorkOrderDetailUiState.Success.hasActiveLocalCompletion(): Boolean =
    !detail.isClosed() && localCompletion?.let { it.submitStatus != "draft" && !isReturnedForRework(this) } == true

fun WorkOrderDetailUiState.Success.syncStatus(): SyncStatus? =
    when (localCompletion?.submitStatus.takeUnless { detail.isClosed() }) {
        null -> null
        "pending" ->
            when {
                isSyncing -> SyncStatus.SYNCING
                isOnline -> SyncStatus.QUEUED_ONLINE
                else -> SyncStatus.QUEUED_OFFLINE
            }
        "synced" -> SyncStatus.DONE
        "failed" -> SyncStatus.FAILED
        "conflict" -> SyncStatus.CONFLICT
        else -> null
    }

data class OrderPoleLabels(
    val poleCodes: Map<String, String> = emptyMap(),
    val segmentLabels: List<String> = emptyList(),
)

internal fun orderPoleLabels(
    detail: WorkOrderDetail,
    poles: List<PoleListItem>,
): OrderPoleLabels {
    val wholeList = detail.taskKind == "survey" || detail.taskKind == "pole_gps_update"
    val faultPoleIds = detail.faults.mapNotNull { it.poleId }.toSet()
    val relevant =
        if (wholeList) {
            poles
        } else {
            poles.filter { it.poleId in faultPoleIds || (detail.segmentId != null && it.segmentId == detail.segmentId) }
        }
    return OrderPoleLabels(
        poleCodes = poles.associate { it.poleId to it.displayCode },
        segmentLabels = relevant.mapNotNull { it.segmentLabel }.distinct(),
    )
}
