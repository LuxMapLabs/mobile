package com.luxmap.feature.workorder.data

import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.security.TokenStore
import com.luxmap.core.sync.SyncQueueEntity
import com.luxmap.feature.workorder.data.dao.WorkOrderCompletionDao
import com.luxmap.feature.workorder.data.dto.WorkOrderDetailDto
import com.luxmap.feature.workorder.data.dto.WorkOrderFaultDetailDto
import com.luxmap.feature.workorder.data.dto.WorkOrderFaultLocationDto
import com.luxmap.feature.workorder.data.dto.WorkOrderPoleLocationDto
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

class EvidenceReconciliationTest {
    private val dao = mockk<WorkOrderCompletionDao>(relaxed = true)
    private val api = mockk<WorkOrdersApi>()
    private val tokens = mockk<TokenStore>()
    private var session = "S-1"
    private val report = LocalWorkOrderCompletionEntity("WO-1", "Đã thay bóng đèn mới", null, null, "C-1", "conflict")
    private val operation =
        SyncQueueEntity(
            clientOpId = "C-1",
            opType = "complete_work_order",
            payloadJson = """{"work_order_id":"WO-1"}""",
            dependsOnClientOpId = null,
            status = "conflict",
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
            ownerUserId = "U-1",
        )
    private val repository =
        RealWorkOrderCompletionRepository(
            dao,
            mockk(relaxed = true),
            mockk(relaxed = true),
            mockk(relaxed = true),
            api,
            mockk(relaxed = true),
            tokens,
            mockk(relaxed = true),
        )

    init {
        coEvery { tokens.identitySessionId() } answers { session }
        coEvery { tokens.cachedUserId() } returns "U-1"
        coEvery { dao.completionByWorkOrderId("WO-1") } returns report
        coEvery { dao.submissionOperation("C-1", "complete_work_order") } returns operation
        coEvery { dao.submissionOperation("E-1", "upload_work_order_evidence") } returns null
        coEvery { api.detail("WO-1") } returns remote()
    }

    private fun remote(status: String = "in_progress") =
        WorkOrderDetailDto(
            workOrderId = "WO-1",
            title = "Sửa đèn",
            taskKind = "repair",
            woStatus = status,
            allowedActions = if (status == "in_progress") listOf("complete") else emptyList(),
            reportNote = report.reportNote,
        )

    @Test
    fun `a returned writable order can reopen only after explicit confirmation`() =
        runTest {
            assertEquals(EvidenceReconciliation.CanReopen("C-1"), repository.reconcileEvidenceSubmission("WO-1"))
            coVerify(exactly = 0) { dao.resolveEvidenceSubmission(any(), any(), any(), any()) }
            coEvery { dao.resolveEvidenceSubmission("WO-1", "C-1", false, "U-1") } returns true

            assertTrue(repository.reopenConflictedEvidenceSubmission("WO-1", "C-1"))
            coVerify(exactly = 2) { api.detail("WO-1") }
        }

    @Test
    fun `matching server reports are marked accepted through the guarded transaction`() =
        runTest {
            for (status in listOf("done", "verified")) {
                coEvery { api.detail("WO-1") } returns remote(status)
                coEvery { dao.resolveEvidenceSubmission("WO-1", "C-1", true, "U-1") } returns true
                assertEquals(EvidenceReconciliation.Accepted, repository.reconcileEvidenceSubmission("WO-1"))
            }
        }

    @Test
    fun `different server reports and revoked submission rights remain blocked`() =
        runTest {
            coEvery { api.detail("WO-1") } returns remote("done").copy(reportNote = "Báo cáo từ thiết bị khác")
            assertTrue(repository.reconcileEvidenceSubmission("WO-1") is EvidenceReconciliation.Blocked)
            coEvery { api.detail("WO-1") } returns remote().copy(allowedActions = emptyList())
            assertFalse(repository.reopenConflictedEvidenceSubmission("WO-1", "C-1"))
            coVerify(exactly = 0) { dao.resolveEvidenceSubmission(any(), any(), any(), any()) }
        }

    @Test
    fun `a new local submission cannot be reopened using an earlier confirmation`() =
        runTest {
            assertFalse(repository.reopenConflictedEvidenceSubmission("WO-1", "OLD"))
            coVerify(exactly = 0) { dao.resolveEvidenceSubmission(any(), any(), any(), any()) }
        }

    @Test
    fun `photo conflicts require replacement before a fresh submission`() =
        runTest {
            coEvery { dao.submissionOperation("C-1", "complete_work_order") } returns
                operation.copy(
                    payloadJson = """{"work_order_id":"WO-1","evidence_client_op_ids":["E-1"]}""",
                )
            coEvery { dao.submissionOperation("E-1", "upload_work_order_evidence") } returns
                operation.copy(
                    clientOpId = "E-1", opType = "upload_work_order_evidence",
                )
            assertEquals(
                EvidenceReconciliation.NeedsPhotoReplacement("C-1"),
                repository.reconcileEvidenceSubmission("WO-1"),
            )
        }

    @Test
    fun `offline reconciliation keeps the report and cannot open a draft`() =
        runTest {
            coEvery { api.detail("WO-1") } throws IOException("offline")
            assertEquals(EvidenceReconciliation.Unavailable, repository.reconcileEvidenceSubmission("WO-1"))
            assertFalse(repository.reopenConflictedEvidenceSubmission("WO-1", "C-1"))
            coVerify(exactly = 0) { dao.resolveEvidenceSubmission(any(), any(), any(), any()) }
        }

    @Test
    fun `session changes and another owners queue cannot change local reports`() =
        runTest {
            coEvery { api.detail("WO-1") } answers {
                session = "S-2"
                remote("done")
            }
            assertTrue(
                runCatching {
                    repository.reconcileEvidenceSubmission(
                        "WO-1",
                    )
                }.exceptionOrNull() is CancellationException,
            )
            coEvery { dao.submissionOperation("C-1", "complete_work_order") } returns
                operation.copy(ownerUserId = "U-2")
            assertEquals(EvidenceReconciliation.Unavailable, repository.reconcileEvidenceSubmission("WO-1"))
            coVerify(exactly = 0) { dao.resolveEvidenceSubmission(any(), any(), any(), any()) }
        }

    private val gpsLocation =
        WorkOrderPoleLocationDto("P-1", 10.0, 106.0, 3.0, "2026-11-18T09:00:00.1234569+07:00", "off")

    private val gpsSnapshot =
        """{"work_order_id":"WO-1","evidence_client_op_ids":["E-1"],"pole_locations":[
        {"pole_id":"P-1","lat":10.0,"lng":106.0,"accuracy_m":3.0,
        "captured_at":"2026-11-18T02:00:00.123456Z","observed_lamp_state":"off"}]}"""

    private fun prepareGps(
        remote: WorkOrderDetailDto,
        payload: String = gpsSnapshot,
    ) {
        coEvery { dao.submissionOperation("C-1", "complete_work_order") } returns operation.copy(payloadJson = payload)
        coEvery { api.detail("WO-1") } returns remote
    }

    @Test
    fun `accepted GPS matches the exact frozen membership and UTC microseconds`() =
        runTest {
            val server = remote("done").copy(taskKind = "pole_gps_update", poleLocations = listOf(gpsLocation))
            prepareGps(server)
            coEvery { dao.resolveEvidenceSubmission("WO-1", "C-1", true, "U-1", gpsSnapshot) } returns true
            assertEquals(EvidenceReconciliation.Accepted, repository.reconcileEvidenceSubmission("WO-1"))

            for (locations in listOf(
                emptyList(),
                listOf(gpsLocation.copy(lat = 11.0)),
                listOf(gpsLocation.copy(observedLampState = "on")),
                listOf(gpsLocation, gpsLocation),
            )) {
                prepareGps(server.copy(poleLocations = locations))
                assertTrue(repository.reconcileEvidenceSubmission("WO-1") is EvidenceReconciliation.Blocked)
            }
            val duplicate =
                gpsSnapshot.substringAfter("pole_locations\":[")
                    .substringBeforeLast("]}")
            prepareGps(
                server.copy(poleLocations = listOf(gpsLocation, gpsLocation.copy(poleId = "P-2"))),
                gpsSnapshot.replace("]}", ",$duplicate]}"),
            )
            assertTrue(repository.reconcileEvidenceSubmission("WO-1") is EvidenceReconciliation.Blocked)
            prepareGps(server, gpsSnapshot.replace("WO-1", "WO-2"))
            assertEquals(EvidenceReconciliation.Unavailable, repository.reconcileEvidenceSubmission("WO-1"))
            coVerify(exactly = 1) { dao.resolveEvidenceSubmission(any(), any(), any(), any(), any()) }
        }

    @Test
    fun `malformed GPS measurements block both acceptance and reopening`() =
        runTest {
            val invalid =
                listOf(
                    gpsSnapshot.replace("10.0", "91.0") to gpsLocation.copy(lat = 91.0),
                    gpsSnapshot.replace("106.0", "181.0") to gpsLocation.copy(lng = 181.0),
                    gpsSnapshot.replace("3.0", "-1.0") to gpsLocation.copy(accuracyM = -1.0),
                    gpsSnapshot.replace("02:00:00.123456Z", "missing") to gpsLocation.copy(capturedAt = "invalid"),
                    gpsSnapshot.replace("off", "unknown") to gpsLocation.copy(observedLampState = "unknown"),
                )
            for ((snapshot, location) in invalid) {
                for (status in listOf("done", "in_progress")) {
                    prepareGps(
                        remote(status).copy(taskKind = "pole_gps_update", poleLocations = listOf(location)),
                        snapshot,
                    )
                    assertTrue(repository.reconcileEvidenceSubmission("WO-1") is EvidenceReconciliation.Blocked)
                }
            }
            coVerify(exactly = 0) { dao.resolveEvidenceSubmission(any(), any(), any(), any(), any()) }
        }

    @Test
    fun `pending uploads and another owners linked upload block reopening before confirmation`() =
        runTest {
            prepareGps(remote().copy(taskKind = "pole_gps_update"))
            for ((status, owner) in listOf("queued" to "U-1", "syncing" to "U-1", "conflict" to "U-2")) {
                coEvery { dao.submissionOperation("E-1", "upload_work_order_evidence") } returns
                    operation.copy(
                        clientOpId = "E-1",
                        opType = "upload_work_order_evidence",
                        status = status,
                        ownerUserId = owner,
                    )
                val outcome = repository.reconcileEvidenceSubmission("WO-1")
                assertTrue("$status / $owner", outcome is EvidenceReconciliation.Blocked)
            }
            coVerify(exactly = 0) { dao.resolveEvidenceSubmission(any(), any(), any(), any(), any()) }
        }

    @Test
    fun `a writable GPS conflict identifies its replacement pole and revalidates before reopening`() =
        runTest {
            prepareGps(remote().copy(taskKind = "pole_gps_update"))
            assertEquals(EvidenceReconciliation.CanReopen("C-1"), repository.reconcileEvidenceSubmission("WO-1"))
            coEvery { dao.submissionOperation("E-1", "upload_work_order_evidence") } returns
                operation.copy(clientOpId = "E-1", opType = "upload_work_order_evidence")
            coEvery { dao.evidenceByClientOpId("E-1") } returns
                LocalWorkOrderEvidenceEntity(
                    "E-1", "WO-1", "observation", "/x.jpg", Instant.EPOCH, 10.0, 106.0, "conflict", "P-1",
                )
            assertEquals(
                EvidenceReconciliation.NeedsPhotoReplacement("C-1", setOf("P-1")),
                repository.reconcileEvidenceSubmission("WO-1"),
            )
            coEvery { dao.resolveEvidenceSubmission("WO-1", "C-1", false, "U-1", gpsSnapshot) } returns true
            assertTrue(repository.reopenConflictedEvidenceSubmission("WO-1", "C-1"))

            prepareGps(remote().copy(taskKind = "pole_gps_update", allowedActions = emptyList()))
            assertFalse(repository.reopenConflictedEvidenceSubmission("WO-1", "C-1"))
            coEvery { api.detail("WO-1") } throws IOException("offline")
            assertFalse(repository.reopenConflictedEvidenceSubmission("WO-1", "C-1"))
            coVerify(exactly = 1) { dao.resolveEvidenceSubmission(any(), any(), any(), any(), any()) }
        }

    @Test
    fun `an inspection compares every outcome even when the note is identical`() {
        val inspection =
            remote("done").copy(
                taskKind = "inspection",
                faults =
                    listOf(
                        WorkOrderFaultDetailDto(
                            "F-1",
                            location = WorkOrderFaultLocationDto(10.0, 106.0),
                            faultType = "lamp_out",
                            faultStatus = "detected",
                            severity = "high",
                            inspectionOutcome = "fault_absent",
                        ),
                    ),
            )
        val matching = report.copy(faultOutcomesJson = """[{"fault_id":"F-1","outcome":"fault_absent"}]""")
        assertTrue(inspection.holdsReportOf(matching))
        assertFalse(
            inspection.holdsReportOf(
                report.copy(faultOutcomesJson = """[{"fault_id":"F-1","outcome":"fault_present"}]"""),
            ),
        )
        assertFalse(inspection.holdsReportOf(report))
        assertFalse(inspection.holdsReportOf(report.copy(faultOutcomesJson = "invalid")))
    }
}
