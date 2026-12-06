package com.luxmap.feature.survey.data.sync

import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.network.dto.PagedResultDto
import com.luxmap.core.sync.SyncOpResult
import com.luxmap.feature.survey.data.dao.PolePhotoDao
import com.luxmap.feature.survey.data.dto.PolePhotoItemDto
import com.luxmap.feature.survey.data.dto.PolePhotoUploadResponseDto
import com.luxmap.feature.survey.data.entity.LocalPolePhotoEntity
import io.mockk.coEvery
import io.mockk.coJustRun
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.File
import java.io.IOException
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

private fun photoEntity(filePath: String) =
    LocalPolePhotoEntity(
        photoId = "PHOTO-1",
        workOrderId = "WO-1",
        poleId = "POLE-1",
        filePath = filePath,
        capturedAt = Instant.parse("2026-10-16T10:00:00Z"),
        lat = 10.97,
        lng = 106.49,
    )

class UploadPolePhotoSyncHandlerTest {
    @Test
    fun `a superseded pending photo never uploads or withdraws the newer photo`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            val old = photoEntity("missing.jpg")
            coEvery { dao.byId("PHOTO-1") } returns old
            coEvery { dao.byPole("WO-1", "POLE-1") } returns listOf(old.copy(photoId = "PHOTO-2"), old)
            val result =
                UploadPolePhotoSyncHandler(api, dao)
                    .handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))
            assertEquals(SyncOpResult.Done, result)
            coVerify(exactly = 0) { api.uploadPolePhoto(any(), any(), any(), any(), any(), any(), any()) }
            coVerify(exactly = 0) { api.withdrawPolePhoto(any(), any()) }
        }

    @Test
    fun `a successful upload returns Done`() =
        runTest {
            val tempFile = File.createTempFile("pole-photo", ".jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } returns PagedResultDto(1, 100, 0, emptyList())
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns photoEntity(tempFile.absolutePath)
            coEvery { api.uploadPolePhoto(any(), any(), any(), any(), any(), any(), any()) } returns
                PolePhotoUploadResponseDto(photoId = "PPH-000001")
            coJustRun { dao.updateServerPhotoId("PHOTO-1", "PPH-000001") }
            val handler = UploadPolePhotoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Done)
            coVerify { dao.updateServerPhotoId("PHOTO-1", "PPH-000001") }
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
            val handler = UploadPolePhotoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Done)
        }

    @Test
    fun `a 500 maps to RetryLater`() =
        runTest {
            val tempFile = File.createTempFile("pole-photo", ".jpg").apply { writeBytes(byteArrayOf(1)) }
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } returns PagedResultDto(1, 100, 0, emptyList())
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns photoEntity(tempFile.absolutePath)
            coEvery { api.uploadPolePhoto(any(), any(), any(), any(), any(), any(), any()) } throws httpException(500)
            val handler = UploadPolePhotoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.RetryLater)
        }

    @Test
    fun `a 409 idempotency conflict maps to Conflict, not RetryLater`() =
        runTest {
            val tempFile = File.createTempFile("pole-photo", ".jpg").apply { writeBytes(byteArrayOf(1)) }
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } returns PagedResultDto(1, 100, 0, emptyList())
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns photoEntity(tempFile.absolutePath)
            coEvery { api.uploadPolePhoto(any(), any(), any(), any(), any(), any(), any()) } throws
                httpException(409, "IDEMPOTENCY_CONFLICT")
            val handler = UploadPolePhotoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Conflict)
        }

    @Test
    fun `a 404 maps to Failed, not RetryLater`() =
        runTest {
            val tempFile = File.createTempFile("pole-photo", ".jpg").apply { writeBytes(byteArrayOf(1)) }
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } returns PagedResultDto(1, 100, 0, emptyList())
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns photoEntity(tempFile.absolutePath)
            coEvery { api.uploadPolePhoto(any(), any(), any(), any(), any(), any(), any()) } throws
                httpException(404, "POLE_NOT_FOUND")
            val handler = UploadPolePhotoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Failed)
        }

    @Test
    fun `an upload response with an ai result is written to room right away`() =
        runTest {
            val tempFile = File.createTempFile("pole-photo", ".tmp").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } returns PagedResultDto(1, 100, 0, emptyList())
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns photoEntity(tempFile.absolutePath)
            coEvery { api.uploadPolePhoto(any(), any(), any(), any(), any(), any(), any()) } returns
                PolePhotoUploadResponseDto(
                    photoId = "PPH-000001",
                    aiStatus = "available",
                    cvState = "off",
                    confidence = 0.91,
                    modelVersion = "cv-1",
                    analyzedAt = "2026-11-17T03:00:00Z",
                )
            coJustRun { dao.updateServerPhotoId("PHOTO-1", "PPH-000001") }
            coJustRun { dao.updateUploadAiResult(any(), any(), any(), any(), any(), any()) }
            val handler = UploadPolePhotoSyncHandler(api, dao)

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
            coEvery { dao.byId("PHOTO-1") } returns photoEntity(tempFile.absolutePath)
            coEvery { api.uploadPolePhoto(any(), any(), any(), any(), any(), any(), any()) } returns
                PolePhotoUploadResponseDto(
                    photoId = "PPH-000001",
                    aiStatus = "available",
                    cvState = "on",
                    analyzedAt = "yesterday",
                )
            coJustRun { dao.updateServerPhotoId("PHOTO-1", "PPH-000001") }
            coJustRun { dao.updateUploadAiResult(any(), any(), any(), any(), any(), any()) }
            val handler = UploadPolePhotoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Done)
            coVerify { dao.updateUploadAiResult("PHOTO-1", "available", "on", null, null, null) }
        }

    @Test
    fun `a refused withdrawal of the older photo still finishes the upload`() =
        runTest {
            val tempFile = File.createTempFile("pole-photo", ".jpg").apply { writeBytes(byteArrayOf(1)) }
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } returns
                PagedResultDto(1, 100, 2, listOf(serverItem("PPH-OLD"), serverItem("PPH-000001")))
            coEvery { api.withdrawPolePhoto("WO-1", "PPH-OLD") } throws
                httpException(409, "POLE_PHOTO_ALREADY_DECIDED")
            coEvery { api.uploadPolePhoto(any(), any(), any(), any(), any(), any(), any()) } returns
                PolePhotoUploadResponseDto(photoId = "PPH-000001")
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns photoEntity(tempFile.absolutePath)
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coJustRun { dao.updateServerPhotoId("PHOTO-1", "PPH-000001") }
            val handler = UploadPolePhotoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Done)
            coVerify { dao.updateServerPhotoId("PHOTO-1", "PPH-000001") }
        }

    @Test
    fun `a photo file gone from the device fails right away instead of retrying`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns photoEntity("gone/pole-photo.jpg")
            val handler = UploadPolePhotoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertEquals(SyncOpResult.Failed(POLE_MEDIA_FILE_MISSING), result)
            coVerify(exactly = 0) { api.uploadPolePhoto(any(), any(), any(), any(), any(), any(), any()) }
        }

    @Test
    fun `losing signal while withdrawing the older photo retries without uploading again`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            coEvery { api.listPolePhotos(any(), any(), any(), any()) } throws IOException("offline")
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byPole("WO-1", "POLE-1") } returns emptyList()
            coEvery { dao.byId("PHOTO-1") } returns
                photoEntity("missing.jpg").copy(serverPhotoId = "PPH-000001")
            val handler = UploadPolePhotoSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Unavailable)
            coVerify(exactly = 0) { api.uploadPolePhoto(any(), any(), any(), any(), any(), any(), any()) }
        }
}

private fun serverItem(photoId: String) =
    PolePhotoItemDto(
        photoId = photoId,
        workOrderId = "WO-1",
        poleId = "POLE-1",
        dataSource = "field",
        capturedAt = "2026-10-16T10:00:00Z",
        lat = 10.97,
        lng = 106.49,
        uploadedBy = "U-1",
        uploadedAt = "2026-10-16T10:00:00Z",
        aiStatus = "available",
    )
