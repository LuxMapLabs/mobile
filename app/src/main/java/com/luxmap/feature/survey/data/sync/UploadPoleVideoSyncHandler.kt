package com.luxmap.feature.survey.data.sync

import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.network.errorCodeOrNull
import com.luxmap.core.sync.SyncOpHandler
import com.luxmap.core.sync.SyncOpResult
import com.luxmap.core.sync.toSyncResult
import com.luxmap.feature.survey.data.PolePhotoWithdrawal
import com.luxmap.feature.survey.data.dao.PolePhotoDao
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import retrofit2.HttpException
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.Instant
import javax.inject.Inject

class UploadPoleVideoSyncHandler
    @Inject
    constructor(
        private val api: WorkOrdersApi,
        private val dao: PolePhotoDao,
        private val withdrawal: PolePhotoWithdrawal = PolePhotoWithdrawal(api, dao),
    ) : SyncOpHandler {
        override val opType = "upload_pole_video"

        override suspend fun handle(payloadJson: String): SyncOpResult =
            withdrawal.mediaMutex.withLock {
                val payload = Json.decodeFromString<PolePhotoSyncPayload>(payloadJson)
                val photo = dao.byId(payload.photoId) ?: return@withLock SyncOpResult.Done

                val latest = dao.byPole(photo.workOrderId, photo.poleId).firstOrNull()
                if (latest != null && latest.photoId != photo.photoId) return@withLock SyncOpResult.Done
                val file = File(photo.filePath)
                if (photo.serverPhotoId == null && !file.isFile) {
                    return@withLock SyncOpResult.Failed(POLE_MEDIA_FILE_MISSING)
                }
                var serverPhotoId = photo.serverPhotoId
                try {
                    if (photo.serverPhotoId == null) {
                        val response =
                            api.uploadPoleVideo(
                                id = photo.workOrderId,
                                clientOpId = photo.photoId,
                                poleId = photo.poleId,
                                capturedAt = photo.capturedAt.toString(),
                                lat = photo.lat.toString(),
                                lng = photo.lng.toString(),
                                sha256 = sha256Of(file),
                                body = file.asRequestBody("video/mp4".toMediaType()),
                            )
                        dao.updateServerPhotoId(photo.photoId, response.photoId)
                        serverPhotoId = response.photoId
                        response.video?.let { dao.updateVideoUrl(photo.photoId, it.videoUrl) }
                        response.aiStatus?.let { aiStatus ->
                            dao.updateUploadAiResult(
                                photoId = photo.photoId,
                                aiStatus = aiStatus,
                                cvState = response.cvState,
                                confidence = response.confidence,
                                modelVersion = response.modelVersion,
                                analyzedAt = response.analyzedAt?.let { runCatching { Instant.parse(it) }.getOrNull() },
                            )
                        }
                    }
                } catch (e: HttpException) {
                    return@withLock when (e.code()) {
                        409 -> {
                            val code = e.errorCodeOrNull()
                            if (code == "POLE_PHOTO_WITHDRAWN") {
                                dao.deleteByPolePhotoId(photo.photoId)
                                SyncOpResult.Done
                            } else {
                                SyncOpResult.Conflict(code ?: "conflict")
                            }
                        }
                        400, 403, 404, 413, 415 -> SyncOpResult.Failed(e.errorCodeOrNull() ?: "HTTP ${e.code()}")
                        else -> e.toSyncResult()
                    }
                } catch (e: IOException) {
                    return@withLock e.toSyncResult()
                }
                if (dao.byPole(photo.workOrderId, photo.poleId).firstOrNull()?.let {
                        it.photoId != photo.photoId
                    } == true
                ) {
                    return@withLock SyncOpResult.Done
                }
                withdrawal.withdrawAfterUpload(photo.workOrderId, photo.poleId, checkNotNull(serverPhotoId)).also {
                    if (it == SyncOpResult.Done) file.delete()
                }
            }

        private fun sha256Of(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(8192)
                var bytesRead = input.read(buffer)
                while (bytesRead != -1) {
                    digest.update(buffer, 0, bytesRead)
                    bytesRead = input.read(buffer)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
