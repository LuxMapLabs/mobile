package com.luxmap.feature.survey.data

import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.sync.SyncQueueDao
import com.luxmap.core.sync.SyncQueueManager
import com.luxmap.feature.survey.data.dao.PolePhotoDao
import com.luxmap.feature.survey.data.dto.PolePhotoItemDto
import com.luxmap.feature.survey.data.entity.LocalPolePhotoEntity
import com.luxmap.feature.survey.data.entity.LocalSurveyPoleSkipEntity
import com.luxmap.feature.survey.data.sync.PolePhotoSyncPayload
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RealPolePhotoRepository
    @Inject
    constructor(
        private val api: WorkOrdersApi,
        private val dao: PolePhotoDao,
        private val syncQueueManager: SyncQueueManager,
        private val syncQueueDao: SyncQueueDao,
        private val withdrawal: PolePhotoWithdrawal = PolePhotoWithdrawal(api, dao),
    ) : PolePhotoRepository {
        override fun observePhotos(workOrderId: String): Flow<List<LocalPolePhotoEntity>> =
            dao.observeByWorkOrder(workOrderId)

        override suspend fun acknowledgeAiComparison(
            workOrderId: String,
            localMediaId: String,
        ) = dao.acknowledgeAiComparison(workOrderId, localMediaId)

        override suspend fun confirmStatus(
            workOrderId: String,
            localMediaId: String,
            status: String,
            note: String?,
        ) {
            require(status == "on" || status == "off") { "A pole can only be confirmed as on or off" }
            dao.confirmStatus(workOrderId, localMediaId, status, note?.trim()?.takeIf { it.isNotEmpty() })
        }

        override suspend fun clearConfirmation(
            workOrderId: String,
            localMediaId: String,
        ) = dao.clearConfirmation(workOrderId, localMediaId)

        override fun observeUploadStatuses(photoIds: List<String>): Flow<Map<String, String>> =
            if (photoIds.isEmpty()) {
                flowOf(emptyMap())
            } else {
                syncQueueDao.observeStatusesFor(photoIds).map { rows -> rows.associate { it.clientOpId to it.status } }
            }

        override suspend fun capture(
            workOrderId: String,
            poleId: String,
            filePath: String,
            lat: Double,
            lng: Double,
            observation: String?,
            capturedAt: Instant?,
            fileCapturedAt: Instant?,
            locationFromDevice: Boolean,
            observedAfterAi: Boolean,
        ): LocalPolePhotoEntity {
            val entity =
                LocalPolePhotoEntity(
                    photoId = UUID.randomUUID().toString(),
                    workOrderId = workOrderId,
                    poleId = poleId,
                    filePath = filePath,
                    capturedAt = capturedAt ?: Instant.now(),
                    lat = lat,
                    lng = lng,
                    engineerObservation = observation,
                    draftFinalCvState = observation?.takeIf { it == "on" || it == "off" },
                    fileCapturedAt = fileCapturedAt,
                    locationFromDevice = locationFromDevice,
                    observedAfterAi = observedAfterAi,
                )
            stageCapture(entity, "upload_pole_photo")
            return entity
        }

        override suspend fun captureVideo(
            workOrderId: String,
            poleId: String,
            filePath: String,
            lat: Double,
            lng: Double,
            observation: String?,
            capturedAt: Instant?,
            fileCapturedAt: Instant?,
            locationFromDevice: Boolean,
            observedAfterAi: Boolean,
        ): LocalPolePhotoEntity {
            val entity =
                LocalPolePhotoEntity(
                    photoId = UUID.randomUUID().toString(),
                    workOrderId = workOrderId,
                    poleId = poleId,
                    filePath = filePath,
                    capturedAt = capturedAt ?: Instant.now(),
                    lat = lat,
                    lng = lng,
                    mediaType = "video",
                    engineerObservation = observation,
                    draftFinalCvState = observation?.takeIf { it == "on" || it == "off" },
                    fileCapturedAt = fileCapturedAt,
                    locationFromDevice = locationFromDevice,
                    observedAfterAi = observedAfterAi,
                )
            stageCapture(entity, "upload_pole_video")
            return entity
        }

        private suspend fun stageCapture(
            entity: LocalPolePhotoEntity,
            opType: String,
        ) {
            val operation =
                syncQueueManager.queuedOperation(
                    opType = opType,
                    payloadJson = json.encodeToString(PolePhotoSyncPayload(entity.photoId)),
                    clientOpId = entity.photoId,
                    dependsOnClientOpId = syncQueueManager.pendingStartOf(entity.workOrderId),
                )
            dao.stageCapture(entity, operation)
            try {
                syncQueueManager.triggerSync()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The periodic worker can send the persisted upload if immediate scheduling fails.
            }
        }

        override suspend fun saveDraftReview(
            serverPhotoId: String,
            finalCvState: String,
            reviewNote: String?,
        ) {
            val localPhotoId = dao.byServerPhotoId(serverPhotoId)?.photoId ?: return
            dao.updateDraftReview(localPhotoId, finalCvState, reviewNote)
        }

        override suspend fun enqueuePendingReviews(workOrderId: String): Int {
            val pending = dao.latestUnskippedDrafts(workOrderId)
            pending.forEach { photo ->
                syncQueueManager.enqueue(
                    opType = "submit_pole_photo_review",
                    payloadJson = json.encodeToString(PolePhotoSyncPayload(photo.photoId)),
                    clientOpId = "${photo.photoId}:review",
                    // An observation picked at capture time can be staged before the photo has
                    // uploaded; the review needs the server photo id, so wait for that upload.
                    dependsOnClientOpId = photo.photoId.takeIf { photo.serverPhotoId == null },
                )
            }
            return pending.size
        }

        override fun observeSkips(workOrderId: String): Flow<List<LocalSurveyPoleSkipEntity>> =
            dao.observeSkips(workOrderId)

        override suspend fun skipPole(
            workOrderId: String,
            poleId: String,
            reason: String,
        ) {
            val dropped =
                dao.skipAndDropRejectedMedia(LocalSurveyPoleSkipEntity(workOrderId, poleId, reason, Instant.now()))
            dropped.forEach { File(it.filePath).delete() }
        }

        override suspend fun fetchResult(
            workOrderId: String,
            serverPhotoId: String,
        ): Result<LocalPolePhotoEntity> =
            runCatching {
                val item = api.polePhotoDetail(workOrderId, serverPhotoId)
                val localPhotoId =
                    dao.byServerPhotoId(serverPhotoId)?.photoId
                        ?: error("Local pole photo row missing for server photo $serverPhotoId")
                persist(localPhotoId, item)
                dao.byId(localPhotoId) ?: error("Local pole photo row missing after AI result update")
            }

        override suspend fun cachedResult(serverPhotoId: String): LocalPolePhotoEntity? =
            dao.byServerPhotoId(serverPhotoId)

        override suspend fun withdrawResult(
            workOrderId: String,
            serverPhotoId: String,
        ) = withdrawal.mediaMutex.withLock {
            val photo = checkNotNull(dao.byServerPhotoId(serverPhotoId))
            check(photo.workOrderId == workOrderId)
            withdrawal.withdrawPole(workOrderId, photo.poleId, serverPhotoId)
        }

        // Writes a server PolePhotoItemDto (from either the GET detail or PATCH review response -
        // both return the same full item shape) into Room.
        private suspend fun persist(
            localPhotoId: String,
            item: PolePhotoItemDto,
        ) {
            dao.updateAiResult(
                photoId = localPhotoId,
                aiStatus = item.aiStatus,
                cvState = item.cvState,
                confidence = item.confidence,
                modelVersion = item.modelVersion,
                analyzedAt = item.analyzedAt?.let(Instant::parse),
                finalCvState = item.finalCvState,
                reviewNote = item.reviewNote,
                reviewedBy = item.reviewedBy,
                reviewedAt = item.reviewedAt?.let(Instant::parse),
                decision = item.decision,
                decisionNote = item.decisionNote,
                decidedBy = item.decidedBy,
                decidedAt = item.decidedAt?.let(Instant::parse),
                videoUrl = item.video?.videoUrl,
            )
        }

        private companion object {
            val json = Json { ignoreUnknownKeys = true }
        }
    }
