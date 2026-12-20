package com.luxmap.feature.workorder.data

import app.cash.turbine.test
import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.sync.SyncQueueDao
import com.luxmap.core.sync.SyncQueueEntity
import com.luxmap.core.sync.SyncQueueManager
import com.luxmap.feature.workorder.data.dao.WorkOrderCompletionDao
import com.luxmap.feature.workorder.data.dto.FixtureChangeRequestDto
import com.luxmap.feature.workorder.data.dto.WorkOrderDetailDto
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import com.luxmap.feature.workorder.data.sync.FaultOutcome
import com.luxmap.feature.workorder.repairfixture.data.FixtureChangeAction
import com.luxmap.feature.workorder.repairfixture.data.FixtureDeclaration
import com.luxmap.feature.workorder.repairfixture.data.NO_LABEL_PHOTO_REASON
import com.luxmap.feature.workorder.repairfixture.data.RepairFixtureRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.time.LocalDate

private fun syncCompletion(
    workOrderId: String,
    clientOpId: String,
    submitStatus: String,
) = LocalWorkOrderCompletionEntity(
    workOrderId = workOrderId,
    reportNote = "note",
    materialsUsed = null,
    faultOutcomesJson = null,
    clientOpId = clientOpId,
    submitStatus = submitStatus,
)

private fun syncOp(
    clientOpId: String,
    status: String,
) = SyncQueueEntity(
    clientOpId = clientOpId,
    opType = "complete_work_order",
    payloadJson = "{}",
    dependsOnClientOpId = null,
    status = status,
    createdAt = Instant.EPOCH,
    updatedAt = Instant.EPOCH,
)

class RealWorkOrderCompletionRepositoryTest {
    private val repairFixtures = mockk<RepairFixtureRepository>(relaxed = true)

    @Test
    fun `a repair report carries its fixture declarations, the label photos and the time it was sent`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val evidence = mockk<WorkOrderEvidenceRepository> { coEvery { cached("WO-1") } returns emptyList() }
            coEvery { repairFixtures.declarations("WO-1") } returns
                listOf(
                    FixtureDeclaration(
                        "P-1",
                        FixtureChangeAction.REPLACED,
                        replacedOn = LocalDate.of(2026, 12, 11),
                        manufacturer = "Philips",
                        lampWatt = 60,
                        lampCount = 1,
                    ),
                    FixtureDeclaration("P-2", FixtureChangeAction.REPAIRED_IN_PLACE),
                )
            val changes = slot<List<FixtureChangeRequestDto>>()
            val labels = slot<Set<String>>()
            val performed = slot<String>()
            coEvery {
                dao.stageEvidenceCompletion(
                    any(),
                    "after",
                    false,
                    capture(performed),
                    capture(changes),
                    capture(labels),
                )
            } returns true
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(),
                    evidence,
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )

            repository.submitCompletion("WO-1", "repair", "Đã thay bộ đèn cột 1", null, null)

            assertEquals(listOf("P-1", "P-2"), changes.captured.map { it.poleId })
            assertEquals(listOf(NO_LABEL_PHOTO_REASON, null), changes.captured.map { it.labelPhotoMissingReason })
            assertEquals(setOf("P-1"), labels.captured)
            assertTrue(Instant.parse(performed.captured) <= Instant.now())
            coVerify { repairFixtures.markSubmitted("WO-1") }
        }

    @Test
    fun `a replacement with a label photo sends no missing-label reason`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val evidence = mockk<WorkOrderEvidenceRepository> { coEvery { cached("WO-1") } returns emptyList() }
            coEvery { repairFixtures.declarations("WO-1") } returns
                listOf(
                    FixtureDeclaration(
                        "P-1",
                        FixtureChangeAction.REPLACED,
                        replacedOn = LocalDate.of(2026, 12, 11),
                        lampWatt = 60,
                        lampCount = 1,
                    ),
                )
            coEvery { dao.evidenceForCompletion("WO-1", "fixture_label") } returns
                listOf(
                    LocalWorkOrderEvidenceEntity(
                        clientOpId = "L-1",
                        workOrderId = "WO-1",
                        kind = "fixture_label",
                        filePath = "/l",
                        capturedAt = Instant.parse("2026-12-11T10:00:00Z"),
                        lat = 10.0,
                        lng = 106.0,
                        uploadStatus = "pending",
                        poleId = "P-1",
                    ),
                )
            val changes = slot<List<FixtureChangeRequestDto>>()
            coEvery { dao.stageEvidenceCompletion(any(), "after", false, any(), capture(changes), any()) } returns true
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(),
                    evidence,
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )

            repository.submitCompletion("WO-1", "repair", "Đã thay bộ đèn cột 1", null, null)

            assertEquals(null, changes.captured.single().labelPhotoMissingReason)
        }

    @Test
    fun `a repair without declarations sends no fixture_changes`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val evidence = mockk<WorkOrderEvidenceRepository> { coEvery { cached("WO-1") } returns emptyList() }
            coEvery { repairFixtures.declarations("WO-1") } returns emptyList()
            coEvery { dao.stageEvidenceCompletion(any(), "after", false, any(), isNull(), emptySet()) } returns true
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(),
                    evidence,
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )

            repository.submitCompletion("WO-1", "repair", "Đã đấu lại dây nguồn", null, null)

            coVerify { dao.stageEvidenceCompletion(any(), "after", false, any(), isNull(), emptySet()) }
        }

    @Test
    fun `repair stages server after evidence without requiring another local photo`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val queue = mockk<SyncQueueManager>(relaxed = true)
            val evidence = mockk<WorkOrderEvidenceRepository>()
            val photo =
                com.luxmap.feature.workorder.data.dto.EvidenceItemDto(
                    "E-1",
                    "after",
                    "2026-12-03T01:00:00Z",
                    10.0,
                    106.0,
                    "/t",
                    "/o",
                )
            coEvery { evidence.cached("WO-1") } returns listOf(photo)
            coEvery { dao.stageEvidenceCompletion(any(), "after", true, any(), any(), any()) } returns true
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    queue,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(),
                    evidence,
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )

            repository.submitCompletion("WO-1", "repair", "Đã thay bóng đèn mới", null, null)

            coVerify {
                dao.stageEvidenceCompletion(
                    match { it.workOrderId == "WO-1" },
                    "after",
                    true,
                    any(),
                    any(),
                    any(),
                )
            }
            coVerify { queue.triggerSync() }
        }

    @Test
    fun `a conflicted survey reopens only when the server still permits completion`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>()
            val api = mockk<WorkOrdersApi>()
            val syncQueueManager = mockk<SyncQueueManager>(relaxed = true)
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    syncQueueManager,
                    mockk(),
                    mockk(),
                    api,
                    evidenceRepository = mockk(relaxed = true),
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )
            coEvery { dao.completionByWorkOrderId("WO-1") } returns syncCompletion("WO-1", "OP-1", "conflict")
            val remote =
                mockk<WorkOrderDetailDto> {
                    every { taskKind } returns "survey"
                    every { woStatus } returns "in_progress"
                    every { allowedActions } returns emptyList()
                }
            coEvery { api.detail("WO-1") } returns remote

            assertFalse(repository.reopenFailedSurvey("WO-1"))
            coVerify(exactly = 0) { dao.reopenFailedSurvey(any(), any()) }

            every { remote.allowedActions } returns listOf("complete")
            coEvery { dao.reopenFailedSurvey("WO-1", "OP-1") } returns true
            assertEquals(true, repository.reopenFailedSurvey("WO-1"))
            coVerify(exactly = 1) { syncQueueManager.triggerSync() }
        }

    @Test
    fun `syncNow starts a sync pass right away`() =
        runTest {
            val syncQueueManager = mockk<SyncQueueManager>(relaxed = true)
            val repository =
                RealWorkOrderCompletionRepository(
                    mockk(relaxed = true),
                    syncQueueManager,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    evidenceRepository = mockk(relaxed = true),
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )

            repository.syncNow()

            coVerify(exactly = 1) { syncQueueManager.triggerSync() }
        }

    @Test
    fun `sync states map queued, failed, conflict and a missing op, and leave out synced rows`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>()
            val syncQueueDao = mockk<SyncQueueDao>()
            every { dao.observeAllCompletions() } returns
                flowOf(
                    listOf(
                        syncCompletion("WO-Q", "OP-Q", "pending"),
                        syncCompletion("WO-F", "OP-F", "pending"),
                        syncCompletion("WO-C", "OP-C", "pending"),
                        syncCompletion("WO-M", "OP-M", "pending"),
                        syncCompletion("WO-S", "OP-S", "synced"),
                    ),
                )
            every { syncQueueDao.observeStatusesFor(listOf("OP-Q", "OP-F", "OP-C", "OP-M")) } returns
                flowOf(listOf(syncOp("OP-Q", "queued"), syncOp("OP-F", "failed"), syncOp("OP-C", "conflict")))
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    mockk(relaxed = true),
                    syncQueueDao,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    evidenceRepository = mockk(relaxed = true),
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )

            assertEquals(
                mapOf(
                    "WO-Q" to CompletionSyncState.PENDING,
                    "WO-F" to CompletionSyncState.FAILED,
                    "WO-C" to CompletionSyncState.CONFLICT,
                    "WO-M" to CompletionSyncState.PENDING,
                ),
                repository.observeCompletionSyncStates().first(),
            )
        }

    @Test
    fun `a completion moving from pending to synced leaves the sync state map`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>()
            val syncQueueDao = mockk<SyncQueueDao>()
            val completions = MutableStateFlow(listOf(syncCompletion("WO-1", "OP-1", "pending")))
            every { dao.observeAllCompletions() } returns completions
            every { syncQueueDao.observeStatusesFor(listOf("OP-1")) } returns flowOf(listOf(syncOp("OP-1", "syncing")))
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    mockk(relaxed = true),
                    syncQueueDao,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    evidenceRepository = mockk(relaxed = true),
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )

            repository.observeCompletionSyncStates().test {
                assertEquals(mapOf("WO-1" to CompletionSyncState.PENDING), awaitItem())
                completions.value = listOf(syncCompletion("WO-1", "OP-1", "synced"))
                assertEquals(emptyMap<String, CompletionSyncState>(), awaitItem())
            }
        }

    @Test
    fun `captureEvidence saves one draft per image without starting an upload`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val syncQueue = mockk<SyncQueueManager>(relaxed = true) { coEvery { pendingStartOf(any()) } returns null }
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    syncQueue,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    evidenceRepository = mockk(relaxed = true),
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )
            val capturedAt = Instant.parse("2026-11-16T08:00:00Z")

            repository.captureEvidence("WO-1", EvidenceKind.AFTER, "photo-a", "/tmp/a.jpg", 10.0, 106.0, capturedAt)
            repository.captureEvidence(
                workOrderId = "WO-2",
                kind = EvidenceKind.OBSERVATION,
                clientOpId = "photo-b",
                filePath = "/tmp/b.jpg",
                lat = 10.0,
                lng = 106.0,
                capturedAt = capturedAt,
                assetKind = "iot_node",
                assetId = "NODE-001",
            )

            coVerify(exactly = 1) {
                dao.insertDraftEvidence(
                    match { it.clientOpId == "photo-a" && it.kind == "after" && it.uploadStatus == "draft" },
                )
            }
            coVerify(exactly = 1) {
                dao.insertDraftEvidence(
                    match {
                        it.clientOpId == "photo-b" && it.kind == "observation" && it.uploadStatus == "draft" &&
                            it.assetKind == "iot_node" && it.assetId == "NODE-001"
                    },
                )
            }
            coVerify(exactly = 0) { syncQueue.enqueue(any(), any(), any(), any()) }
        }

    @Test
    fun `captureAfterEvidence writes the local row then enqueues an upload op with no dependency`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val syncQueueManager =
                mockk<SyncQueueManager>(relaxed = true) { coEvery { pendingStartOf(any()) } returns null }
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    syncQueueManager,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    evidenceRepository = mockk(relaxed = true),
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )

            repository.captureAfterEvidence(
                workOrderId = "WO-1",
                clientOpId = "OP-1",
                filePath = "/data/OP-1.jpg",
                lat = 10.97,
                lng = 106.49,
                capturedAt = Instant.parse("2026-10-06T10:00:00Z"),
            )

            coVerify {
                dao.insertEvidence(match { it.clientOpId == "OP-1" && it.workOrderId == "WO-1" && it.kind == "after" })
            }
            coVerify {
                syncQueueManager.enqueue(
                    opType = "upload_work_order_evidence",
                    payloadJson = "{\"client_op_id\":\"OP-1\"}",
                    clientOpId = "OP-1",
                    dependsOnClientOpId = null,
                )
            }
        }

    @Test
    fun `submitCompletion for a repair stages all after photos before triggering sync`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val syncQueueManager =
                mockk<SyncQueueManager>(relaxed = true) { coEvery { pendingStartOf(any()) } returns null }
            coEvery { dao.stageEvidenceCompletion(any(), "after", any(), any(), any(), any()) } returns true
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    syncQueueManager,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    evidenceRepository = mockk(relaxed = true),
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )

            repository.submitCompletion(
                workOrderId = "WO-1",
                taskKind = "repair",
                reportNote = "Đã thay bóng đèn",
                materialsUsed = null,
                faultOutcomes = null,
            )

            coVerify {
                dao.stageEvidenceCompletion(match { it.workOrderId == "WO-1" }, "after", any(), any(), any(), any())
                syncQueueManager.triggerSync()
            }
        }

    @Test
    fun `submitCompletion for an inspection stages observation photos and keeps fault outcomes`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val syncQueueManager =
                mockk<SyncQueueManager>(relaxed = true) { coEvery { pendingStartOf(any()) } returns null }
            coEvery { dao.stageEvidenceCompletion(any(), "observation") } returns true
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    syncQueueManager,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    evidenceRepository = mockk(relaxed = true),
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )

            repository.submitCompletion(
                workOrderId = "WO-2",
                taskKind = "inspection",
                reportNote = "Không phát hiện sự cố",
                materialsUsed = null,
                faultOutcomes = listOf(FaultOutcome("FAULT-1", "fault_absent")),
            )

            coVerify {
                dao.stageEvidenceCompletion(
                    match { it.workOrderId == "WO-2" && it.faultOutcomesJson?.contains("FAULT-1") == true },
                    "observation",
                )
                syncQueueManager.triggerSync()
            }
        }

    @Test
    fun `submitCompletion for maintenance stages optional observation photos with the finish time`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val syncQueueManager =
                mockk<SyncQueueManager>(relaxed = true) { coEvery { pendingStartOf(any()) } returns null }
            coEvery { dao.stageEvidenceCompletion(any(), "observation", false, any()) } returns true
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    syncQueueManager,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    evidenceRepository = mockk(relaxed = true),
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )
            val before = Instant.now().minusSeconds(1)

            repository.submitCompletion(
                workOrderId = "WO-9",
                taskKind = "maintenance",
                reportNote = "Đã vệ sinh tủ và siết đầu cốt",
                materialsUsed = null,
                faultOutcomes = null,
            )

            coVerify {
                dao.stageEvidenceCompletion(
                    match { it.workOrderId == "WO-9" && it.faultOutcomesJson == null },
                    "observation",
                    false,
                    match { Instant.parse(it).isAfter(before) },
                )
                syncQueueManager.triggerSync()
            }
        }

    @Test
    fun `observeEvidence and observeCompletion pass the DAO flows through unchanged`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>()
            val evidence =
                LocalWorkOrderEvidenceEntity(
                    clientOpId = "OP-1",
                    workOrderId = "WO-1",
                    kind = "after",
                    filePath = "/data/OP-1.jpg",
                    capturedAt = Instant.parse("2026-10-06T10:00:00Z"),
                    lat = 10.97,
                    lng = 106.49,
                    uploadStatus = "pending",
                )
            val completion =
                LocalWorkOrderCompletionEntity(
                    workOrderId = "WO-1",
                    reportNote = "note",
                    materialsUsed = null,
                    faultOutcomesJson = null,
                    clientOpId = "COMP-1",
                    submitStatus = "pending",
                )
            io.mockk.every { dao.observeLatestEvidence("WO-1") } returns flowOf(evidence)
            io.mockk.every { dao.observeCompletion("WO-1") } returns flowOf(completion)
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    evidenceRepository = mockk(relaxed = true),
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )

            assertEquals("OP-1", repository.observeEvidence("WO-1").first()?.clientOpId)
            assertEquals("COMP-1", repository.observeCompletion("WO-1").first()?.clientOpId)
        }

    @Test
    fun `retakeEvidence deletes the local row and file when the previous capture has not synced yet`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val syncQueueManager =
                mockk<SyncQueueManager>(relaxed = true) { coEvery { pendingStartOf(any()) } returns null }
            val tempFile = java.io.File.createTempFile("evidence", ".jpg")
            val pending =
                LocalWorkOrderEvidenceEntity(
                    clientOpId = "OP-1",
                    workOrderId = "WO-1",
                    kind = "after",
                    filePath = tempFile.absolutePath,
                    capturedAt = Instant.parse("2026-10-06T10:00:00Z"),
                    lat = 10.97,
                    lng = 106.49,
                    uploadStatus = "pending",
                )
            io.mockk.coEvery { dao.latestEvidenceClientOpId("WO-1") } returns "OP-1"
            io.mockk.coEvery { dao.evidenceByClientOpId("OP-1") } returns pending
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    syncQueueManager,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    evidenceRepository = mockk(relaxed = true),
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )

            repository.retakeEvidence("WO-1")

            coVerify { dao.deleteEvidence("OP-1") }
            assertFalse(tempFile.exists())
        }

    @Test
    fun `retakeEvidence leaves the local row and file alone once the previous capture has synced`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val syncQueueManager =
                mockk<SyncQueueManager>(relaxed = true) { coEvery { pendingStartOf(any()) } returns null }
            val synced =
                LocalWorkOrderEvidenceEntity(
                    clientOpId = "OP-1",
                    workOrderId = "WO-1",
                    kind = "after",
                    filePath = "/data/OP-1.jpg",
                    capturedAt = Instant.parse("2026-10-06T10:00:00Z"),
                    lat = 10.97,
                    lng = 106.49,
                    uploadStatus = "synced",
                )
            io.mockk.coEvery { dao.latestEvidenceClientOpId("WO-1") } returns "OP-1"
            io.mockk.coEvery { dao.evidenceByClientOpId("OP-1") } returns synced
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    syncQueueManager,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    evidenceRepository = mockk(relaxed = true),
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )

            repository.retakeEvidence("WO-1")

            coVerify(exactly = 0) { dao.deleteEvidence(any()) }
        }

    private fun completion(
        workOrderId: String,
        submitStatus: String,
    ) = LocalWorkOrderCompletionEntity(workOrderId, "note", null, null, "OP-$workOrderId", submitStatus)

    private fun remote(
        woStatus: String,
        reviewNote: String?,
    ) = mockk<WorkOrderDetailDto>().also {
        every { it.woStatus } returns woStatus
        every { it.reviewNote } returns reviewNote
    }

    @Test
    fun `release drops the synced completion of an order the manager returned`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val api = mockk<WorkOrdersApi>()
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion("WO-1", "synced")
            coEvery { api.detail("WO-1") } returns remote("in_progress", "Do lai")
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    api,
                    evidenceRepository = mockk(relaxed = true),
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )

            repository.releaseReturnedCompletions(listOf("WO-1"))

            coVerify { dao.deleteSyncedCompletion("WO-1", "OP-WO-1") }
        }

    @Test
    fun `release keeps the completion when the server order is not returned`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val api = mockk<WorkOrdersApi>()
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion("WO-1", "synced")
            coEvery { dao.completionByWorkOrderId("WO-2") } returns completion("WO-2", "synced")
            coEvery { api.detail("WO-1") } returns remote("done", "Do lai")
            coEvery { api.detail("WO-2") } returns remote("in_progress", " ")
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    api,
                    evidenceRepository = mockk(relaxed = true),
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )

            repository.releaseReturnedCompletions(listOf("WO-1", "WO-2"))

            coVerify(exactly = 0) { dao.deleteSyncedCompletion(any(), any()) }
        }

    @Test
    fun `release skips the server call when there is no synced completion`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val api = mockk<WorkOrdersApi>()
            coEvery { dao.completionByWorkOrderId("WO-1") } returns null
            coEvery { dao.completionByWorkOrderId("WO-2") } returns completion("WO-2", "pending")
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    api,
                    evidenceRepository = mockk(relaxed = true),
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )

            repository.releaseReturnedCompletions(listOf("WO-1", "WO-2"))

            coVerify(exactly = 0) { api.detail(any()) }
            coVerify(exactly = 0) { dao.deleteSyncedCompletion(any(), any()) }
        }

    @Test
    fun `release keeps the completion when the server cannot be reached`() =
        runTest {
            val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
            val api = mockk<WorkOrdersApi>()
            coEvery { dao.completionByWorkOrderId("WO-1") } returns completion("WO-1", "synced")
            coEvery { api.detail("WO-1") } throws IOException("offline")
            val repository =
                RealWorkOrderCompletionRepository(
                    dao,
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    mockk(relaxed = true),
                    api,
                    evidenceRepository = mockk(relaxed = true),
                    tokenStore = mockk(relaxed = true),
                    repairFixtureRepository = repairFixtures,
                )

            repository.releaseReturnedCompletions(listOf("WO-1"))

            coVerify(exactly = 0) { dao.deleteSyncedCompletion(any(), any()) }
        }
}
