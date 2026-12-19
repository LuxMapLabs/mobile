package com.luxmap.feature.workorder.data.sync

import com.luxmap.core.network.ApiErrorBody
import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.network.errorBodyOrNull
import com.luxmap.core.sync.SyncOpHandler
import com.luxmap.core.sync.SyncOpResult
import com.luxmap.core.sync.toSyncResult
import com.luxmap.feature.workorder.data.WorkOrderEvidenceRepository
import com.luxmap.feature.workorder.data.dao.WorkOrderCompletionDao
import com.luxmap.feature.workorder.data.dto.CompleteWorkOrderRequestDto
import com.luxmap.feature.workorder.data.dto.FaultOutcomeRequestDto
import com.luxmap.feature.workorder.data.dto.WorkOrderDetailDto
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.holdsReportOf
import com.luxmap.feature.workorder.polegps.data.PoleGpsRepository
import com.luxmap.feature.workorder.repairfixture.data.RepairFixtureRepository
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

class CompleteWorkOrderSyncHandler
    @Inject
    constructor(
        private val api: WorkOrdersApi,
        private val dao: WorkOrderCompletionDao,
        private val poleGpsRepository: PoleGpsRepository,
        private val evidenceRepository: WorkOrderEvidenceRepository,
        private val repairFixtures: RepairFixtureRepository,
    ) : SyncOpHandler {
        override val opType = "complete_work_order"

        override suspend fun handle(payloadJson: String): SyncOpResult {
            var payload = Json.decodeFromString<CompletionSyncPayload>(payloadJson)
            val completion =
                dao.completionByWorkOrderId(payload.workOrderId)
                    ?: return SyncOpResult.Failed("Local completion row missing")
            if (completion.submitStatus == "synced") return SyncOpResult.Done
            if (payload.poleLocations == null) {
                try {
                    payload = poleGpsRepository.legacyCompletionPayload(completion) ?: payload
                } catch (e: IllegalStateException) {
                    dao.updateCompletionSubmitStatus(payload.workOrderId, "failed")
                    return SyncOpResult.Failed(e.message ?: "Không phục hồi được báo cáo GPS. Hãy đo lại.")
                }
            }
            if (payload.poleLocations?.isEmpty() == true) {
                dao.updateCompletionSubmitStatus(payload.workOrderId, "failed")
                return SyncOpResult.Failed("Báo cáo GPS thiếu tọa độ. Hãy đo lại.")
            }
            val evidenceStates =
                payload.evidenceClientOpIds.orEmpty().associateWith {
                    dao.completionEvidenceStatus(payload.workOrderId, it)
                }
            val conflict = evidenceStates.entries.firstOrNull { it.value == "conflict" }
            if (conflict != null) {
                dao.updateCompletionSubmitStatus(payload.workOrderId, "conflict")
                return SyncOpResult.Conflict("Evidence upload conflict: ${conflict.key}")
            }
            val failed = evidenceStates.entries.firstOrNull { it.value == null || it.value == "failed" }
            if (failed != null) {
                dao.updateCompletionSubmitStatus(payload.workOrderId, "failed")
                return SyncOpResult.Failed("Evidence upload failed: ${failed.key}")
            }
            if (evidenceStates.values.any { it != "done" }) return SyncOpResult.WaitingForDependency
            // Older staged reports may still reference media from a skipped pole.
            val skippedMedia =
                if (payload.poleMediaClientOpIds.isNullOrEmpty() && payload.poleReviewClientOpIds.isNullOrEmpty()) {
                    emptySet()
                } else {
                    dao.skippedSurveyMediaIds(payload.workOrderId).toSet()
                }
            val mediaStates =
                (payload.poleMediaClientOpIds.orEmpty() - skippedMedia).associateWith {
                    dao.surveyMediaStatus(payload.workOrderId, it)
                }
            val blockedMedia = mediaStates.entries.firstOrNull { it.value == null || it.value in terminalReviewErrors }
            if (blockedMedia != null) {
                dao.updateCompletionSubmitStatus(payload.workOrderId, "failed")
                return SyncOpResult.Failed("Pole media upload failed: ${blockedMedia.key}")
            }
            if (mediaStates.values.any { it != "done" }) return SyncOpResult.WaitingForDependency
            val reviewStates =
                payload.poleReviewClientOpIds.orEmpty()
                    .filterNot { it.removeSuffix(":review") in skippedMedia }
                    .associateWith { dao.submissionOperation(it, "submit_pole_photo_review")?.status }
            val blockedReview =
                reviewStates.entries.firstOrNull { it.value == null || it.value in terminalReviewErrors }
            if (blockedReview != null) {
                dao.updateCompletionSubmitStatus(payload.workOrderId, "failed")
                return SyncOpResult.Failed("Pole review failed: ${blockedReview.key}")
            }
            if (reviewStates.values.any { it != "done" }) return SyncOpResult.WaitingForDependency
            // Lux remains optional. A reading already recorded for selected evidence must finish
            // uploading or be explicitly waived before completing the existing survey report.
            for (localId in payload.poleMediaClientOpIds.orEmpty() - skippedMedia) {
                val lux = dao.surveyLux(localId) ?: continue
                if (lux.serverLuxId != null || lux.waiverReason != null) continue
                val operation = dao.submissionOperation(lux.clientOpId, "upload_lux_reading")
                if (operation == null || operation.status in terminalReviewErrors) {
                    dao.updateCompletionSubmitStatus(payload.workOrderId, "failed")
                    return SyncOpResult.Failed("Số đo lux gửi lỗi. Hãy mở lại và kiểm tra số đo.")
                }
                return SyncOpResult.WaitingForDependency
            }
            val outcomes =
                completion.faultOutcomesJson
                    ?.let { Json.decodeFromString<List<FaultOutcome>>(it) }
                    ?.map { it.forCurrentContract() }

            return try {
                // GET also resolves an interrupted POST whose server transaction already committed.
                val remote = api.detail(payload.workOrderId)
                if (payload.poleLocations == null && remote.alreadyReceived(completion, payload)) {
                    dao.updateCompletionSubmitStatus(payload.workOrderId, "synced")
                    return SyncOpResult.Done
                }
                if (payload.poleLocations != null) {
                    if (remote.taskKind != "pole_gps_update") {
                        dao.updateCompletionSubmitStatus(payload.workOrderId, "conflict")
                        return SyncOpResult.Conflict("Loại công việc trên máy chủ đã thay đổi.")
                    }
                    val accepted = remote.woStatus in setOf("done", "verified")
                    val returned = remote.woStatus == "in_progress" && !remote.reviewNote.isNullOrBlank()
                    val mayHaveBeenSent =
                        accepted ||
                            (returned && payload.postStarted && remote.updatedAt != payload.baselineUpdatedAt)
                    if (mayHaveBeenSent && remote.holdsReportOf(completion, payload)) {
                        // A manager may have returned an accepted report while the app was interrupted.
                        // Do not undo that decision by automatically POSTing the old report again.
                        dao.updateCompletionSubmitStatus(payload.workOrderId, "synced")
                        return SyncOpResult.Done
                    }
                    if (accepted) {
                        dao.updateCompletionSubmitStatus(payload.workOrderId, "conflict")
                        return SyncOpResult.Conflict("Máy chủ đã nhận một báo cáo GPS khác. Cần đối chiếu.")
                    }
                }
                if (!payload.postStarted) {
                    payload = payload.copy(postStarted = true, baselineUpdatedAt = remote.updatedAt)
                    dao.updateCompletionPayload(completion.clientOpId, Json.encodeToString(payload))
                }
                api.complete(
                    id = payload.workOrderId,
                    body =
                        CompleteWorkOrderRequestDto(
                            reportNote = completion.reportNote,
                            materialsUsed = completion.materialsUsed,
                            faultOutcomes =
                                outcomes?.map {
                                    FaultOutcomeRequestDto(
                                        faultId = it.faultId,
                                        outcome = it.outcome,
                                        diagnosis = it.diagnosis,
                                        diagnosisNote = it.diagnosisNote?.trim()?.takeIf { note -> note.isNotEmpty() },
                                    )
                                },
                            poleLocations = payload.poleLocations,
                            performedAt = payload.performedAt,
                            fixtureChanges = payload.fixtureChanges,
                        ),
                )
                dao.updateCompletionSubmitStatus(payload.workOrderId, "synced")
                SyncOpResult.Done
            } catch (e: HttpException) {
                val error = e.errorBodyOrNull()
                when {
                    e.code() == 409 && error?.code == AFTER_EVIDENCE_REQUIRED &&
                        (payload.fixtureChanges == null || error.poleIds().isEmpty()) -> {
                        evidenceRepository.invalidate(payload.workOrderId)
                        dao.updateCompletionSubmitStatus(payload.workOrderId, "failed")
                        SyncOpResult.Failed(AFTER_EVIDENCE_REQUIRED)
                    }
                    e.code() == 409 && error?.code == POLE_EVIDENCE_REQUIRED -> {
                        poleGpsRepository.markPhotosMissingOnServer(payload.workOrderId, error.poleIds())
                        dao.updateCompletionSubmitStatus(payload.workOrderId, "failed")
                        SyncOpResult.Failed(POLE_EVIDENCE_REQUIRED)
                    }
                    e.code() == 400 && payload.performedAt != null && error?.field() == "performed_at" -> {
                        val withoutClock = payload.copy(performedAt = null)
                        dao.updateCompletionPayload(completion.clientOpId, Json.encodeToString(withoutClock))
                        SyncOpResult.RetryLater
                    }
                    payload.fixtureChanges != null && error != null && error.isFixtureReportError() -> {
                        if (error.code == FIXTURE_LABEL_REQUIRED || error.code == AFTER_EVIDENCE_REQUIRED) {
                            evidenceRepository.invalidate(payload.workOrderId)
                        }
                        val poleCode = error.field()?.let { "${error.code}:$it" } ?: error.code
                        repairFixtures.markServerErrors(payload.workOrderId, poleCode, error.poleIds())
                        dao.updateCompletionSubmitStatus(payload.workOrderId, "failed")
                        SyncOpResult.Failed(error.code)
                    }
                    e.code() == 409 && error?.code == FAULT_ADMIN_NO_RECIPIENT -> {
                        dao.updateCompletionSubmitStatus(payload.workOrderId, "failed")
                        SyncOpResult.Failed(FAULT_ADMIN_NO_RECIPIENT)
                    }
                    e.code() == 409 -> resolveConflict(payload, completion, error?.code)
                    e.code() in setOf(400, 403, 404) -> {
                        dao.updateCompletionSubmitStatus(payload.workOrderId, "failed")
                        SyncOpResult.Failed(error?.code ?: "HTTP ${e.code()}")
                    }
                    else -> e.toSyncResult()
                }
            } catch (e: IOException) {
                e.toSyncResult()
            }
        }

        // A 409 also answers a repeat of a report the server already accepted (the reply was lost, or the app
        // was killed before it recorded the result). Only call it a conflict if the server holds something else.
        private suspend fun resolveConflict(
            payload: CompletionSyncPayload,
            completion: LocalWorkOrderCompletionEntity,
            errorCode: String?,
        ): SyncOpResult {
            val workOrderId = payload.workOrderId
            val remote =
                try {
                    api.detail(workOrderId)
                } catch (e: HttpException) {
                    return e.toSyncResult()
                } catch (e: IOException) {
                    return e.toSyncResult()
                }
            if (remote.woStatus in setOf("done", "verified") && remote.holdsReportOf(completion, payload)) {
                dao.updateCompletionSubmitStatus(workOrderId, "synced")
                return SyncOpResult.Done
            }
            dao.updateCompletionSubmitStatus(workOrderId, "conflict")
            return SyncOpResult.Conflict(errorCode ?: "conflict")
        }

        private companion object {
            val terminalReviewErrors = setOf("failed", "conflict")
        }
    }

internal const val POLE_EVIDENCE_REQUIRED = "POLE_EVIDENCE_REQUIRED"

internal const val FIXTURE_LABEL_REQUIRED = "FIXTURE_LABEL_REQUIRED"

internal const val AFTER_EVIDENCE_REQUIRED = "AFTER_EVIDENCE_REQUIRED"

internal const val FAULT_ADMIN_NO_RECIPIENT = "FAULT_ADMIN_NO_RECIPIENT"

internal val FIXTURE_REPORT_ERRORS =
    setOf(
        "FIXTURE_CHANGES_REQUIRED",
        "FIXTURE_NOT_IN_SERVICE",
        "FIXTURE_ALREADY_IN_SERVICE",
        FIXTURE_LABEL_REQUIRED,
        "LAMP_CODE_TAKEN",
        "VALIDATION_FAILED",
    )

internal val REOPEN_ONLY_ERRORS = FIXTURE_REPORT_ERRORS + POLE_EVIDENCE_REQUIRED

private fun ApiErrorBody.field(): String? = ((details as? JsonObject)?.get("field") as? JsonPrimitive)?.contentOrNull

private fun ApiErrorBody.isFixtureReportError(): Boolean =
    (code in FIXTURE_REPORT_ERRORS && (code != "VALIDATION_FAILED" || poleIds().isNotEmpty())) ||
        (code == AFTER_EVIDENCE_REQUIRED && poleIds().isNotEmpty())

private fun ApiErrorBody.poleIds(): List<String> =
    ((details as? JsonObject)?.get("pole_ids") as? JsonArray)
        ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        .orEmpty()

// A manager may have returned the report after it arrived but before this device heard about it. The order
// changing since the first attempt tells that apart from an earlier round that used the same words.
private fun WorkOrderDetailDto.alreadyReceived(
    completion: LocalWorkOrderCompletionEntity,
    payload: CompletionSyncPayload,
): Boolean {
    if (!payload.postStarted || !holdsReportOf(completion, payload)) return false
    val returned = woStatus == "in_progress" && !reviewNote.isNullOrBlank()
    return woStatus in setOf("done", "verified") || (returned && updatedAt != payload.baselineUpdatedAt)
}
