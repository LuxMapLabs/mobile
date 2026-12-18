package com.luxmap.feature.workorder.data

import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import com.luxmap.feature.workorder.data.sync.FaultOutcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.time.Instant

interface WorkOrderCompletionRepository {
    fun observeEvidence(workOrderId: String): Flow<LocalWorkOrderEvidenceEntity?>

    fun observeEvidenceList(workOrderId: String): Flow<List<LocalWorkOrderEvidenceEntity>>

    fun observeCompletion(workOrderId: String): Flow<LocalWorkOrderCompletionEntity?>

    fun observeSubmissionError(workOrderId: String): Flow<String?>

    fun observeIsSyncing(workOrderId: String): Flow<Boolean> = flowOf(false)

    suspend fun captureEvidence(
        workOrderId: String,
        kind: EvidenceKind,
        clientOpId: String,
        filePath: String,
        lat: Double,
        lng: Double,
        capturedAt: Instant,
        poleId: String? = null,
        assetKind: String? = null,
        assetId: String? = null,
    )

    suspend fun removeDraftEvidence(
        workOrderId: String,
        clientOpId: String,
    )

    suspend fun prepareEvidenceRework(
        workOrderId: String,
        previousClientOpId: String,
    )

    suspend fun releaseReturnedCompletions(workOrderIds: Collection<String>)

    suspend fun retryEvidenceSubmission(workOrderId: String): Boolean

    suspend fun syncNow()

    suspend fun reopenEvidenceSubmission(workOrderId: String): Boolean

    suspend fun reconcileEvidenceSubmission(workOrderId: String): EvidenceReconciliation

    suspend fun reopenConflictedEvidenceSubmission(
        workOrderId: String,
        checkedClientOpId: String,
    ): Boolean

    suspend fun reopenFailedSurvey(workOrderId: String): Boolean

    fun observeCompletionSyncStates(): Flow<Map<String, CompletionSyncState>>

    suspend fun captureAfterEvidence(
        workOrderId: String,
        clientOpId: String,
        filePath: String,
        lat: Double,
        lng: Double,
        capturedAt: Instant,
    )

    suspend fun submitCompletion(
        workOrderId: String,
        taskKind: String,
        reportNote: String,
        materialsUsed: String?,
        faultOutcomes: List<FaultOutcome>?,
    )

    suspend fun retakeEvidence(workOrderId: String)
}
