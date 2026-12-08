package com.luxmap.feature.workorder.polegps.data

import androidx.room.withTransaction
import com.luxmap.core.common.poleDisplayCode
import com.luxmap.core.database.AppDatabase
import com.luxmap.core.network.AssetsApi
import com.luxmap.core.sync.SyncQueueEntity
import com.luxmap.core.sync.SyncQueueManager
import com.luxmap.feature.survey.data.dao.PoleListCacheDao
import com.luxmap.feature.survey.data.toDomain
import com.luxmap.feature.workorder.data.WorkOrderEvidenceRepository
import com.luxmap.feature.workorder.data.dao.WorkOrderCompletionDao
import com.luxmap.feature.workorder.data.dto.PoleLocationRequestDto
import com.luxmap.feature.workorder.data.dto.WorkOrderDetailDto
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import com.luxmap.feature.workorder.data.reportedPoleLocations
import com.luxmap.feature.workorder.data.sync.CompletionSyncPayload
import com.luxmap.feature.workorder.data.sync.EvidenceSyncPayload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class MeasurementSource { DEVICE, SERVER }

enum class AttachmentStatus { PENDING, DOWNLOADING, READY, FAILED }

data class PoleMeasurement(
    val poleId: String,
    // Null only for a lamp-only report read back from the server (PG-24).
    val lat: Double?,
    val lng: Double?,
    val accuracyM: Double?,
    val capturedAt: Instant,
    val source: MeasurementSource,
    val photoFilePath: String? = null,
    val corridor: CorridorCheck = CorridorCheck.Unknown,
    val photoMissingOnServer: Boolean = false,
    val observedLampState: ObservedLampState? = null,
    val hasNewPhoto: Boolean = false,
    val evidenceClientOpId: String? = null,
    val photoReplacementRequired: Boolean = false,
    // PG-24: the engineer kept the pole's stored position; lat and lng are then only where the photo was taken.
    val keepPosition: Boolean = false,
)

data class PoleGpsAttachment(
    val attachmentId: String,
    val fileName: String,
    val byteCount: Long,
    val status: AttachmentStatus,
    val localPath: String?,
)

data class PoleReference(
    val poleId: String,
    val position: Int?,
    val lat: Double?,
    val lng: Double?,
    val identification: com.luxmap.feature.survey.data.PoleListItem? = null,
    val acceptsLampState: Boolean = false,
    // PG-24: the pole had a position when the order was created, so the engineer may keep it and report the lamp state only.
    val mayKeepPosition: Boolean = false,
) {
    val displayCode: String get() = identification?.displayCode ?: poleId
}

// PG-24: a pole that had a position keeps it only when the engineer chose so and gave a lamp state; otherwise the
// position measured is sent, shown and checked as a move.
fun PoleMeasurement.keepsPosition(gpsOptional: Boolean): Boolean =
    gpsOptional && keepPosition && observedLampState != null

private fun LocalPoleGpsMeasurementEntity.toDomain(geomWkt: String?) =
    PoleMeasurement(
        poleId = poleId,
        lat = lat,
        lng = lng,
        accuracyM = accuracyM,
        capturedAt = capturedAt,
        source = if (source == MeasurementSourceColumn.DEVICE) MeasurementSource.DEVICE else MeasurementSource.SERVER,
        photoFilePath = photoFilePath,
        corridor = if (lat != null && lng != null) corridorCheck(geomWkt, lat, lng) else CorridorCheck.Unknown,
        photoMissingOnServer = evidenceUploadStatus == PHOTO_MISSING_ON_SERVER,
        observedLampState = ObservedLampState.fromWire(observedLampState),
        hasNewPhoto = evidenceUploadStatus == "pending",
        evidenceClientOpId = evidenceClientOpId,
        photoReplacementRequired = evidenceUploadStatus == PHOTO_REPLACEMENT_REQUIRED,
        keepPosition = keepPosition,
    )

private fun LocalWorkOrderAttachmentEntity.toDomain() =
    PoleGpsAttachment(
        attachmentId = attachmentId,
        fileName = fileName,
        byteCount = byteCount,
        status =
            when (status) {
                AttachmentStatusColumn.READY -> AttachmentStatus.READY
                AttachmentStatusColumn.DOWNLOADING -> AttachmentStatus.DOWNLOADING
                AttachmentStatusColumn.FAILED -> AttachmentStatus.FAILED
                else -> AttachmentStatus.PENDING
            },
        localPath = localPath,
    )

@Singleton
class PoleGpsRepository
    @Inject
    constructor(
        private val database: AppDatabase,
        private val dao: PoleGpsDao,
        private val downloader: AttachmentDownloader,
        private val scheduler: AttachmentDownloadScheduler,
        private val detailSync: PoleGpsDetailSync,
        private val poleCache: PoleListCacheDao,
        private val completionDao: WorkOrderCompletionDao,
        private val syncQueueManager: SyncQueueManager,
        private val assetsApi: AssetsApi,
        private val evidenceRepository: WorkOrderEvidenceRepository,
    ) {
        fun observeMeasurements(workOrderId: String): Flow<List<PoleMeasurement>> =
            combine(dao.observeMeasurements(workOrderId), dao.observeRoute(workOrderId)) { rows, route ->
                rows.map { it.toDomain(route?.geomWkt) }
            }

        suspend fun allMeasurements(workOrderId: String): List<PoleMeasurement> {
            val geomWkt = dao.route(workOrderId)?.geomWkt
            return dao.measurements(workOrderId).map { it.toDomain(geomWkt) }
        }

        suspend fun refreshRoute(workOrderId: String) {
            val segmentId = detailSync.cached(workOrderId)?.segmentId ?: return
            val segment =
                try {
                    assetsApi.segment(segmentId)
                } catch (_: IOException) {
                    return
                } catch (_: HttpException) {
                    return
                } catch (_: SerializationException) {
                    return
                }
            dao.upsertRoute(LocalPoleGpsRouteEntity(workOrderId, segmentId, segment.geomWkt, Instant.now()))
        }

        suspend fun routeGeometry(workOrderId: String): String? = dao.route(workOrderId)?.geomWkt

        suspend fun saveCapturedPhoto(
            workOrderId: String,
            poleId: String,
            filePath: String,
            lat: Double,
            lng: Double,
            accuracyM: Double?,
            capturedAt: Instant,
            observedLampState: ObservedLampState? = null,
            keepPosition: Boolean = false,
        ) {
            dao.upsertDeviceMeasurement(
                LocalPoleGpsMeasurementEntity(
                    workOrderId = workOrderId,
                    poleId = poleId,
                    lat = lat,
                    lng = lng,
                    accuracyM = accuracyM,
                    capturedAt = capturedAt,
                    source = MeasurementSourceColumn.DEVICE,
                    photoFilePath = filePath,
                    evidenceUploadStatus = "pending",
                    observedLampState = observedLampState?.wire,
                    keepPosition = keepPosition,
                ),
            )
        }

        suspend fun stageCompletion(completion: LocalWorkOrderCompletionEntity): Boolean {
            val serverObservationPoleIds = cachedObservationPoleIds(completion.workOrderId)
            val staged =
                database.withTransaction {
                    val previous = completionDao.completionByWorkOrderId(completion.workOrderId)
                    if (previous != null && previous.submitStatus != "draft") return@withTransaction false
                    val payload =
                        snapshotCompletion(
                            completion.workOrderId,
                            serverObservationPoleIds,
                            resetRetryableUploads = previous?.submitStatus == "draft",
                        )
                    completionDao.insertOrReplaceCompletion(completion)
                    completionDao.insertSubmissionQueueRows(
                        listOf(
                            queueRow(
                                completion.clientOpId,
                                "complete_work_order",
                                Json.encodeToString(payload),
                                completionDao.startDependency(completion.workOrderId),
                            ),
                        ),
                    )
                    true
                }
            if (staged) syncQueueManager.triggerSync()
            return staged
        }

        suspend fun reopenFailedCompletion(workOrderId: String): Boolean {
            if (detailSync.cached(workOrderId)?.taskKind != "pole_gps_update") return false
            return database.withTransaction {
                val completion =
                    completionDao.completionByWorkOrderId(workOrderId)
                        ?.takeIf { it.submitStatus == "failed" } ?: return@withTransaction false
                val operation =
                    completionDao.submissionOperation(completion.clientOpId, "complete_work_order")
                        ?.takeIf { it.status == "failed" } ?: return@withTransaction false
                // Keep all measurements and photos: the engineer decides which pole needs to be retaken.
                completionDao.deleteFailedOperation(operation.id)
                completionDao.updateCompletionSubmitStatus(workOrderId, "draft")
                true
            }
        }

        // Old GPS submissions did not carry a snapshot or photo dependencies. Upgrade them durably before sending.
        suspend fun legacyCompletionPayload(completion: LocalWorkOrderCompletionEntity): CompletionSyncPayload? {
            val order = detailSync.cached(completion.workOrderId) ?: return null
            if (order.taskKind != "pole_gps_update") return null
            val serverObservationPoleIds = cachedObservationPoleIds(completion.workOrderId)
            return database.withTransaction {
                val payload = snapshotCompletion(completion.workOrderId, serverObservationPoleIds)
                completionDao.updateCompletionPayload(completion.clientOpId, Json.encodeToString(payload))
                payload
            }
        }

        private suspend fun cachedObservationPoleIds(workOrderId: String): Set<String>? =
            evidenceRepository.cachedSnapshot(workOrderId)?.observationPoleIds()

        private suspend fun snapshotCompletion(
            workOrderId: String,
            serverObservationPoleIds: Set<String>?,
            resetRetryableUploads: Boolean = false,
        ): CompletionSyncPayload {
            val order = checkNotNull(detailSync.cached(workOrderId)) { "Chưa có chi tiết lệnh GPS trên máy." }
            check(order.taskKind == "pole_gps_update")
            val measurements = dao.measurements(workOrderId).filter { it.poleId in order.poleIds }
            check(measurements.any { it.source == MeasurementSourceColumn.DEVICE }) {
                "Cần đo ít nhất một cột trước khi nộp báo cáo."
            }
            val codes =
                poleCache.byWorkOrder(
                    workOrderId,
                ).associate { it.poleId to poleDisplayCode(it.poleId, it.externalRef) }

            fun code(poleId: String) = codes[poleId] ?: poleId
            val locations =
                measurements.map {
                    order.locationRequest(
                        it.poleId,
                        it.lat,
                        it.lng,
                        it.accuracyM,
                        it.capturedAt,
                        it.observedLampState,
                        it.keepPosition,
                    )
                }
            locations.forEach { location ->
                val lat = location.lat
                val lng = location.lng
                check(
                    (lat == null && lng == null && location.observedLampState != null) ||
                        (
                            lat != null && lat.isFinite() && lat in -90.0..90.0 &&
                                lng != null && lng.isFinite() && lng in -180.0..180.0 &&
                                location.accuracyM.let { it == null || (it.isFinite() && it >= 0) }
                        ),
                ) { "Tọa độ cột không hợp lệ. Hãy đo lại." }
            }
            val evidence = completionDao.evidenceWithUploadStatus(workOrderId).filter { it.kind == "observation" }
            val previousLocations = order.reportedPoleLocations().associateBy { it.poleId }
            val uploadMeasurements =
                measurements.map { it.toDomain(null) }.filter { measurement ->
                    val prior = previousLocations[measurement.poleId]
                    when (measurement.photoStatus(prior, serverObservationPoleIds, evidence)) {
                        PolePhotoStatus.MISSING ->
                            error("Thiếu ảnh cho cột ${code(measurement.poleId)}. Hãy chụp và đo lại.")
                        PolePhotoStatus.UNVERIFIED ->
                            error(
                                "Chưa xác minh được ảnh cột ${code(measurement.poleId)}. Hãy kết nối mạng để kiểm tra.",
                            )
                        PolePhotoStatus.NEW_MEASUREMENT -> true
                        PolePhotoStatus.RETAINED -> false
                    }
                }
            val operations = mutableListOf<SyncQueueEntity>()
            val start = completionDao.startDependency(workOrderId)
            val ids =
                uploadMeasurements.map { measurement ->
                    val matching = measurement.matchingPhoto(evidence)
                    val photo =
                        matching ?: run {
                            val path = measurement.photoFilePath
                            check(path != null && java.io.File(path).isFile) {
                                "Thiếu ảnh cho cột ${measurement.poleId}. Hãy chụp và đo lại."
                            }
                            LocalWorkOrderEvidenceEntity(
                                clientOpId = UUID.randomUUID().toString(),
                                workOrderId = workOrderId,
                                kind = "observation",
                                filePath = path,
                                capturedAt = measurement.capturedAt,
                                lat = checkNotNull(measurement.lat) { "Thiếu toạ độ ảnh cột. Hãy chụp lại." },
                                lng = checkNotNull(measurement.lng) { "Thiếu toạ độ ảnh cột. Hãy chụp lại." },
                                uploadStatus = "pending",
                                poleId = measurement.poleId,
                            ).also { completionDao.insertEvidence(it) }
                        }
                    if (resetRetryableUploads) completionDao.resetRetryablePhoto(photo.clientOpId, Instant.now())
                    if (completionDao.completionEvidenceStatus(workOrderId, photo.clientOpId) == null) {
                        check(java.io.File(photo.filePath).isFile) { "Ảnh đã mất. Hãy chụp và đo lại cột." }
                        operations +=
                            queueRow(
                                photo.clientOpId,
                                "upload_work_order_evidence",
                                Json.encodeToString(EvidenceSyncPayload(photo.clientOpId)),
                                start,
                            )
                    }
                    dao.linkEvidence(workOrderId, measurement.poleId, photo.clientOpId)
                    photo.clientOpId
                }
            completionDao.insertSubmissionQueueRows(operations)
            return CompletionSyncPayload(
                workOrderId,
                evidenceClientOpIds = ids,
                poleLocations = locations,
            )
        }

        suspend fun markPhotosMissingOnServer(
            workOrderId: String,
            poleIds: List<String>,
        ) {
            poleIds.forEach { dao.updateEvidenceUploadStatus(workOrderId, it, PHOTO_MISSING_ON_SERVER) }
            evidenceRepository.invalidate(workOrderId)
            try {
                val observationPoleIds = evidenceRepository.refreshFromServer(workOrderId).observationPoleIds()
                confirmRetainedPhotos(workOrderId, observationPoleIds)
            } catch (_: IOException) {
                // The rejecting response already identified the poles that need attention.
            } catch (_: HttpException) {
            } catch (_: SerializationException) {
            }
        }

        // Only call after a complete server response. A cached observation can predate a rejection.
        internal suspend fun confirmRetainedPhotos(
            workOrderId: String,
            observationPoleIds: Set<String>,
        ) {
            if (observationPoleIds.isEmpty()) return
            database.withTransaction {
                val order = detailSync.cached(workOrderId) ?: return@withTransaction
                val prior = order.reportedPoleLocations().associateBy { it.poleId }
                val evidence = completionDao.evidenceWithUploadStatus(workOrderId)
                val confirmed =
                    dao.measurements(workOrderId).filter {
                        it.poleId in observationPoleIds && it.evidenceUploadStatus == PHOTO_MISSING_ON_SERVER &&
                            it.toDomain(null).isRetained(prior[it.poleId], evidence)
                    }.map { it.poleId }
                if (confirmed.isNotEmpty()) dao.clearMissingPhotos(workOrderId, confirmed)
            }
        }

        fun observeAttachments(workOrderId: String): Flow<List<PoleGpsAttachment>> =
            dao.observeAttachments(workOrderId).map { rows -> rows.map { it.toDomain() } }

        suspend fun attachment(
            workOrderId: String,
            attachmentId: String,
        ): PoleGpsAttachment? = dao.attachments(workOrderId).firstOrNull { it.attachmentId == attachmentId }?.toDomain()

        suspend fun retryAttachment(
            workOrderId: String,
            attachmentId: String,
        ) {
            downloader.retry(workOrderId, attachmentId)
            scheduler.schedule(workOrderId)
        }

        suspend fun poleReference(
            workOrderId: String,
            poleId: String,
        ): PoleReference? = poleReferences(workOrderId).firstOrNull { it.poleId == poleId }

        suspend fun poleReferences(workOrderId: String): List<PoleReference> {
            val order = detailSync.cached(workOrderId) ?: return emptyList()
            val rows = poleCache.byWorkOrder(workOrderId).associateBy { it.poleId }
            return order.poleIds.map { poleId ->
                val row = rows[poleId]
                PoleReference(
                    poleId,
                    row?.position,
                    row?.lat,
                    row?.lng,
                    identification = row?.toDomain(),
                    acceptsLampState = poleId in order.lampStatePoleIds,
                    mayKeepPosition = poleId in order.gpsOptionalPoleIds,
                )
            }
        }

        suspend fun completionPoleLocations(workOrderId: String): List<PoleLocationRequestDto>? {
            val order = detailSync.cached(workOrderId) ?: return null
            val now = Instant.now()
            return allMeasurements(workOrderId)
                .filter { it.poleId in order.poleIds }
                .map {
                    val capturedAt = if (it.capturedAt.isAfter(now)) now else it.capturedAt
                    order.locationRequest(
                        poleId = it.poleId,
                        lat = it.lat,
                        lng = it.lng,
                        accuracyM = it.accuracyM,
                        capturedAt = capturedAt,
                        observedLampState = it.observedLampState?.wire,
                        keepPosition = it.keepPosition,
                    )
                }
        }
    }

private fun WorkOrderDetailDto.lampLabelFor(
    poleId: String,
    state: ObservedLampState?,
): String? = state?.wire?.takeIf { poleId in lampStatePoleIds }

// PG-24: a pole that had a position is reported with its lamp state only when the engineer kept that position. Otherwise
// it is reported with the position measured, which moves it.
private fun WorkOrderDetailDto.locationRequest(
    poleId: String,
    lat: Double?,
    lng: Double?,
    accuracyM: Double?,
    capturedAt: Instant,
    observedLampState: String?,
    keepPosition: Boolean,
): PoleLocationRequestDto {
    val label = lampLabelFor(poleId, ObservedLampState.fromWire(observedLampState))
    return if (keepPosition && poleId in gpsOptionalPoleIds && label != null) {
        PoleLocationRequestDto(poleId, null, null, null, capturedAt.toString(), label)
    } else {
        PoleLocationRequestDto(poleId, lat, lng, accuracyM, capturedAt.toString(), label)
    }
}

private fun queueRow(
    clientOpId: String,
    opType: String,
    payload: String,
    dependsOnClientOpId: String?,
): SyncQueueEntity {
    val now = Instant.now()
    return SyncQueueEntity(
        clientOpId = clientOpId,
        opType = opType,
        payloadJson = payload,
        dependsOnClientOpId = dependsOnClientOpId,
        status = "queued",
        createdAt = now,
        updatedAt = now,
    )
}
