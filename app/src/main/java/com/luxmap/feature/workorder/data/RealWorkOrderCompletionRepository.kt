package com.luxmap.feature.workorder.data

import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.security.TokenStore
import com.luxmap.core.sync.SyncQueueDao
import com.luxmap.core.sync.SyncQueueManager
import com.luxmap.feature.workorder.data.dao.WorkOrderCompletionDao
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import com.luxmap.feature.workorder.data.sync.CompletionSyncPayload
import com.luxmap.feature.workorder.data.sync.EvidenceSyncPayload
import com.luxmap.feature.workorder.data.sync.FaultOutcome
import com.luxmap.feature.workorder.polegps.data.PoleGpsRepository
import com.luxmap.feature.workorder.repairfixture.data.RepairFixtureRepository
import com.luxmap.feature.workorder.repairfixture.data.toRequestDto
import com.luxmap.feature.workorder.repairfixture.data.withLabelFallback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RealWorkOrderCompletionRepository
    @Inject
    constructor(
        private val dao: WorkOrderCompletionDao,
        private val syncQueueManager: SyncQueueManager,
        private val syncQueueDao: SyncQueueDao,
        private val poleGpsRepository: PoleGpsRepository,
        private val workOrdersApi: WorkOrdersApi,
        private val evidenceRepository: WorkOrderEvidenceRepository,
        private val tokenStore: TokenStore,
        private val repairFixtureRepository: RepairFixtureRepository,
    ) : WorkOrderCompletionRepository {
        override fun observeEvidence(workOrderId: String): Flow<LocalWorkOrderEvidenceEntity?> =
            dao.observeLatestEvidence(workOrderId)

        override fun observeEvidenceList(workOrderId: String): Flow<List<LocalWorkOrderEvidenceEntity>> =
            dao.observeEvidenceList(workOrderId)

        override fun observeCompletion(workOrderId: String): Flow<LocalWorkOrderCompletionEntity?> =
            dao.observeCompletion(workOrderId)

        override fun observeSubmissionError(workOrderId: String): Flow<String?> =
            dao.observeFailedSubmissionError(workOrderId)

        override fun observeIsSyncing(workOrderId: String): Flow<Boolean> = dao.observeIsSyncing(workOrderId)

        override suspend fun captureEvidence(
            workOrderId: String,
            kind: EvidenceKind,
            clientOpId: String,
            filePath: String,
            lat: Double,
            lng: Double,
            capturedAt: Instant,
            poleId: String?,
            assetKind: String?,
            assetId: String?,
        ) {
            dao.insertDraftEvidence(
                LocalWorkOrderEvidenceEntity(
                    clientOpId = clientOpId,
                    workOrderId = workOrderId,
                    kind = kind.wireValue,
                    filePath = filePath,
                    capturedAt = capturedAt,
                    lat = lat,
                    lng = lng,
                    uploadStatus = "draft",
                    poleId = poleId,
                    assetKind = assetKind,
                    assetId = assetId,
                ),
            )
        }

        override suspend fun removeDraftEvidence(
            workOrderId: String,
            clientOpId: String,
        ) {
            val evidence = dao.evidenceByClientOpId(clientOpId) ?: return
            if (dao.deleteDraftEvidence(workOrderId, clientOpId) == 1) {
                File(evidence.filePath).delete()
            }
        }

        override suspend fun prepareEvidenceRework(
            workOrderId: String,
            previousClientOpId: String,
        ) {
            dao.deleteSyncedCompletion(workOrderId, previousClientOpId)
        }

        override suspend fun releaseReturnedCompletions(workOrderIds: Collection<String>) {
            for (workOrderId in workOrderIds) {
                val completion =
                    dao.completionByWorkOrderId(workOrderId)?.takeIf { it.submitStatus == "synced" } ?: continue
                val remote =
                    try {
                        workOrdersApi.detail(workOrderId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: IOException) {
                        continue
                    } catch (_: HttpException) {
                        continue
                    } catch (_: SerializationException) {
                        continue
                    }
                if (remote.woStatus == "in_progress" && !remote.reviewNote.isNullOrBlank()) {
                    dao.deleteSyncedCompletion(workOrderId, completion.clientOpId)
                }
            }
        }

        override suspend fun retryEvidenceSubmission(workOrderId: String): Boolean {
            if (!dao.retryEvidenceSubmission(workOrderId)) return false
            syncQueueManager.triggerSync()
            return true
        }

        override suspend fun syncNow() {
            syncQueueManager.triggerSync()
        }

        override suspend fun reconcileEvidenceSubmission(workOrderId: String): EvidenceReconciliation {
            val session = tokenStore.identitySessionId() ?: return EvidenceReconciliation.Unavailable
            val owner = tokenStore.cachedUserId() ?: return EvidenceReconciliation.Unavailable
            val completion = dao.completionByWorkOrderId(workOrderId) ?: return EvidenceReconciliation.Unavailable
            val ownedOperation =
                dao.submissionOperation(completion.clientOpId, "complete_work_order")
                    ?: return EvidenceReconciliation.Unavailable
            if (ownedOperation.ownerUserId != null && ownedOperation.ownerUserId != owner) {
                return EvidenceReconciliation.Unavailable
            }
            if (completion.submitStatus !in setOf("failed", "conflict") ||
                ownedOperation.status != completion.submitStatus
            ) {
                return EvidenceReconciliation.Unavailable
            }
            val payload =
                decodeReconciliationPayload(ownedOperation.payloadJson)
                    ?.takeIf { it.workOrderId == workOrderId } ?: return EvidenceReconciliation.Unavailable
            val remote =
                try {
                    workOrdersApi.detail(workOrderId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: HttpException) {
                    return if (e.code() == 403 || e.code() == 404) {
                        EvidenceReconciliation.Blocked(
                            "Bạn không còn quyền truy cập lệnh này. Bản lưu vẫn ở trên máy.",
                        )
                    } else {
                        EvidenceReconciliation.Unavailable
                    }
                } catch (_: IOException) {
                    return EvidenceReconciliation.Unavailable
                }
            if (tokenStore.identitySessionId() != session || tokenStore.cachedUserId() != owner) {
                throw CancellationException("Session changed")
            }
            val gps = remote.taskKind == "pole_gps_update"
            if (remote.workOrderId != workOrderId ||
                remote.taskKind !in setOf("inspection", "repair", "pole_gps_update", "maintenance") ||
                (!gps && payload.poleLocations != null)
            ) {
                return EvidenceReconciliation.Blocked("Loại công việc trên máy chủ đã thay đổi.")
            }
            if (gps && (ownedOperation.ownerUserId != owner || !payload.hasValidGpsSnapshot())) {
                return EvidenceReconciliation.Blocked("Không xác định được bản nộp GPS để đối chiếu.")
            }
            val accepted =
                remote.woStatus in setOf("done", "verified") ||
                    (
                        gps && payload.postStarted && remote.woStatus == "in_progress" &&
                            !remote.reviewNote.isNullOrBlank() && remote.updatedAt != payload.baselineUpdatedAt
                    )
            if (accepted && remote.holdsReportOf(completion, payload)) {
                return if (dao.resolveEvidenceSubmission(
                        workOrderId,
                        completion.clientOpId,
                        accept = true,
                        checkedOwner = owner,
                        checkedPayloadJson = ownedOperation.payloadJson.takeIf { gps },
                    )
                ) {
                    EvidenceReconciliation.Accepted
                } else {
                    EvidenceReconciliation.Unavailable
                }
            }
            if (remote.woStatus != "in_progress" || "complete" !in remote.allowedActions) {
                return EvidenceReconciliation.Blocked(
                    "Lệnh trên máy chủ chưa cho phép nộp lại. Hãy đối chiếu bản lưu với Quản lý.",
                    remote.toWorkOrderDetail(),
                )
            }
            val uploads =
                payload.evidenceClientOpIds.orEmpty().mapNotNull {
                    dao.submissionOperation(it, "upload_work_order_evidence")
                }
            if (gps && uploads.any { it.ownerUserId != owner }) {
                return EvidenceReconciliation.Blocked("Ảnh trong bản nộp GPS không thuộc tài khoản đang đăng nhập.")
            }
            if (uploads.any { it.status == "queued" || it.status == "syncing" }) {
                return EvidenceReconciliation.Blocked("Ảnh đang chờ đồng bộ. Hãy chờ rồi tải lại để đối chiếu.")
            }
            val conflictedUploads = uploads.filter { it.status == "conflict" }
            return if (conflictedUploads.isNotEmpty()) {
                val poles =
                    if (gps) {
                        conflictedUploads.mapNotNull { upload ->
                            dao.evidenceByClientOpId(
                                upload.clientOpId,
                            )?.takeIf { it.workOrderId == workOrderId }?.poleId
                        }.toSet()
                    } else {
                        emptySet()
                    }
                EvidenceReconciliation.NeedsPhotoReplacement(completion.clientOpId, poles)
            } else {
                EvidenceReconciliation.CanReopen(completion.clientOpId)
            }
        }

        override suspend fun reopenConflictedEvidenceSubmission(
            workOrderId: String,
            checkedClientOpId: String,
        ): Boolean {
            val session = tokenStore.identitySessionId() ?: return false
            val owner = tokenStore.cachedUserId() ?: return false
            val operation = dao.submissionOperation(checkedClientOpId, "complete_work_order") ?: return false
            val payload = decodeReconciliationPayload(operation.payloadJson) ?: return false
            val latest = reconcileEvidenceSubmission(workOrderId)
            if (tokenStore.identitySessionId() != session || tokenStore.cachedUserId() != owner) return false
            val currentId =
                when (latest) {
                    is EvidenceReconciliation.CanReopen -> latest.clientOpId
                    is EvidenceReconciliation.NeedsPhotoReplacement -> latest.clientOpId
                    else -> return false
                }
            if (currentId != checkedClientOpId) return false
            return dao.resolveEvidenceSubmission(
                workOrderId,
                checkedClientOpId,
                accept = false,
                checkedOwner = owner,
                checkedPayloadJson = operation.payloadJson.takeIf { payload.poleLocations != null },
            )
        }

        private fun decodeReconciliationPayload(raw: String): CompletionSyncPayload? =
            try {
                json.decodeFromString<CompletionSyncPayload>(raw)
            } catch (_: kotlinx.serialization.SerializationException) {
                null
            }

        override suspend fun reopenFailedSurvey(workOrderId: String): Boolean {
            val completion = dao.completionByWorkOrderId(workOrderId) ?: return false
            val checkedConflictId =
                if (completion.submitStatus == "conflict") {
                    val remote = workOrdersApi.detail(workOrderId)
                    if (remote.taskKind != "survey" || remote.woStatus != "in_progress" ||
                        "complete" !in remote.allowedActions
                    ) {
                        return false
                    }
                    completion.clientOpId
                } else {
                    null
                }
            if (!dao.reopenFailedSurvey(workOrderId, checkedConflictId)) return false
            syncQueueManager.triggerSync()
            return true
        }

        override suspend fun reopenEvidenceSubmission(workOrderId: String): Boolean {
            if (poleGpsRepository.reopenFailedCompletion(workOrderId)) return true
            val discardedFiles = dao.reopenEvidenceSubmission(workOrderId) ?: return false
            discardedFiles.forEach { File(it).delete() }
            return true
        }

        @OptIn(ExperimentalCoroutinesApi::class)
        override fun observeCompletionSyncStates(): Flow<Map<String, CompletionSyncState>> =
            dao.observeAllCompletions().flatMapLatest { completions ->
                val unsynced = completions.filter { it.submitStatus != "synced" }
                if (unsynced.isEmpty()) {
                    flowOf(emptyMap())
                } else {
                    syncQueueDao.observeStatusesFor(unsynced.map { it.clientOpId }).map { ops ->
                        val statusByOp = ops.associate { it.clientOpId to it.status }
                        unsynced.associate { it.workOrderId to completionSyncState(statusByOp[it.clientOpId]) }
                    }
                }
            }

        private fun completionSyncState(opStatus: String?): CompletionSyncState =
            when (opStatus) {
                "failed" -> CompletionSyncState.FAILED
                "conflict" -> CompletionSyncState.CONFLICT
                else -> CompletionSyncState.PENDING
            }

        override suspend fun captureAfterEvidence(
            workOrderId: String,
            clientOpId: String,
            filePath: String,
            lat: Double,
            lng: Double,
            capturedAt: Instant,
        ) {
            dao.insertEvidence(
                LocalWorkOrderEvidenceEntity(
                    clientOpId = clientOpId,
                    workOrderId = workOrderId,
                    kind = "after",
                    filePath = filePath,
                    capturedAt = capturedAt,
                    lat = lat,
                    lng = lng,
                    uploadStatus = "pending",
                ),
            )
            syncQueueManager.enqueue(
                opType = "upload_work_order_evidence",
                payloadJson = json.encodeToString(EvidenceSyncPayload(clientOpId)),
                clientOpId = clientOpId,
                dependsOnClientOpId = syncQueueManager.pendingStartOf(workOrderId),
            )
        }

        override suspend fun submitCompletion(
            workOrderId: String,
            taskKind: String,
            reportNote: String,
            materialsUsed: String?,
            faultOutcomes: List<FaultOutcome>?,
        ) {
            val clientOpId = UUID.randomUUID().toString()
            val completion =
                LocalWorkOrderCompletionEntity(
                    workOrderId = workOrderId,
                    reportNote = reportNote,
                    materialsUsed = materialsUsed,
                    faultOutcomesJson = faultOutcomes?.let { json.encodeToString(it) },
                    clientOpId = clientOpId,
                    submitStatus = "pending",
                )
            if (taskKind == "pole_gps_update") {
                poleGpsRepository.stageCompletion(completion)
                return
            }
            val evidenceKind =
                when (taskKind) {
                    "repair" -> EvidenceKind.AFTER
                    "inspection", "maintenance" -> EvidenceKind.OBSERVATION
                    else -> null
                }
            if (evidenceKind != null) {
                val hasServerAfterEvidence =
                    taskKind == "repair" && evidenceRepository.cached(workOrderId).any { it.kind == "after" }
                val performedAt = if (taskKind == "maintenance" || taskKind == "repair") nowMillis() else null
                val declarations =
                    if (taskKind == "repair") repairFixtureRepository.declarations(workOrderId) else emptyList()
                val labelledPoleIds =
                    if (declarations.any { it.action.installsFixture }) {
                        dao.evidenceForCompletion(workOrderId, EvidenceKind.FIXTURE_LABEL.wireValue)
                            .mapNotNull { it.poleId }
                            .toSet() +
                            evidenceRepository.cached(workOrderId)
                                .filter { it.kind == EvidenceKind.FIXTURE_LABEL.wireValue }
                                .mapNotNull { it.poleId }
                    } else {
                        emptySet()
                    }
                val staged =
                    dao.stageEvidenceCompletion(
                        completion,
                        evidenceKind.wireValue,
                        hasServerAfterEvidence,
                        performedAt,
                        declarations
                            .map { it.withLabelFallback(it.poleId in labelledPoleIds).toRequestDto() }
                            .ifEmpty { null },
                        declarations.filter { it.action.installsFixture }.map { it.poleId }.toSet(),
                    )
                if (staged) {
                    if (declarations.isNotEmpty()) repairFixtureRepository.markSubmitted(workOrderId)
                    syncQueueManager.triggerSync()
                }
                return
            }
            val reviewIds = if (taskKind == "survey") dao.pendingLatestPoleReviewIds(workOrderId) else null
            val mediaIds = if (taskKind == "survey") dao.latestPoleMediaIds(workOrderId) else null
            val payload =
                CompletionSyncPayload(
                    workOrderId,
                    poleReviewClientOpIds = reviewIds,
                    poleMediaClientOpIds = mediaIds,
                )
            if (dao.stageCompletion(completion, payload)) syncQueueManager.triggerSync()
        }

        override suspend fun retakeEvidence(workOrderId: String) {
            val clientOpId = dao.latestEvidenceClientOpId(workOrderId) ?: return
            val evidence = dao.evidenceByClientOpId(clientOpId) ?: return
            if (evidence.uploadStatus == "pending") {
                File(evidence.filePath).delete()
                dao.deleteEvidence(clientOpId)
            }
        }

        private fun nowMillis() = Instant.now().truncatedTo(ChronoUnit.MILLIS).toString()

        private companion object {
            val json = Json { ignoreUnknownKeys = true }
        }
    }
