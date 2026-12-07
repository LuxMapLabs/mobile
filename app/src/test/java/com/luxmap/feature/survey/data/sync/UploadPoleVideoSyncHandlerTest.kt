package com.luxmap.feature.survey.data.sync

import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.network.dto.PagedResultDto
import com.luxmap.core.sync.SyncOpResult
import com.luxmap.feature.survey.data.dao.PolePhotoDao
import com.luxmap.feature.survey.data.dto.PolePhotoItemDto
import com.luxmap.feature.survey.data.dto.PolePhotoUploadResponseDto
import com.luxmap.feature.survey.data.dto.PolePhotoVideoDto
import com.luxmap.feature.survey.data.entity.LocalPolePhotoEntity
import io.mockk.coEvery
import io.mockk.coJustRun
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.File
import java.time.Instant

private fun httpException(
    code: Int,
    errorCode: String? = null,
) = HttpException(
    Response.error<Any>(
        code,
        (if (errorCode == null) "" else """{"error":{"code":"$errorCode","message":"x"}}""")
            .toResponseBody("application/json".toMediaType()),
    ),
)

private fun videoEntity(filePath: String) =
    LocalPolePhotoEntity(
        photoId = "PHOTO-1",
        workOrderId = "WO-1",
        poleId = "POLE-1",
        filePath = filePath,
        capturedAt = Instant.parse("2026-11-10T10:00:00Z"),
        lat = 10.97,
        lng = 106.49,
        mediaType = "video",
    )

private fun serverClip(photoId: String) =
    PolePhotoItemDto(
        photoId = photoId,
        workOrderId = "WO-1",
        poleId = "POLE-1",
        dataSource = "field",
        capturedAt = "2026-11-10T10:00:00Z",
        lat = 10.97,
        lng = 106.49,
        uploadedBy = "U-1",
        uploadedAt = "2026-11-10T10:00:00Z",
        aiStatus = "available",
    )

class UploadPoleVideoSyncHandlerTest {
    @Test
    fun `a successful upload returns Done`() =
        runTest {
            val tempFile = File.createTempFile("pole-video", ".mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } returns PagedResultDto(1, 100, 0, emptyList())
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns videoEntity(tempFile.absolutePath)
            coEvery {
                api.uploadPoleVideo(any(), any(), any(), any(), any(), any(), any(), any())
            } returns PolePhotoUploadResponseDto(photoId = "PPH-000002")
            coJustRun { dao.updateServerPhotoId("PHOTO-1", "PPH-000002") }
            val handler = UploadPoleVideoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Done)
            coVerify { dao.updateServerPhotoId("PHOTO-1", "PPH-000002") }
        }

    @Test
    fun `a successful upload keeps the server video address, since the local clip is deleted next`() =
        runTest {
            val tempFile = File.createTempFile("pole-video", ".mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } returns PagedResultDto(1, 100, 0, emptyList())
            val dao = mockk<PolePhotoDao>(relaxed = true)
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns videoEntity(tempFile.absolutePath)
            coEvery {
                api.uploadPoleVideo(any(), any(), any(), any(), any(), any(), any(), any())
            } returns
                PolePhotoUploadResponseDto(
                    photoId = "PPH-000002",
                    video = PolePhotoVideoDto("/api/v1/work-orders/WO-1/pole-photos/PPH-000002/video"),
                )
            val handler = UploadPoleVideoSyncHandler(api, dao)

            handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            coVerify { dao.updateVideoUrl("PHOTO-1", "/api/v1/work-orders/WO-1/pole-photos/PPH-000002/video") }
            assertFalse(tempFile.exists())
        }

    @Test
    fun `the upload response reads the video address the server sends`() {
        val body =
            """
            {"photo_id":"PPH-000002","ai_status":"available","cv_state":"on",
             "video":{"duration_ms":4000,"byte_count":10,"video_url":"/api/v1/work-orders/WO-1/pole-photos/PPH-000002/video"}}
            """.trimIndent()

        val response = Json { ignoreUnknownKeys = true }.decodeFromString<PolePhotoUploadResponseDto>(body)

        assertEquals("/api/v1/work-orders/WO-1/pole-photos/PPH-000002/video", response.video?.videoUrl)
    }

    @Test
    fun `a successful upload deletes the local clip file`() =
        runTest {
            val tempFile = File.createTempFile("pole-video", ".mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } returns PagedResultDto(1, 100, 0, emptyList())
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns videoEntity(tempFile.absolutePath)
            coEvery {
                api.uploadPoleVideo(any(), any(), any(), any(), any(), any(), any(), any())
            } returns PolePhotoUploadResponseDto(photoId = "PPH-000002")
            coJustRun { dao.updateServerPhotoId("PHOTO-1", "PPH-000002") }
            val handler = UploadPoleVideoSyncHandler(api, dao)

            handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertFalse(tempFile.exists())
        }

    @Test
    fun `a 500 that will be retried does not delete the local clip file`() =
        runTest {
            val tempFile = File.createTempFile("pole-video", ".mp4").apply { writeBytes(byteArrayOf(1)) }
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } returns PagedResultDto(1, 100, 0, emptyList())
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns videoEntity(tempFile.absolutePath)
            coEvery {
                api.uploadPoleVideo(any(), any(), any(), any(), any(), any(), any(), any())
            } throws httpException(500)
            val handler = UploadPoleVideoSyncHandler(api, dao)

            handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(tempFile.exists())
        }

    @Test
    fun `a refused withdrawal of the older clip still finishes the upload and deletes the file`() =
        runTest {
            val tempFile = File.createTempFile("pole-video", ".mp4").apply { writeBytes(byteArrayOf(1)) }
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } returns
                PagedResultDto(1, 100, 2, listOf(serverClip("PPH-OLD"), serverClip("PPH-000002")))
            coEvery { api.withdrawPolePhoto("WO-1", "PPH-OLD") } throws
                httpException(409, "POLE_PHOTO_ALREADY_DECIDED")
            coEvery {
                api.uploadPoleVideo(any(), any(), any(), any(), any(), any(), any(), any())
            } returns PolePhotoUploadResponseDto(photoId = "PPH-000002")
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns videoEntity(tempFile.absolutePath)
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coJustRun { dao.updateServerPhotoId("PHOTO-1", "PPH-000002") }
            val handler = UploadPoleVideoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Done)
            assertFalse(tempFile.exists())
        }

    @Test
    fun `a clip file gone from the device fails right away instead of retrying`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns videoEntity("gone/pole-video.mp4")
            val handler = UploadPoleVideoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertEquals(SyncOpResult.Failed(POLE_MEDIA_FILE_MISSING), result)
            coVerify(exactly = 0) {
                api.uploadPoleVideo(any(), any(), any(), any(), any(), any(), any(), any())
            }
        }

    @Test
    fun `a withdrawal that will be retried keeps the local clip file`() =
        runTest {
            val tempFile = File.createTempFile("pole-video", ".mp4").apply { writeBytes(byteArrayOf(1)) }
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } throws httpException(503)
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns
                videoEntity(tempFile.absolutePath).copy(serverPhotoId = "PPH-000002")
            val handler = UploadPoleVideoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Unavailable)
            assertTrue(tempFile.exists())
        }

    @Test
    fun `a missing local row skips withdrawn media`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } returns PagedResultDto(1, 100, 0, emptyList())
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns null
            val handler = UploadPoleVideoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Done)
        }

    @Test
    fun `a 500 maps to RetryLater`() =
        runTest {
            val tempFile = File.createTempFile("pole-video", ".mp4").apply { writeBytes(byteArrayOf(1)) }
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } returns PagedResultDto(1, 100, 0, emptyList())
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns videoEntity(tempFile.absolutePath)
            coEvery {
                api.uploadPoleVideo(any(), any(), any(), any(), any(), any(), any(), any())
            } throws httpException(500)
            val handler = UploadPoleVideoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.RetryLater)
        }

    @Test
    fun `a 409 idempotency conflict maps to Conflict, not RetryLater`() =
        runTest {
            val tempFile = File.createTempFile("pole-video", ".mp4").apply { writeBytes(byteArrayOf(1)) }
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } returns PagedResultDto(1, 100, 0, emptyList())
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns videoEntity(tempFile.absolutePath)
            coEvery {
                api.uploadPoleVideo(any(), any(), any(), any(), any(), any(), any(), any())
            } throws httpException(409, "IDEMPOTENCY_CONFLICT")
            val handler = UploadPoleVideoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Conflict)
        }

    @Test
    fun `a 400 video-too-short maps to Failed, not RetryLater`() =
        runTest {
            val tempFile = File.createTempFile("pole-video", ".mp4").apply { writeBytes(byteArrayOf(1)) }
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } returns PagedResultDto(1, 100, 0, emptyList())
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns videoEntity(tempFile.absolutePath)
            coEvery {
                api.uploadPoleVideo(any(), any(), any(), any(), any(), any(), any(), any())
            } throws httpException(400, "VIDEO_TOO_SHORT")
            val handler = UploadPoleVideoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Failed)
        }

    @Test
    fun `a 413 maps to Failed, not RetryLater`() =
        runTest {
            val tempFile = File.createTempFile("pole-video", ".mp4").apply { writeBytes(byteArrayOf(1)) }
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } returns PagedResultDto(1, 100, 0, emptyList())
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns videoEntity(tempFile.absolutePath)
            coEvery {
                api.uploadPoleVideo(any(), any(), any(), any(), any(), any(), any(), any())
            } throws httpException(413, "UPLOAD_TOO_LARGE")
            val handler = UploadPoleVideoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Failed)
        }

    @Test
    fun `an upload response with an ai result is written to room right away`() =
        runTest {
            val tempFile = File.createTempFile("pole-video", ".tmp").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } returns PagedResultDto(1, 100, 0, emptyList())
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns videoEntity(tempFile.absolutePath)
            coEvery { api.uploadPoleVideo(any(), any(), any(), any(), any(), any(), any(), any()) } returns
                PolePhotoUploadResponseDto(
                    photoId = "PPH-000002",
                    aiStatus = "available",
                    cvState = "off",
                    confidence = 0.91,
                    modelVersion = "cv-1",
                    analyzedAt = "2026-11-17T03:00:00Z",
                )
            coJustRun { dao.updateServerPhotoId("PHOTO-1", "PPH-000002") }
            coJustRun { dao.updateUploadAiResult(any(), any(), any(), any(), any(), any()) }
            val handler = UploadPoleVideoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Done)
            coVerify {
                dao.updateUploadAiResult(
                    "PHOTO-1",
                    "available",
                    "off",
                    0.91,
                    "cv-1",
                    Instant.parse("2026-11-17T03:00:00Z"),
                )
            }
        }

    @Test
    fun `a malformed analyzed_at still finishes the upload`() =
        runTest {
            val tempFile = File.createTempFile("pole", ".tmp").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } returns PagedResultDto(1, 100, 0, emptyList())
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns videoEntity(tempFile.absolutePath)
            coEvery { api.uploadPoleVideo(any(), any(), any(), any(), any(), any(), any(), any()) } returns
                PolePhotoUploadResponseDto(
                    photoId = "PPH-000002",
                    aiStatus = "available",
                    cvState = "on",
                    analyzedAt = "yesterday",
                )
            coJustRun { dao.updateServerPhotoId("PHOTO-1", "PPH-000002") }
            coJustRun { dao.updateUploadAiResult(any(), any(), any(), any(), any(), any()) }
            val handler = UploadPoleVideoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Done)
            coVerify { dao.updateUploadAiResult("PHOTO-1", "available", "on", null, null, null) }
        }
}
