package com.luxmap.feature.survey.data.sync

import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.sync.SyncOpResult
import com.luxmap.feature.survey.data.dao.PolePhotoDao
import com.luxmap.feature.survey.data.dto.PolePhotoItemDto
import com.luxmap.feature.survey.data.dto.PolePhotoReviewRequestDto
import com.luxmap.feature.survey.data.entity.LocalPolePhotoEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.time.Instant

private const val CONFIRMED_NOTE = "Kỹ sư đã xem lại ảnh và chốt trạng thái ở bước kiểm tra trước khi gửi."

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

private fun draftPhoto(
    serverPhotoId: String? = "PPH-000001",
    draftFinalCvState: String? = "off",
    draftReviewNote: String? = "Thấy đèn tắt khi kiểm tra",
) = LocalPolePhotoEntity(
    photoId = "PHOTO-1",
    workOrderId = "WO-1",
    poleId = "POLE-1",
    filePath = "/data/photo.jpg",
    capturedAt = Instant.parse("2026-10-16T10:00:00Z"),
    lat = 10.97,
    lng = 106.49,
    serverPhotoId = serverPhotoId,
    cvState = "on",
    draftFinalCvState = draftFinalCvState,
    draftReviewNote = draftReviewNote,
)

private fun reviewedItemDto() =
    PolePhotoItemDto(
        photoId = "PPH-000001",
        workOrderId = "WO-1",
        poleId = "POLE-1",
        dataSource = "pole_photo",
        capturedAt = "2026-10-16T10:00:00Z",
        lat = 10.97,
        lng = 106.49,
        uploadedBy = "U-1",
        uploadedAt = "2026-10-16T10:00:05Z",
        aiStatus = "available",
        cvState = "on",
        confidence = 0.92,
        modelVersion = "cv-v1",
        artifactVersion = "art-v1",
        analyzedAt = "2026-10-16T10:00:10Z",
        finalCvState = "off",
        reviewNote = "Thấy đèn tắt khi kiểm tra",
        reviewedBy = "U-2",
        reviewedAt = "2026-11-10T08:00:00Z",
    )

class SubmitPolePhotoReviewSyncHandlerTest {
    @Test
    fun `a successful send writes the confirmed fields and clears the draft`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>(relaxed = true)
            coEvery { dao.byId("PHOTO-1") } returns draftPhoto()
            coEvery {
                api.reviewPolePhoto(
                    "WO-1",
                    "PPH-000001",
                    PolePhotoReviewRequestDto(finalCvState = "off", reviewNote = "Thấy đèn tắt khi kiểm tra"),
                )
            } returns reviewedItemDto()
            val handler = SubmitPolePhotoReviewSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Done)
            coVerify {
                dao.updateAiResult(
                    photoId = "PHOTO-1",
                    aiStatus = "available",
                    cvState = "on",
                    confidence = 0.92,
                    modelVersion = "cv-v1",
                    analyzedAt = Instant.parse("2026-10-16T10:00:10Z"),
                    finalCvState = "off",
                    reviewNote = "Thấy đèn tắt khi kiểm tra",
                    reviewedBy = "U-2",
                    reviewedAt = Instant.parse("2026-11-10T08:00:00Z"),
                    decision = null,
                    decisionNote = null,
                    decidedBy = null,
                    decidedAt = null,
                )
            }
            coVerify { dao.updateDraftReview("PHOTO-1", null, null) }
        }

    @Test
    fun `a missing local row skips withdrawn media`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byId("PHOTO-1") } returns null
            val handler = SubmitPolePhotoReviewSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Done)
        }

    @Test
    fun `a row with no serverPhotoId returns Failed`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byId("PHOTO-1") } returns draftPhoto(serverPhotoId = null)
            val handler = SubmitPolePhotoReviewSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Failed)
        }

    @Test
    fun `a row with no draft returns Done, not Failed`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byId("PHOTO-1") } returns draftPhoto(draftFinalCvState = null)
            val handler = SubmitPolePhotoReviewSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Done)
        }

    @Test
    fun `a 409 already-decided error maps to Failed, not RetryLater`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byId("PHOTO-1") } returns draftPhoto()
            coEvery { api.reviewPolePhoto(any(), any(), any()) } throws
                httpException(409, "POLE_PHOTO_ALREADY_DECIDED")
            val handler = SubmitPolePhotoReviewSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Failed)
        }

    @Test
    fun `a 500 maps to RetryLater`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>()
            coEvery { dao.byId("PHOTO-1") } returns draftPhoto()
            coEvery { api.reviewPolePhoto(any(), any(), any()) } throws httpException(500)
            val handler = SubmitPolePhotoReviewSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.RetryLater)
        }

    @Test
    fun `a label picked at the pole that differs from the AI is sent with an explaining note`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>(relaxed = true)
            coEvery { dao.byId("PHOTO-1") } returns
                draftPhoto(draftReviewNote = null).copy(engineerObservation = "off")
            coEvery { api.reviewPolePhoto(any(), any(), any()) } returns reviewedItemDto()
            val handler = SubmitPolePhotoReviewSyncHandler(api, dao)

            val result = handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            assertTrue(result is SyncOpResult.Done)
            coVerify {
                api.reviewPolePhoto(
                    "WO-1",
                    "PPH-000001",
                    PolePhotoReviewRequestDto(
                        finalCvState = "off",
                        reviewNote = "Kỹ sư quan sát trực tiếp tại cột, chọn trước khi có kết quả AI.",
                    ),
                )
            }
        }

    private suspend fun sentNote(photo: LocalPolePhotoEntity): String? {
        val api = mockk<WorkOrdersApi>()
        val dao = mockk<PolePhotoDao>(relaxed = true)
        val sent = slot<PolePhotoReviewRequestDto>()
        coEvery { dao.byId("PHOTO-1") } returns photo
        coEvery { api.reviewPolePhoto(any(), any(), capture(sent)) } returns reviewedItemDto()

        SubmitPolePhotoReviewSyncHandler(api, dao).handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

        return sent.captured.reviewNote
    }

    @Test
    fun `a status confirmed on the check screen that differs from the AI explains itself`() =
        runTest {
            val photo =
                draftPhoto(draftFinalCvState = "off", draftReviewNote = null)
                    .copy(engineerObservation = "off", aiComparisonAcknowledged = true)

            assertEquals(CONFIRMED_NOTE, sentNote(photo))
        }

    @Test
    fun `a confirmed status keeps the generated note in front of what the engineer typed`() =
        runTest {
            val photo =
                draftPhoto(draftFinalCvState = "off", draftReviewNote = "  Cột bị cây che  ")
                    .copy(engineerObservation = "on", aiComparisonAcknowledged = true)

            assertEquals("$CONFIRMED_NOTE Cột bị cây che", sentNote(photo))
        }

    @Test
    fun `a settled unsure pole the AI never read still carries the required note`() =
        runTest {
            val photo =
                draftPhoto(draftFinalCvState = "on", draftReviewNote = null)
                    .copy(engineerObservation = "unsure", cvState = null, aiComparisonAcknowledged = true)

            assertEquals(CONFIRMED_NOTE, sentNote(photo))
        }

    @Test
    fun `a confirmed status that agrees with the AI needs no note`() =
        runTest {
            val photo =
                draftPhoto(draftFinalCvState = "on", draftReviewNote = null)
                    .copy(engineerObservation = "off", aiComparisonAcknowledged = true)

            assertNull(sentNote(photo))
        }

    @Test
    fun `a label picked at the pole that matches the AI is sent without a note`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<PolePhotoDao>(relaxed = true)
            coEvery { dao.byId("PHOTO-1") } returns
                draftPhoto(draftFinalCvState = "on", draftReviewNote = null).copy(engineerObservation = "on")
            coEvery { api.reviewPolePhoto(any(), any(), any()) } returns reviewedItemDto()
            val handler = SubmitPolePhotoReviewSyncHandler(api, dao)

            handler.handle(Json.encodeToString(PolePhotoSyncPayload("PHOTO-1")))

            coVerify {
                api.reviewPolePhoto(
                    "WO-1",
                    "PPH-000001",
                    PolePhotoReviewRequestDto(finalCvState = "on", reviewNote = null),
                )
            }
        }
}
