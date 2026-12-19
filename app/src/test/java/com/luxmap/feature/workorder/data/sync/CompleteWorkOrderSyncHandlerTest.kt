package com.luxmap.feature.workorder.data.sync

import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.sync.SyncOpResult
import com.luxmap.feature.workorder.data.WorkOrderEvidenceRepository
import com.luxmap.feature.workorder.data.dao.WorkOrderCompletionDao
import com.luxmap.feature.workorder.data.dto.CompleteWorkOrderRequestDto
import com.luxmap.feature.workorder.data.dto.FixtureChangeRequestDto
import com.luxmap.feature.workorder.data.dto.PoleLocationRequestDto
import com.luxmap.feature.workorder.data.dto.WorkOrderDetailDto
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.polegps.data.PoleGpsRepository
import com.luxmap.feature.workorder.repairfixture.data.RepairFixtureRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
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
import java.io.IOException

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

private fun completion(workOrderId: String = "WO-1") =
    LocalWorkOrderCompletionEntity(
        workOrderId = workOrderId,
        reportNote = "Đã thay bóng đèn",
        materialsUsed = null,
        faultOutcomesJson = null,
        clientOpId = "COMP-1",
        submitStatus = "pending",
    )

private fun detailDto(workOrderId: String = "WO-1") =
    WorkOrderDetailDto(
        workOrderId = workOrderId,
        title = "t",
        taskKind = "repair",
        woStatus = "done",
        dueDate = null,
        scheduledDate = null,
        note = null,
        allowedActions = emptyList(),
        faults = emptyList(),
    )

private fun inProgress(
    updatedAt: String? = "2026-12-01T10:00:00Z",
    reviewNote: String? = null,
    reportNote: String? = null,
) = detailDto().copy(
    woStatus = "in_progress",
    updatedAt = updatedAt,
    reviewNote = reviewNote,
    reportNote = reportNote,
)

private fun orderApi() = mockk<WorkOrdersApi> { coEvery { detail("WO-1") } returns inProgress() }

class CompleteWorkOrderSyncHandlerTest {
    @Test
    fun `survey waits for its recorded lux before posting completion`() =
        runTest {
            val api = orderApi()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            coEvery { dao.surveyMediaStatus("WO-1", "PH-1") } returns "done"
            coEvery { dao.surveyLux("PH-1") } returns
                com.luxmap.feature.survey.data.entity.LocalLuxReadingEntity(
                    clientOpId = "L-1", workOrderId = "WO-1", poleId = "P-1",
                    photoId = "PH-1", measuredAt = java.time.Instant.EPOCH,
                    luxValue = 10.0, meterModel = "ESP32C3_LUX", dataSource = "field",
                    createdAt = java.time.Instant.EPOCH,
                )
            coEvery { dao.submissionOperation("L-1", "upload_lux_reading") } returns
                mockk { every { status } returns "queued" }
            val payload =
                CompletionSyncPayload(
                    "WO-1",
                    poleMediaClientOpIds = listOf("PH-1"),
                )
            val result =
                CompleteWorkOrderSyncHandler(api, dao, legacyGps(), mockk(relaxed = true), mockk(relaxed = true))
                    .handle(Json.encodeToString(payload))
            assertEquals(SyncOpResult.WaitingForDependency, result)
            coVerify(exactly = 0) { api.complete(any(), any()) }
        }

    @Test
    fun `survey completion waits for the latest pole review to sync`() =
        runTest {
            val api = orderApi()
            val dao = mockk<WorkOrderCompletionDao>()
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            coEvery { dao.skippedSurveyMediaIds("WO-1") } returns emptyList()
            coEvery { dao.submissionOperation("PH-1:review", "submit_pole_photo_review") } returns
                mockk { every { status } returns "queued" }
            val payload = CompletionSyncPayload("WO-1", poleReviewClientOpIds = listOf("PH-1:review"))

            val result =
                CompleteWorkOrderSyncHandler(
                    api,
                    dao,
                    legacyGps(),
                    evidenceRepository = mockk(relaxed = true),
                    repairFixtures = mockk(relaxed = true),
                ).handle(Json.encodeToString(payload))

            assertEquals(SyncOpResult.WaitingForDependency, result)
            coVerify(exactly = 0) { api.complete(any(), any()) }
        }

    @Test
    fun `survey completion waits for a pole photo that is still uploading`() =
        runTest {
            val api = orderApi()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            coEvery { dao.surveyMediaStatus("WO-1", "PH-UNSURE") } returns "queued"
            val payload = CompletionSyncPayload("WO-1", poleMediaClientOpIds = listOf("PH-UNSURE"))

            val result =
                CompleteWorkOrderSyncHandler(
                    api,
                    dao,
                    legacyGps(),
                    evidenceRepository = mockk(relaxed = true),
                    repairFixtures = mockk(relaxed = true),
                ).handle(Json.encodeToString(payload))

            assertEquals(SyncOpResult.WaitingForDependency, result)
            coVerify(exactly = 0) { api.complete(any(), any()) }
        }

    @Test
    fun `survey completion fails when the photo has no queued upload or server id`() =
        runTest {
            val api = orderApi()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            coEvery { dao.surveyMediaStatus("WO-1", "PH-ORPHAN") } returns null
            coEvery { api.complete("WO-1", any()) } returns detailDto()
            val payload = CompletionSyncPayload("WO-1", poleMediaClientOpIds = listOf("PH-ORPHAN"))

            val result =
                CompleteWorkOrderSyncHandler(
                    api,
                    dao,
                    legacyGps(),
                    evidenceRepository = mockk(relaxed = true),
                    repairFixtures = mockk(relaxed = true),
                ).handle(Json.encodeToString(payload))

            assertTrue(result is SyncOpResult.Failed)
            coVerify { dao.updateCompletionSubmitStatus("WO-1", "failed") }
            coVerify(exactly = 0) { api.complete(any(), any()) }
        }

    @Test
    fun `an older survey payload ignores upload and review failures for skipped poles`() =
        runTest {
            val api = orderApi()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            coEvery { dao.skippedSurveyMediaIds("WO-1") } returns listOf("PH-SKIPPED")
            coEvery { api.complete("WO-1", any()) } returns detailDto()
            val payload =
                CompletionSyncPayload(
                    "WO-1",
                    poleMediaClientOpIds = listOf("PH-SKIPPED"),
                    poleReviewClientOpIds = listOf("PH-SKIPPED:review"),
                )

            val result =
                CompleteWorkOrderSyncHandler(
                    api,
                    dao,
                    legacyGps(),
                    evidenceRepository = mockk(relaxed = true),
                    repairFixtures = mockk(relaxed = true),
                ).handle(Json.encodeToString(payload))

            assertEquals(SyncOpResult.Done, result)
            coVerify(exactly = 0) { dao.surveyMediaStatus(any(), any()) }
            coVerify(exactly = 0) { dao.submissionOperation(any(), any()) }
        }

    @Test
    fun `maintenance completion sends the finish time and no fault or pole fields`() =
        runTest {
            val api = orderApi()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            val body = slot<CompleteWorkOrderRequestDto>()
            coEvery { api.complete("WO-1", capture(body)) } returns detailDto()
            val payload = CompletionSyncPayload("WO-1", emptyList(), performedAt = "2026-12-10T02:30:00.123Z")

            val result =
                CompleteWorkOrderSyncHandler(
                    api,
                    dao,
                    legacyGps(),
                    evidenceRepository = mockk(relaxed = true),
                    repairFixtures = mockk(relaxed = true),
                )
                    .handle(Json.encodeToString(payload))

            assertEquals(SyncOpResult.Done, result)
            assertEquals("2026-12-10T02:30:00.123Z", body.captured.performedAt)
            val sent = Json.encodeToString(body.captured)
            assertTrue(sent.contains("\"performed_at\""))
            assertTrue(!sent.contains("fault_outcomes") && !sent.contains("pole_locations"))
        }

    @Test
    fun `completion waits for the older photo when the newer photo has already synced`() =
        runTest {
            val api = orderApi()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val handler =
                CompleteWorkOrderSyncHandler(
                    api,
                    dao,
                    legacyGps(),
                    evidenceRepository = mockk(relaxed = true),
                    repairFixtures = mockk(relaxed = true),
                )
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            coEvery { dao.completionEvidenceStatus("WO-1", "older") } returns "queued"
            coEvery { dao.completionEvidenceStatus("WO-1", "newer") } returns "done"
            coEvery { api.complete("WO-1", any()) } returns detailDto()
            val payload = Json.encodeToString(CompletionSyncPayload("WO-1", listOf("older", "newer")))

            assertEquals(SyncOpResult.WaitingForDependency, handler.handle(payload))
            coVerify(exactly = 0) { api.complete(any(), any()) }

            coEvery { dao.completionEvidenceStatus("WO-1", "older") } returns "done"
            assertEquals(SyncOpResult.Done, handler.handle(payload))
            coVerify(exactly = 1) { api.complete("WO-1", any()) }
        }

    @Test
    fun `a failed photo blocks completion and records failure on the report`() =
        runTest {
            val api = orderApi()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val handler =
                CompleteWorkOrderSyncHandler(
                    api,
                    dao,
                    legacyGps(),
                    evidenceRepository = mockk(relaxed = true),
                    repairFixtures = mockk(relaxed = true),
                )
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            coEvery { dao.completionEvidenceStatus("WO-1", "waiting") } returns "queued"
            coEvery { dao.completionEvidenceStatus("WO-1", "broken") } returns "failed"
            val payload = Json.encodeToString(CompletionSyncPayload("WO-1", listOf("waiting", "broken")))

            assertTrue(handler.handle(payload) is SyncOpResult.Failed)
            coVerify { dao.updateCompletionSubmitStatus("WO-1", "failed") }
            coVerify(exactly = 0) { api.complete(any(), any()) }
        }

    @Test
    fun `a successful complete marks the local completion row synced and returns Done`() =
        runTest {
            val api = orderApi()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val poleGpsRepository = legacyGps()
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            coEvery { api.complete("WO-1", any()) } returns detailDto()
            val handler =
                CompleteWorkOrderSyncHandler(
                    api,
                    dao,
                    poleGpsRepository,
                    evidenceRepository = mockk(relaxed = true),
                    repairFixtures = mockk(relaxed = true),
                )

            val result = handler.handle(Json.encodeToString(CompletionSyncPayload("WO-1")))

            assertTrue(result is SyncOpResult.Done)
            coVerify { dao.updateCompletionSubmitStatus("WO-1", "synced") }
        }

    @Test
    fun `409 AFTER_EVIDENCE_REQUIRED invalidates cached metadata and requests a new photo`() =
        runTest {
            val api = orderApi()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val evidence = mockk<com.luxmap.feature.workorder.data.WorkOrderEvidenceRepository>(relaxed = true)
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            coEvery { api.complete("WO-1", any()) } throws httpException(409, "AFTER_EVIDENCE_REQUIRED")
            val handler = CompleteWorkOrderSyncHandler(api, dao, legacyGps(), evidence, mockk(relaxed = true))

            val result = handler.handle(Json.encodeToString(CompletionSyncPayload("WO-1")))

            assertEquals(SyncOpResult.Failed("AFTER_EVIDENCE_REQUIRED"), result)
            coVerify { evidence.invalidate("WO-1") }
            coVerify { dao.updateCompletionSubmitStatus("WO-1", "failed") }
        }

    @Test
    fun `a 409 with a different code is a real state Conflict, not RetryLater`() =
        runTest {
            val api = orderApi()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val poleGpsRepository = legacyGps()
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            coEvery { api.complete("WO-1", any()) } throws httpException(409, "ALREADY_COMPLETED")
            coEvery { api.detail("WO-1") } returns detailDto().copy(woStatus = "verified", reportNote = "Nội dung khác")
            val handler =
                CompleteWorkOrderSyncHandler(
                    api,
                    dao,
                    poleGpsRepository,
                    evidenceRepository = mockk(relaxed = true),
                    repairFixtures = mockk(relaxed = true),
                )

            val result = handler.handle(Json.encodeToString(CompletionSyncPayload("WO-1")))

            assertTrue(result is SyncOpResult.Conflict)
        }

    @Test
    fun `a 409 for a report the server already holds is treated as sent`() =
        runTest {
            val api = orderApi()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val poleGpsRepository = legacyGps()
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            coEvery { api.complete("WO-1", any()) } throws httpException(409, "INVALID_TRANSITION")
            coEvery { api.detail("WO-1") } returns detailDto().copy(reportNote = " Đã thay bóng đèn ")
            val handler =
                CompleteWorkOrderSyncHandler(
                    api,
                    dao,
                    poleGpsRepository,
                    evidenceRepository = mockk(relaxed = true),
                    repairFixtures = mockk(relaxed = true),
                )

            val result = handler.handle(Json.encodeToString(CompletionSyncPayload("WO-1")))

            assertTrue(result is SyncOpResult.Done)
            coVerify { dao.updateCompletionSubmitStatus("WO-1", "synced") }
        }

    @Test
    fun `a 409 is retried when the order cannot be read back to check`() =
        runTest {
            val api = orderApi()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val poleGpsRepository = legacyGps()
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            coEvery { api.complete("WO-1", any()) } throws httpException(409, "INVALID_TRANSITION")
            coEvery { api.detail("WO-1") } throws IOException("offline")
            val handler =
                CompleteWorkOrderSyncHandler(
                    api,
                    dao,
                    poleGpsRepository,
                    evidenceRepository = mockk(relaxed = true),
                    repairFixtures = mockk(relaxed = true),
                )

            val result = handler.handle(Json.encodeToString(CompletionSyncPayload("WO-1")))

            assertTrue(result is SyncOpResult.Unavailable)
            coVerify(exactly = 0) { dao.updateCompletionSubmitStatus("WO-1", "conflict") }
        }

    @Test
    fun `a 401, 429 or 503 is unavailable and a 403 fails visibly`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            val payload = Json.encodeToString(CompletionSyncPayload("WO-1"))
            for (code in listOf(401, 429, 503)) {
                val api = orderApi()
                coEvery { api.complete("WO-1", any()) } throws httpException(code)
                assertEquals(
                    SyncOpResult.Unavailable,
                    CompleteWorkOrderSyncHandler(
                        api,
                        dao,
                        legacyGps(),
                        evidenceRepository = mockk(relaxed = true),
                        repairFixtures = mockk(relaxed = true),
                    ).handle(payload),
                )
            }
            coVerify(exactly = 0) { dao.updateCompletionSubmitStatus(any(), any()) }

            val api = orderApi()
            coEvery { api.complete("WO-1", any()) } throws httpException(403, "FORBIDDEN")
            val result =
                CompleteWorkOrderSyncHandler(
                    api,
                    dao,
                    legacyGps(),
                    evidenceRepository = mockk(relaxed = true),
                    repairFixtures = mockk(relaxed = true),
                ).handle(payload)
            assertEquals(SyncOpResult.Failed("FORBIDDEN"), result)
            coVerify { dao.updateCompletionSubmitStatus("WO-1", "failed") }
        }

    private suspend fun resume(
        remote: WorkOrderDetailDto,
        payload: CompletionSyncPayload,
        dao: WorkOrderCompletionDao = mockk(relaxed = true),
    ): Pair<SyncOpResult, Int> {
        val api = mockk<WorkOrdersApi>()
        var posts = 0
        coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
        coEvery { api.detail("WO-1") } returns remote
        coEvery { api.complete("WO-1", any()) } answers {
            posts++
            remote
        }
        val result =
            CompleteWorkOrderSyncHandler(
                api,
                dao,
                legacyGps(),
                evidenceRepository = mockk(relaxed = true),
                repairFixtures = mockk(relaxed = true),
            ).handle(Json.encodeToString(payload))
        return result to posts
    }

    private val sentBefore =
        CompletionSyncPayload("WO-1", postStarted = true, baselineUpdatedAt = "2026-12-01T10:00:00Z")

    @Test
    fun `a report the manager returned while its reply was lost is not submitted over that decision`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val returned = inProgress("2026-12-01T10:05:00Z", "làm lại", "Đã thay bóng đèn")

            assertEquals(SyncOpResult.Done to 0, resume(returned, sentBefore, dao))
            coVerify { dao.updateCompletionSubmitStatus("WO-1", "synced") }
        }

    @Test
    fun `the same report text in a later round is still sent when the earlier attempt never arrived`() =
        runTest {
            val stillReturned = inProgress("2026-12-01T10:00:00Z", "làm lại", "Đã thay bóng đèn")

            assertEquals(SyncOpResult.Done to 1, resume(stillReturned, sentBefore))
        }

    @Test
    fun `a new report after a return is sent`() =
        runTest {
            val returned = inProgress("2026-12-01T10:05:00Z", "làm lại", "Báo cáo cũ")

            assertEquals(SyncOpResult.Done to 1, resume(returned, sentBefore))
            assertEquals(SyncOpResult.Done to 1, resume(returned, CompletionSyncPayload("WO-1")))
        }

    @Test
    fun `an accepted report is recognised without sending it again`() =
        runTest {
            assertEquals(
                SyncOpResult.Done to 0,
                resume(detailDto().copy(reportNote = "Đã thay bóng đèn"), sentBefore),
            )
        }

    @Test
    fun `the first attempt durably records where the order stood before it is posted`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val api = orderApi()
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            coEvery { api.complete("WO-1", any()) } returns detailDto()

            CompleteWorkOrderSyncHandler(
                api,
                dao,
                legacyGps(),
                evidenceRepository = mockk(relaxed = true),
                repairFixtures = mockk(relaxed = true),
            )
                .handle(Json.encodeToString(CompletionSyncPayload("WO-1")))

            coVerifyOrder {
                dao.updateCompletionPayload("COMP-1", Json.encodeToString(sentBefore))
                api.complete("WO-1", any())
            }
        }

    @Test
    fun `a 400 maps to Failed`() =
        runTest {
            val api = orderApi()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val poleGpsRepository = legacyGps()
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            coEvery { api.complete("WO-1", any()) } throws httpException(400, "VALIDATION_FAILED")
            val handler =
                CompleteWorkOrderSyncHandler(
                    api,
                    dao,
                    poleGpsRepository,
                    evidenceRepository = mockk(relaxed = true),
                    repairFixtures = mockk(relaxed = true),
                )

            val result = handler.handle(Json.encodeToString(CompletionSyncPayload("WO-1")))

            assertTrue(result is SyncOpResult.Failed)
        }

    @Test
    fun `a pole_gps_update order sends every local measurement as pole_locations`() =
        runTest {
            val api = orderApi()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val poleGpsRepository = legacyGps()
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            val locations = listOf(PoleLocationRequestDto("P-1", 10.0, 106.0, 3.0, "2026-11-13T02:00:00Z"))
            coEvery { poleGpsRepository.legacyCompletionPayload(any()) } returns
                CompletionSyncPayload("WO-1", evidenceClientOpIds = listOf("GPS-PHOTO"), poleLocations = locations)
            coEvery { dao.completionEvidenceStatus("WO-1", "GPS-PHOTO") } returns "done"
            coEvery { api.detail("WO-1") } returns
                detailDto().copy(taskKind = "pole_gps_update", woStatus = "in_progress")
            val body = slot<CompleteWorkOrderRequestDto>()
            coEvery { api.complete("WO-1", capture(body)) } returns detailDto()
            val handler =
                CompleteWorkOrderSyncHandler(
                    api,
                    dao,
                    poleGpsRepository,
                    evidenceRepository = mockk(relaxed = true),
                    repairFixtures = mockk(relaxed = true),
                )

            handler.handle(Json.encodeToString(CompletionSyncPayload("WO-1")))

            assertEquals(locations, body.captured.poleLocations)
        }

    @Test
    fun `a returned gps report that keeps every pole from the last round is still sent`() =
        runTest {
            val api = orderApi()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            coEvery { api.detail("WO-1") } returns
                detailDto().copy(taskKind = "pole_gps_update", woStatus = "in_progress", reviewNote = "Sửa ghi chú")
            val locations = listOf(PoleLocationRequestDto("P-1", 10.0, 106.0, 3.0, "2026-11-13T02:00:00Z"))
            val body = slot<CompleteWorkOrderRequestDto>()
            coEvery { api.complete("WO-1", capture(body)) } returns detailDto()
            val handler =
                CompleteWorkOrderSyncHandler(
                    api,
                    dao,
                    legacyGps(),
                    evidenceRepository = mockk(relaxed = true),
                    repairFixtures = mockk(relaxed = true),
                )

            val result =
                handler.handle(
                    Json.encodeToString(
                        CompletionSyncPayload("WO-1", evidenceClientOpIds = emptyList(), poleLocations = locations),
                    ),
                )

            assertEquals(SyncOpResult.Done, result)
            assertEquals(locations, body.captured.poleLocations)
        }

    @Test
    fun `a repair order's complete request has no pole_locations field at all`() =
        runTest {
            val api = orderApi()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val poleGpsRepository = legacyGps()
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
            coEvery { poleGpsRepository.completionPoleLocations("WO-1") } returns null
            val body = slot<CompleteWorkOrderRequestDto>()
            coEvery { api.complete("WO-1", capture(body)) } returns detailDto()
            val handler =
                CompleteWorkOrderSyncHandler(
                    api,
                    dao,
                    poleGpsRepository,
                    evidenceRepository = mockk(relaxed = true),
                    repairFixtures = mockk(relaxed = true),
                )

            handler.handle(Json.encodeToString(CompletionSyncPayload("WO-1")))

            assertNull(body.captured.poleLocations)
            assertTrue(!Json { encodeDefaults = false }.encodeToString(body.captured).contains("pole_locations"))
        }

    private val fixtureRepository = mockk<RepairFixtureRepository>(relaxed = true)
    private val fixtureEvidence = mockk<WorkOrderEvidenceRepository>(relaxed = true)

    private fun fixtureHandler(api: WorkOrdersApi): CompleteWorkOrderSyncHandler {
        val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
        coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
        fixtureDao = dao
        return CompleteWorkOrderSyncHandler(api, dao, legacyGps(), fixtureEvidence, fixtureRepository)
    }

    private lateinit var fixtureDao: WorkOrderCompletionDao

    private fun fixturePayload(
        changes: List<FixtureChangeRequestDto> =
            listOf(
                FixtureChangeRequestDto("P-1", "replaced"),
            ),
    ) = Json.encodeToString(CompletionSyncPayload("WO-1", fixtureChanges = changes))

    @Test
    fun `sends the queued fixture changes with the report`() =
        runTest {
            val changes = listOf(FixtureChangeRequestDto(poleId = "P-1", action = "repaired_in_place"))
            val body = slot<CompleteWorkOrderRequestDto>()
            val api = orderApi()
            coEvery { api.complete("WO-1", capture(body)) } returns detailDto()

            fixtureHandler(api).handle(fixturePayload(changes))

            assertEquals(changes, body.captured.fixtureChanges)
        }

    @Test
    fun `marks the poles named by a fixture error and fails without retry`() =
        runTest {
            val api = orderApi()
            coEvery { api.complete("WO-1", any()) } throws fixtureError(409, "LAMP_CODE_TAKEN", listOf("P-1"))

            val result = fixtureHandler(api).handle(fixturePayload())

            assertEquals(SyncOpResult.Failed("LAMP_CODE_TAKEN"), result)
            coVerify { fixtureRepository.markServerErrors("WO-1", "LAMP_CODE_TAKEN", listOf("P-1")) }
            coVerify { fixtureDao.updateCompletionSubmitStatus("WO-1", "failed") }
        }

    @Test
    fun `a missing label photo on the server refreshes the evidence cache`() =
        runTest {
            val api = orderApi()
            coEvery { api.complete("WO-1", any()) } throws fixtureError(409, "FIXTURE_LABEL_REQUIRED", listOf("P-1"))

            fixtureHandler(api).handle(fixturePayload())

            coVerify { fixtureEvidence.invalidate("WO-1") }
            coVerify { fixtureRepository.markServerErrors("WO-1", "FIXTURE_LABEL_REQUIRED", listOf("P-1")) }
        }

    @Test
    fun `a missing after photo of a pole marks that pole and blocks a plain resend`() =
        runTest {
            val api = orderApi()
            coEvery { api.complete("WO-1", any()) } throws fixtureError(409, "AFTER_EVIDENCE_REQUIRED", listOf("P-1"))

            val result = fixtureHandler(api).handle(fixturePayload())

            assertEquals(SyncOpResult.Failed("AFTER_EVIDENCE_REQUIRED"), result)
            coVerify { fixtureEvidence.invalidate("WO-1") }
            coVerify { fixtureRepository.markServerErrors("WO-1", "AFTER_EVIDENCE_REQUIRED", listOf("P-1")) }
            coVerify { fixtureDao.updateCompletionSubmitStatus("WO-1", "failed") }
        }

    @Test
    fun `a missing after photo of the whole order marks no pole`() =
        runTest {
            val api = orderApi()
            coEvery { api.complete("WO-1", any()) } throws fixtureError(409, "AFTER_EVIDENCE_REQUIRED", emptyList())

            val result = fixtureHandler(api).handle(fixturePayload())

            assertEquals(SyncOpResult.Failed("AFTER_EVIDENCE_REQUIRED"), result)
            coVerify(exactly = 0) { fixtureRepository.markServerErrors(any(), any(), any()) }
        }

    @Test
    fun `a per-pole validation error marks the pole`() =
        runTest {
            val api = orderApi()
            coEvery { api.complete("WO-1", any()) } throws fixtureError(400, "VALIDATION_FAILED", listOf("P-1"))

            val result = fixtureHandler(api).handle(fixturePayload())

            assertEquals(SyncOpResult.Failed("VALIDATION_FAILED"), result)
            coVerify { fixtureRepository.markServerErrors("WO-1", "VALIDATION_FAILED", listOf("P-1")) }
        }

    @Test
    fun `a rejected phone clock resends the report without performed_at`() =
        runTest {
            val api = orderApi()
            coEvery { api.complete("WO-1", any()) } throws
                HttpException(
                    Response.error<Any>(
                        400,
                        """{"error":{"code":"VALIDATION_FAILED","message":"x","details":{"field":"performed_at"}}}"""
                            .toResponseBody("application/json".toMediaType()),
                    ),
                )
            val handler = fixtureHandler(api)
            val stored = slot<String>()
            coEvery { fixtureDao.updateCompletionPayload("COMP-1", capture(stored)) } returns Unit

            val result =
                handler.handle(
                    Json.encodeToString(
                        CompletionSyncPayload("WO-1", performedAt = "2026-12-11T06:00:00Z", postStarted = true),
                    ),
                )

            assertEquals(SyncOpResult.RetryLater, result)
            assertNull(Json.decodeFromString<CompletionSyncPayload>(stored.captured).performedAt)
        }

    @Test
    fun `a per-pole validation error keeps the field it names`() =
        runTest {
            val api = orderApi()
            coEvery { api.complete("WO-1", any()) } throws
                HttpException(
                    Response.error<Any>(
                        400,
                        (
                            """{"error":{"code":"VALIDATION_FAILED","message":"x",""" +
                                """"details":{"field":"replaced_on","pole_ids":["P-1"]}}}"""
                        ).toResponseBody("application/json".toMediaType()),
                    ),
                )

            val result = fixtureHandler(api).handle(fixturePayload())

            assertEquals(SyncOpResult.Failed("VALIDATION_FAILED"), result)
            coVerify { fixtureRepository.markServerErrors("WO-1", "VALIDATION_FAILED:replaced_on", listOf("P-1")) }
        }

    @Test
    fun `a validation error without poles stays a plain failure`() =
        runTest {
            val api = orderApi()
            coEvery { api.complete("WO-1", any()) } throws httpException(400, "VALIDATION_FAILED")

            fixtureHandler(api).handle(fixturePayload())

            coVerify(exactly = 0) { fixtureRepository.markServerErrors(any(), any(), any()) }
        }

    @Test
    fun `electrical IoT completion sends diagnosis only with fault_present and upgrades the legacy pair`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            coEvery { api.detail("WO-1") } returns detailDto().copy(taskKind = "inspection", woStatus = "in_progress")
            val bodySlot = slot<CompleteWorkOrderRequestDto>()
            coEvery { api.complete("WO-1", capture(bodySlot)) } returns detailDto().copy(taskKind = "inspection")
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val outcomes =
                listOf(
                    FaultOutcome("F-1", "fault_present", "circuit_fault", "  Đứt dây nguồn.  "),
                    FaultOutcome("F-2", "fault_present", "iot_measurement_fault", "INA226 đo lệch."),
                    FaultOutcome("F-3", "inconclusive"),
                    FaultOutcome("F-4", "fault_absent", "iot_measurement_fault", "Bản cũ: IoT đo sai."),
                    FaultOutcome("F-5", "fault_absent", null, "Ghi chú thừa"),
                )
            coEvery { dao.completionByWorkOrderId("WO-1") } returns
                completion().copy(faultOutcomesJson = Json.encodeToString(outcomes))

            val result =
                CompleteWorkOrderSyncHandler(api, dao, legacyGps(), mockk(relaxed = true), mockk(relaxed = true))
                    .handle(Json.encodeToString(CompletionSyncPayload("WO-1")))

            assertEquals(SyncOpResult.Done, result)
            val sent = bodySlot.captured.faultOutcomes.orEmpty()
            assertEquals(5, sent.size)
            assertEquals("circuit_fault", sent[0].diagnosis)
            assertEquals("Đứt dây nguồn.", sent[0].diagnosisNote)
            assertEquals("iot_measurement_fault", sent[1].diagnosis)
            assertEquals("INA226 đo lệch.", sent[1].diagnosisNote)
            assertNull(sent[2].diagnosis)
            assertNull(sent[2].diagnosisNote)
            assertEquals("fault_present", sent[3].outcome)
            assertEquals("iot_measurement_fault", sent[3].diagnosis)
            assertEquals("Bản cũ: IoT đo sai.", sent[3].diagnosisNote)
            assertEquals("fault_absent", sent[4].outcome)
            assertNull(sent[4].diagnosis)
            assertNull(sent[4].diagnosisNote)
        }

    @Test
    fun `a legacy IoT measurement report the server already holds is recognised without posting again`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val outcomes = listOf(FaultOutcome("F-1", "fault_absent", "iot_measurement_fault", "INA226 đo lệch"))
            coEvery { dao.completionByWorkOrderId("WO-1") } returns
                completion().copy(faultOutcomesJson = Json.encodeToString(outcomes))
            val held =
                detailDto().copy(
                    taskKind = "inspection",
                    woStatus = "done",
                    reportNote = "Đã thay bóng đèn",
                    faults =
                        listOf(
                            com.luxmap.feature.workorder.data.dto.WorkOrderFaultDetailDto(
                                faultId = "F-1",
                                location = com.luxmap.feature.workorder.data.dto.WorkOrderFaultLocationDto(10.0, 106.0),
                                faultType = "current_anomaly",
                                faultStatus = "detected",
                                severity = "high",
                                inspectionOutcome = "fault_present",
                                iotAnomalyCode = "current_drop",
                            ),
                        ),
                    inspectionReports =
                        listOf(
                            com.luxmap.feature.workorder.data.dto.IotInspectionReportDto(
                                reportId = "R-1",
                                workOrderId = "WO-1",
                                faultId = "F-1",
                                revision = 1,
                                communeId = "COM-1",
                                diagnosis = "iot_measurement_fault",
                                diagnosisNote = "INA226 đo lệch",
                                status = "reported",
                                reportedBy = "U-1",
                                reportedAt = "2026-12-18T08:00:00Z",
                                anomalyCode = "current_drop",
                                evidenceUrl = "/api/v1/work-orders/WO-1/evidence",
                            ),
                        ),
                )
            coEvery { api.detail("WO-1") } returns held

            val result =
                CompleteWorkOrderSyncHandler(api, dao, legacyGps(), mockk(relaxed = true), mockk(relaxed = true))
                    .handle(Json.encodeToString(CompletionSyncPayload("WO-1", postStarted = true)))

            assertEquals(SyncOpResult.Done, result)
            coVerify(exactly = 0) { api.complete(any(), any()) }
        }

    @Test
    fun `409 FAULT_ADMIN_NO_RECIPIENT fails cleanly without marking conflict`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            coEvery { api.detail("WO-1") } returns detailDto().copy(taskKind = "inspection", woStatus = "in_progress")
            coEvery { api.complete("WO-1", any()) } throws httpException(409, FAULT_ADMIN_NO_RECIPIENT)
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()

            val result =
                CompleteWorkOrderSyncHandler(api, dao, legacyGps(), mockk(relaxed = true), mockk(relaxed = true))
                    .handle(Json.encodeToString(CompletionSyncPayload("WO-1")))

            assertEquals(SyncOpResult.Failed(FAULT_ADMIN_NO_RECIPIENT), result)
            coVerify { dao.updateCompletionSubmitStatus("WO-1", "failed") }
        }

    @Test
    fun `retry after timeout treats inspection as already received only when active diagnosis matches`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val outcomes = listOf(FaultOutcome("F-1", "fault_absent", "iot_measurement_fault", "Ghi chú mới"))
            coEvery { dao.completionByWorkOrderId("WO-1") } returns
                completion().copy(faultOutcomesJson = Json.encodeToString(outcomes))
            val remoteWithDifferentActiveNote =
                detailDto().copy(
                    taskKind = "inspection",
                    woStatus = "done",
                    reportNote = "Đã thay bóng đèn",
                    faults =
                        listOf(
                            com.luxmap.feature.workorder.data.dto.WorkOrderFaultDetailDto(
                                faultId = "F-1",
                                location = com.luxmap.feature.workorder.data.dto.WorkOrderFaultLocationDto(10.0, 106.0),
                                faultType = "current_anomaly",
                                faultStatus = "detected",
                                severity = "high",
                                inspectionOutcome = "fault_absent",
                                iotAnomalyCode = "current_drop",
                            ),
                        ),
                    inspectionReports =
                        listOf(
                            com.luxmap.feature.workorder.data.dto.IotInspectionReportDto(
                                reportId = "R-1",
                                workOrderId = "WO-1",
                                faultId = "F-1",
                                revision = 1,
                                communeId = "COM-1",
                                diagnosis = "iot_measurement_fault",
                                diagnosisNote = "Ghi chú cũ",
                                status = "reported",
                                reportedBy = "U-1",
                                reportedAt = "2026-12-18T08:00:00Z",
                                anomalyCode = "current_drop",
                                evidenceUrl = "/api/v1/work-orders/WO-1/evidence",
                            ),
                        ),
                )
            coEvery { api.detail("WO-1") } returns remoteWithDifferentActiveNote
            coEvery { api.complete("WO-1", any()) } throws httpException(409, "INVALID_STATE_TRANSITION")

            val result =
                CompleteWorkOrderSyncHandler(api, dao, legacyGps(), mockk(relaxed = true), mockk(relaxed = true))
                    .handle(Json.encodeToString(CompletionSyncPayload("WO-1", postStarted = true)))

            assertEquals(SyncOpResult.Conflict("INVALID_STATE_TRANSITION"), result)
        }

    @Test
    fun `retry after timeout does not repost when manager already returned and superseded the report`() =
        runTest {
            val api = mockk<WorkOrdersApi>()
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val outcomes = listOf(FaultOutcome("F-1", "fault_absent", "iot_measurement_fault", "INA226 đo lệch"))
            coEvery { dao.completionByWorkOrderId("WO-1") } returns
                completion().copy(faultOutcomesJson = Json.encodeToString(outcomes))
            val returnedRemote =
                detailDto().copy(
                    taskKind = "inspection",
                    woStatus = "in_progress",
                    updatedAt = "2026-12-18T09:05:00Z",
                    reviewNote = "Đo lại bằng đồng hồ khác",
                    reportNote = "Đã thay bóng đèn",
                    faults =
                        listOf(
                            com.luxmap.feature.workorder.data.dto.WorkOrderFaultDetailDto(
                                faultId = "F-1",
                                location = com.luxmap.feature.workorder.data.dto.WorkOrderFaultLocationDto(10.0, 106.0),
                                faultType = "current_anomaly",
                                faultStatus = "detected",
                                severity = "high",
                                inspectionOutcome = "fault_absent",
                                iotAnomalyCode = "current_drop",
                            ),
                        ),
                    inspectionReports =
                        listOf(
                            com.luxmap.feature.workorder.data.dto.IotInspectionReportDto(
                                reportId = "R-1",
                                workOrderId = "WO-1",
                                faultId = "F-1",
                                revision = 1,
                                communeId = "COM-1",
                                diagnosis = "iot_measurement_fault",
                                diagnosisNote = "INA226 đo lệch",
                                status = "superseded",
                                reportedBy = "U-1",
                                reportedAt = "2026-12-18T08:00:00Z",
                                supersededAt = "2026-12-18T09:05:00Z",
                                anomalyCode = "current_drop",
                                evidenceUrl = "/api/v1/work-orders/WO-1/evidence",
                            ),
                        ),
                )
            coEvery { api.detail("WO-1") } returns returnedRemote

            val result =
                CompleteWorkOrderSyncHandler(api, dao, legacyGps(), mockk(relaxed = true), mockk(relaxed = true))
                    .handle(
                        Json.encodeToString(
                            CompletionSyncPayload(
                                "WO-1",
                                postStarted = true,
                                baselineUpdatedAt = "2026-12-18T07:59:00Z",
                            ),
                        ),
                    )

            assertEquals(SyncOpResult.Done, result)
            coVerify(exactly = 0) { api.complete(any(), any()) }
            coVerify { dao.updateCompletionSubmitStatus("WO-1", "synced") }
        }
}

private fun legacyGps(): PoleGpsRepository =
    mockk<PoleGpsRepository>(relaxed = true).also {
        coEvery { it.legacyCompletionPayload(any()) } returns null
    }

private fun fixtureError(
    code: Int,
    errorCode: String,
    poles: List<String>,
) = HttpException(
    Response.error<Any>(
        code,
        (
            """{"error":{"code":"$errorCode","message":"x","details":{"pole_ids":""" +
                poles.joinToString(",", "[", "]") { "\"$it\"" } + "}}}"
        ).toResponseBody("application/json".toMediaType()),
    ),
)
