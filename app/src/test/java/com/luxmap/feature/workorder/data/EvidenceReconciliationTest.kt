package com.luxmap.feature.workorder.data

import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.security.TokenStore
import com.luxmap.core.sync.SyncQueueEntity
import com.luxmap.feature.workorder.data.dao.WorkOrderCompletionDao
import com.luxmap.feature.workorder.data.dto.WorkOrderDetailDto
import com.luxmap.feature.workorder.data.dto.WorkOrderFaultDetailDto
import com.luxmap.feature.workorder.data.dto.WorkOrderFaultLocationDto
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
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
        )

    init {
        coEvery { tokens.identitySessionId() } answers { session }
        coEvery { tokens.cachedUserId() } returns "U-1"
        coEvery { dao.completionByWorkOrderId("WO-1") } returns report
        coEvery { dao.submissionOperation("C-1", "complete_work_order") } returns operation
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
