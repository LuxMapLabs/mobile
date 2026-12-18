package com.luxmap.feature.workorder.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.luxmap.core.sync.SYNC_ATTEMPTS_EXHAUSTED
import com.luxmap.core.sync.SyncQueueEntity
import com.luxmap.feature.workorder.data.EvidenceKind
import com.luxmap.feature.workorder.data.dto.FixtureChangeRequestDto
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import com.luxmap.feature.workorder.data.hasValidGpsSnapshot
import com.luxmap.feature.workorder.data.sync.CompletionSyncPayload
import com.luxmap.feature.workorder.data.sync.EVIDENCE_REPLACEMENT_REQUIRED
import com.luxmap.feature.workorder.data.sync.EvidenceSyncPayload
import com.luxmap.feature.workorder.data.sync.REOPEN_ONLY_ERRORS
import com.luxmap.feature.workorder.polegps.data.PHOTO_REPLACEMENT_REQUIRED
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant

@Dao
interface WorkOrderCompletionDao {
    @Query("SELECT * FROM local_lux_reading WHERE photoId = :photoId ORDER BY rowid DESC LIMIT 1")
    suspend fun surveyLux(photoId: String): com.luxmap.feature.survey.data.entity.LocalLuxReadingEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEvidence(evidence: LocalWorkOrderEvidenceEntity)

    @Transaction
    suspend fun insertDraftEvidence(evidence: LocalWorkOrderEvidenceEntity) {
        val completion = completionByWorkOrderId(evidence.workOrderId)
        check(completion == null || completion.submitStatus == "draft") { "Work order has already been submitted" }
        insertEvidence(evidence)
    }

    @Query(
        "SELECT EXISTS(SELECT 1 FROM sync_queue WHERE status = 'syncing' AND (" +
            "clientOpId IN (SELECT clientOpId FROM local_work_order_completion WHERE workOrderId = :workOrderId) OR " +
            "clientOpId IN (SELECT clientOpId FROM local_work_order_evidence WHERE workOrderId = :workOrderId)))",
    )
    fun observeIsSyncing(workOrderId: String): Flow<Boolean>

    @Query(EVIDENCE_WITH_UPLOAD_STATUS)
    fun observeEvidenceList(workOrderId: String): Flow<List<LocalWorkOrderEvidenceEntity>>

    @Query(EVIDENCE_WITH_UPLOAD_STATUS)
    suspend fun evidenceWithUploadStatus(workOrderId: String): List<LocalWorkOrderEvidenceEntity>

    @Query(
        "SELECT * FROM local_work_order_evidence WHERE workOrderId = :workOrderId AND kind = :kind " +
            "AND uploadStatus != 'superseded' " +
            "ORDER BY capturedAt ASC, clientOpId ASC",
    )
    suspend fun evidenceForCompletion(
        workOrderId: String,
        kind: String,
    ): List<LocalWorkOrderEvidenceEntity>

    @Query(
        "SELECT CASE WHEN evidence.uploadStatus = 'synced' THEN 'done' ELSE (" +
            "SELECT status FROM sync_queue WHERE clientOpId = evidence.clientOpId " +
            "AND opType = 'upload_work_order_evidence' ORDER BY id DESC LIMIT 1) END " +
            "FROM local_work_order_evidence AS evidence WHERE workOrderId = :workOrderId AND clientOpId = :clientOpId",
    )
    suspend fun completionEvidenceStatus(
        workOrderId: String,
        clientOpId: String,
    ): String?

    @Query("SELECT clientOpId FROM sync_queue WHERE clientOpId = 'start:' || :workOrderId AND status != 'done' LIMIT 1")
    suspend fun startDependency(workOrderId: String): String?

    @Insert
    suspend fun insertSubmissionQueueRows(rows: List<SyncQueueEntity>)

    @Transaction
    suspend fun stageEvidenceCompletion(
        completion: LocalWorkOrderCompletionEntity,
        kind: String,
        hasServerAfterEvidence: Boolean = false,
        performedAt: String? = null,
        fixtureChanges: List<FixtureChangeRequestDto>? = null,
        labelPoleIds: Set<String> = emptySet(),
    ): Boolean {
        val workOrderId = completion.workOrderId
        val previous = completionByWorkOrderId(workOrderId)
        if (previous != null && previous.submitStatus != "draft") return false

        val primary = evidenceForCompletion(workOrderId, kind)
        check(kind != "after" || primary.isNotEmpty() || hasServerAfterEvidence) {
            "An after photo is required for repair completion"
        }
        val labels =
            if (labelPoleIds.isEmpty()) {
                emptyList()
            } else {
                evidenceForCompletion(workOrderId, EvidenceKind.FIXTURE_LABEL.wireValue)
                    .filter { it.poleId in labelPoleIds }
            }
        val before =
            if (kind == EvidenceKind.AFTER.wireValue) {
                evidenceForCompletion(workOrderId, EvidenceKind.BEFORE.wireValue)
            } else {
                emptyList()
            }
        val evidence = before + primary + labels
        val now = Instant.now()
        val start = startDependency(workOrderId)
        val operations =
            buildList {
                for (photo in evidence) {
                    if (previous != null) resetRetryablePhoto(photo.clientOpId, now)
                    if (completionEvidenceStatus(workOrderId, photo.clientOpId) != null) continue
                    updateEvidenceUploadStatus(photo.clientOpId, "pending")
                    add(
                        submissionQueueRow(
                            photo.clientOpId,
                            "upload_work_order_evidence",
                            Json.encodeToString(EvidenceSyncPayload(photo.clientOpId)),
                            now,
                            start,
                        ),
                    )
                }
                val payload =
                    CompletionSyncPayload(
                        workOrderId,
                        evidence.map { it.clientOpId },
                        performedAt = performedAt,
                        fixtureChanges = fixtureChanges,
                    )
                val payloadJson = Json.encodeToString(payload)
                add(submissionQueueRow(completion.clientOpId, "complete_work_order", payloadJson, now, start))
            }
        insertOrReplaceCompletion(completion)
        insertSubmissionQueueRows(operations)
        return true
    }

    @Transaction
    suspend fun stageCompletion(
        completion: LocalWorkOrderCompletionEntity,
        payload: CompletionSyncPayload,
    ): Boolean {
        val workOrderId = completion.workOrderId
        if (completionByWorkOrderId(workOrderId)?.submitStatus == "pending") return false
        insertOrReplaceCompletion(completion)
        insertSubmissionQueueRows(
            listOf(
                submissionQueueRow(
                    completion.clientOpId,
                    "complete_work_order",
                    Json.encodeToString(payload),
                    Instant.now(),
                    startDependency(workOrderId),
                ),
            ),
        )
        return true
    }

    @Query(
        "UPDATE sync_queue SET payloadJson = :payloadJson WHERE clientOpId = :clientOpId " +
            "AND opType = 'complete_work_order'",
    )
    suspend fun updateCompletionPayload(
        clientOpId: String,
        payloadJson: String,
    )

    @Query("SELECT * FROM sync_queue WHERE clientOpId = :clientOpId AND opType = :opType ORDER BY id DESC LIMIT 1")
    suspend fun submissionOperation(
        clientOpId: String,
        opType: String,
    ): SyncQueueEntity?

    @Query(
        """
        SELECT photo.photoId || ':review'
        FROM local_pole_photo AS photo
        WHERE photo.workOrderId = :workOrderId AND photo.draftFinalCvState IS NOT NULL
            AND NOT EXISTS (
                SELECT 1 FROM local_survey_pole_skip AS skip
                WHERE skip.workOrderId = photo.workOrderId AND skip.poleId = photo.poleId
            )
            AND photo.rowid = (
                SELECT MAX(latest.rowid) FROM local_pole_photo AS latest
                WHERE latest.workOrderId = photo.workOrderId AND latest.poleId = photo.poleId
            )
        """,
    )
    suspend fun pendingLatestPoleReviewIds(workOrderId: String): List<String>

    // The upload op of a pole photo/video uses the local photoId as its clientOpId.
    @Query(
        """
        SELECT photo.photoId FROM local_pole_photo AS photo
        WHERE photo.workOrderId = :workOrderId
            AND NOT EXISTS (
                SELECT 1 FROM local_survey_pole_skip AS skip
                WHERE skip.workOrderId = photo.workOrderId AND skip.poleId = photo.poleId
            )
            AND photo.rowid = (
                SELECT MAX(latest.rowid) FROM local_pole_photo AS latest
                WHERE latest.workOrderId = photo.workOrderId AND latest.poleId = photo.poleId
            )
        """,
    )
    suspend fun latestPoleMediaIds(workOrderId: String): List<String>

    @Query(
        """
        SELECT COALESCE(
            (SELECT status FROM sync_queue WHERE clientOpId = :photoId
                AND (status != 'done' OR photo.serverPhotoId IS NOT NULL) ORDER BY id DESC LIMIT 1),
            CASE WHEN photo.serverPhotoId IS NOT NULL THEN 'done' END
        )
        FROM local_pole_photo AS photo WHERE photo.workOrderId = :workOrderId AND photo.photoId = :photoId
        """,
    )
    suspend fun surveyMediaStatus(
        workOrderId: String,
        photoId: String,
    ): String?

    @Query(
        """
        SELECT photo.photoId FROM local_pole_photo AS photo
        JOIN local_survey_pole_skip AS skip USING (workOrderId, poleId)
        WHERE photo.workOrderId = :workOrderId
        """,
    )
    suspend fun skippedSurveyMediaIds(workOrderId: String): List<String>

    @Query("DELETE FROM sync_queue WHERE id = :id AND status = 'failed'")
    suspend fun deleteFailedOperation(id: Long)

    @Query(
        "UPDATE sync_queue SET status = 'queued', attemptCount = 0, lastError = NULL, updatedAt = :now " +
            "WHERE opType = 'upload_work_order_evidence' AND clientOpId = :clientOpId " +
            "AND status = 'failed' AND lastError = '$SYNC_ATTEMPTS_EXHAUSTED'",
    )
    suspend fun resetRetryablePhoto(
        clientOpId: String,
        now: Instant,
    )

    @Query("SELECT * FROM sync_queue WHERE clientOpId IN (:clientOpIds)")
    suspend fun operations(clientOpIds: List<String>): List<SyncQueueEntity>

    @Query(
        "UPDATE sync_queue SET status = 'queued', attemptCount = 0, lastError = NULL, updatedAt = :now " +
            "WHERE clientOpId IN (:clientOpIds) AND status = 'failed'",
    )
    suspend fun resetFailedOperations(
        clientOpIds: List<String>,
        now: Instant,
    )

    @Transaction
    suspend fun retryEvidenceSubmission(workOrderId: String): Boolean {
        val operation = failedEvidenceCompletion(workOrderId) ?: return false
        if (operation.lastError in REOPEN_ONLY_ERRORS) return false
        val payload = Json.decodeFromString<CompletionSyncPayload>(operation.payloadJson)
        val parts =
            operations(
                payload.evidenceClientOpIds.orEmpty() +
                    payload.poleMediaClientOpIds.orEmpty() +
                    payload.poleReviewClientOpIds.orEmpty(),
            ) + operation
        val all = parts + operations(parts.mapNotNull { it.dependsOnClientOpId })
        if (all.any { it.status == "conflict" || it.lastError == EVIDENCE_REPLACEMENT_REQUIRED }) return false
        resetFailedOperations(all.map { it.clientOpId }.distinct(), Instant.now())
        updateCompletionSubmitStatus(workOrderId, "pending")
        return true
    }

    @Transaction
    suspend fun reopenEvidenceSubmission(workOrderId: String): List<String>? {
        val operation = failedEvidenceCompletion(workOrderId) ?: return null
        val failed = failedPhotoOperations(operation)
        val (rejected, resendable) = failed.partition { it.lastError == EVIDENCE_REPLACEMENT_REQUIRED }
        val (labels, photos) =
            resendable.partition { evidenceByClientOpId(it.clientOpId)?.kind == EvidenceKind.FIXTURE_LABEL.wireValue }
        if (photos.isNotEmpty()) resetFailedOperations(photos.map { it.clientOpId }, Instant.now())
        for (label in labels) {
            deleteFailedOperation(label.id)
            updateEvidenceUploadStatus(label.clientOpId, "draft")
        }
        val files = rejected.mapNotNull { evidenceByClientOpId(it.clientOpId)?.filePath }
        for (photo in rejected) {
            deleteFailedOperation(photo.id)
            deleteEvidence(photo.clientOpId)
        }
        deleteFailedOperation(operation.id)
        updateCompletionSubmitStatus(workOrderId, "draft")
        return files
    }

    @Query(
        "UPDATE sync_queue SET status = 'queued', attemptCount = 0, lastError = NULL, updatedAt = :now " +
            "WHERE clientOpId IN (:clientOpIds) AND status = 'failed' AND lastError = '$SYNC_ATTEMPTS_EXHAUSTED'",
    )
    suspend fun resetExhaustedOperations(
        clientOpIds: List<String>,
        now: Instant,
    )

    @Query("DELETE FROM sync_queue WHERE id = :id AND status IN ('failed', 'conflict')")
    suspend fun deleteTerminalSurveyOperation(id: Long)

    @Query(
        "DELETE FROM local_work_order_completion WHERE workOrderId = :workOrderId " +
            "AND clientOpId = :clientOpId AND submitStatus IN ('failed', 'conflict')",
    )
    suspend fun deleteTerminalSurveyCompletion(
        workOrderId: String,
        clientOpId: String,
    )

    @Transaction
    suspend fun reopenFailedSurvey(
        workOrderId: String,
        checkedConflictId: String? = null,
    ): Boolean {
        val report = completionByWorkOrderId(workOrderId) ?: return false
        if (report.submitStatus != "failed" &&
            (report.submitStatus != "conflict" || report.clientOpId != checkedConflictId)
        ) {
            return false
        }
        val operation =
            submissionOperation(report.clientOpId, "complete_work_order")
                ?.takeIf { it.status == report.submitStatus } ?: return false
        val payload = Json.decodeFromString<CompletionSyncPayload>(operation.payloadJson)
        resetExhaustedOperations(payload.poleMediaClientOpIds.orEmpty(), Instant.now())
        payload.poleReviewClientOpIds.orEmpty().forEach { reviewId ->
            submissionOperation(reviewId, "submit_pole_photo_review")
                ?.let { deleteTerminalSurveyOperation(it.id) }
        }
        deleteTerminalSurveyOperation(operation.id)
        deleteTerminalSurveyCompletion(workOrderId, report.clientOpId)
        return true
    }

    private suspend fun failedEvidenceCompletion(workOrderId: String): SyncQueueEntity? {
        val report = completionByWorkOrderId(workOrderId)?.takeIf { it.submitStatus == "failed" } ?: return null
        return submissionOperation(report.clientOpId, "complete_work_order")?.takeIf { it.status == "failed" }
    }

    @Query(
        "UPDATE sync_queue SET status = :status, updatedAt = :now WHERE id = :id " +
            "AND status IN ('failed', 'conflict')",
    )
    suspend fun resolveTerminalOperation(
        id: Long,
        status: String,
        now: Instant,
    )

    @Query(
        "UPDATE local_pole_gps_measurement SET evidenceUploadStatus = :status " +
            "WHERE workOrderId = :workOrderId AND evidenceClientOpId = :uploadId AND source = 'device'",
    )
    suspend fun markGpsPhotoForReplacement(
        workOrderId: String,
        uploadId: String,
        status: String,
    )

    @Transaction
    suspend fun resolveEvidenceSubmission(
        workOrderId: String,
        checkedClientOpId: String,
        accept: Boolean,
        checkedOwner: String? = null,
        checkedPayloadJson: String? = null,
    ): Boolean {
        val report = completionByWorkOrderId(workOrderId) ?: return false
        if (report.clientOpId != checkedClientOpId || report.submitStatus !in setOf("failed", "conflict")) return false
        val operation = submissionOperation(checkedClientOpId, "complete_work_order") ?: return false
        if (operation.status != report.submitStatus) return false
        if (operation.ownerUserId != null && operation.ownerUserId != checkedOwner) return false
        val payload =
            try {
                Json.decodeFromString<CompletionSyncPayload>(operation.payloadJson)
            } catch (_: kotlinx.serialization.SerializationException) {
                return false
            }
        if (payload.workOrderId != workOrderId) return false
        val gps = payload.poleLocations != null
        if (gps && (
                checkedOwner == null || operation.ownerUserId != checkedOwner ||
                    checkedPayloadJson != operation.payloadJson || !payload.hasValidGpsSnapshot()
            )
        ) {
            return false
        }
        val now = Instant.now()
        if (!accept) {
            val uploads =
                payload.evidenceClientOpIds.orEmpty().mapNotNull { id ->
                    submissionOperation(id, "upload_work_order_evidence")
                }
            if (uploads.any { it.status == "syncing" || it.status == "queued" }) return false
            if (gps && uploads.any { it.ownerUserId != checkedOwner }) return false
            val conflicts = uploads.filter { it.status == "conflict" }
            if (gps && conflicts.any { evidenceByClientOpId(it.clientOpId)?.workOrderId != workOrderId }) return false
            for (upload in conflicts) {
                if (gps) markGpsPhotoForReplacement(workOrderId, upload.clientOpId, PHOTO_REPLACEMENT_REQUIRED)
                updateEvidenceUploadStatus(upload.clientOpId, "superseded")
                resolveTerminalOperation(upload.id, "superseded", now)
            }
        }
        resolveTerminalOperation(operation.id, if (accept) "done" else "superseded", now)
        updateCompletionSubmitStatus(workOrderId, if (accept) "synced" else "draft")
        return true
    }

    private suspend fun failedPhotoOperations(report: SyncQueueEntity): List<SyncQueueEntity> {
        val payload = Json.decodeFromString<CompletionSyncPayload>(report.payloadJson)
        return payload.evidenceClientOpIds.orEmpty().mapNotNull { clientOpId ->
            submissionOperation(clientOpId, "upload_work_order_evidence")?.takeIf { it.status == "failed" }
        }
    }

    @Query(
        "DELETE FROM local_work_order_evidence WHERE workOrderId = :workOrderId AND clientOpId = :clientOpId " +
            "AND uploadStatus = 'draft' AND NOT EXISTS " +
            "(SELECT 1 FROM local_work_order_completion WHERE workOrderId = :workOrderId AND submitStatus != 'draft')",
    )
    suspend fun deleteDraftEvidence(
        workOrderId: String,
        clientOpId: String,
    ): Int

    @Query("SELECT * FROM local_work_order_evidence WHERE workOrderId = :workOrderId ORDER BY capturedAt DESC LIMIT 1")
    fun observeLatestEvidence(workOrderId: String): Flow<LocalWorkOrderEvidenceEntity?>

    @Query("SELECT * FROM local_work_order_evidence WHERE clientOpId = :clientOpId LIMIT 1")
    suspend fun evidenceByClientOpId(clientOpId: String): LocalWorkOrderEvidenceEntity?

    @Query(
        "SELECT clientOpId FROM local_work_order_evidence WHERE workOrderId = :workOrderId " +
            "ORDER BY capturedAt DESC LIMIT 1",
    )
    suspend fun latestEvidenceClientOpId(workOrderId: String): String?

    @Query("UPDATE local_work_order_evidence SET uploadStatus = :status WHERE clientOpId = :clientOpId")
    suspend fun updateEvidenceUploadStatus(
        clientOpId: String,
        status: String,
    )

    @Query("DELETE FROM local_work_order_evidence WHERE clientOpId = :clientOpId")
    suspend fun deleteEvidence(clientOpId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplaceCompletion(completion: LocalWorkOrderCompletionEntity)

    @Query("SELECT * FROM local_work_order_completion WHERE workOrderId = :workOrderId LIMIT 1")
    fun observeCompletion(workOrderId: String): Flow<LocalWorkOrderCompletionEntity?>

    @Query("SELECT * FROM local_work_order_completion WHERE submitStatus != 'draft'")
    fun observeAllCompletions(): Flow<List<LocalWorkOrderCompletionEntity>>

    @Query(
        "SELECT q.lastError FROM local_work_order_completion AS c JOIN sync_queue AS q " +
            "ON q.clientOpId = c.clientOpId AND q.opType = 'complete_work_order' " +
            "WHERE c.workOrderId = :workOrderId AND q.status = 'failed' ORDER BY q.id DESC LIMIT 1",
    )
    fun observeFailedSubmissionError(workOrderId: String): Flow<String?>

    @Query("SELECT * FROM local_work_order_completion WHERE workOrderId = :workOrderId LIMIT 1")
    suspend fun completionByWorkOrderId(workOrderId: String): LocalWorkOrderCompletionEntity?

    @Query(
        "DELETE FROM local_work_order_completion WHERE workOrderId = :workOrderId " +
            "AND clientOpId = :previousClientOpId AND submitStatus = 'synced'",
    )
    suspend fun deleteSyncedCompletion(
        workOrderId: String,
        previousClientOpId: String,
    )

    @Query("UPDATE local_work_order_completion SET submitStatus = :status WHERE workOrderId = :workOrderId")
    suspend fun updateCompletionSubmitStatus(
        workOrderId: String,
        status: String,
    )
}

private fun submissionQueueRow(
    clientOpId: String,
    opType: String,
    payloadJson: String,
    now: Instant,
    dependsOnClientOpId: String?,
) = SyncQueueEntity(
    clientOpId = clientOpId,
    opType = opType,
    payloadJson = payloadJson,
    dependsOnClientOpId = dependsOnClientOpId,
    status = "queued",
    createdAt = now,
    updatedAt = now,
)

private const val EVIDENCE_WITH_UPLOAD_STATUS =
    """
    SELECT e.clientOpId, e.workOrderId, e.kind, e.filePath, e.capturedAt, e.lat, e.lng, e.poleId, e.assetKind, e.assetId,
      CASE WHEN e.uploadStatus IN ('synced', 'superseded') THEN e.uploadStatus
        ELSE COALESCE((
          SELECT CASE
            WHEN status = 'failed' AND lastError = '$SYNC_ATTEMPTS_EXHAUSTED' THEN 'retryable_error'
            WHEN status = 'failed' AND lastError = '$EVIDENCE_REPLACEMENT_REQUIRED' THEN 'replaceable_error'
            WHEN status IN ('failed', 'conflict', 'syncing') THEN status
            WHEN status = 'done' THEN 'synced'
          END FROM sync_queue WHERE clientOpId = e.clientOpId AND opType = 'upload_work_order_evidence'
          ORDER BY id DESC LIMIT 1
        ), e.uploadStatus)
      END AS uploadStatus
    FROM local_work_order_evidence e WHERE e.workOrderId = :workOrderId
    ORDER BY e.capturedAt DESC, e.clientOpId DESC
    """
