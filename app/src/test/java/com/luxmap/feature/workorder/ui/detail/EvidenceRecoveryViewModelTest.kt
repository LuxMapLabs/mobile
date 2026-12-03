package com.luxmap.feature.workorder.ui.detail

import com.luxmap.feature.workorder.data.EvidenceReconciliation
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import io.mockk.coEvery
import io.mockk.coVerify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EvidenceRecoveryViewModelTest {
    @get:Rule
    val main = DetailMainDispatcherRule()

    @Test
    fun `reconciliation asks for confirmation before reopening the preserved draft`() =
        runTest {
            val fixture = DetailViewModelFixture()
            val report = LocalWorkOrderCompletionEntity("W", "Đã sửa bóng đèn", null, null, "C-1", "conflict")
            fixture.completion.value = report
            coEvery { fixture.completions.reconcileEvidenceSubmission("W") } returns
                EvidenceReconciliation.CanReopen("C-1")
            val vm = fixture.create(fixture.detail("repair"))
            advanceUntilIdle()

            vm.recoverEvidenceSubmission(false)
            advanceUntilIdle()
            val reconciled = vm.uiState.value as WorkOrderDetailUiState.Success
            assertEquals(EvidenceReconciliation.CanReopen("C-1"), reconciled.evidenceReconciliation)
            coVerify(exactly = 0) { fixture.completions.reopenConflictedEvidenceSubmission(any(), any()) }

            coEvery { fixture.completions.reopenConflictedEvidenceSubmission("W", "C-1") } answers {
                fixture.completion.value = report.copy(submitStatus = "draft")
                true
            }
            vm.recoverEvidenceSubmission(true)
            advanceUntilIdle()
            val reopened = vm.uiState.value as WorkOrderDetailUiState.Success
            assertEquals("draft", reopened.localCompletion?.submitStatus)
            assertEquals(report.reportNote, reopened.reportNote)
            assertFalse(reopened.justSubmitted)
            assertFalse(reopened.isSubmitting)
        }

    @Test
    fun `a repair cannot count a superseded photo as evidence for the next report`() {
        val fixture = DetailViewModelFixture()
        val photo =
            com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity(
                "E-1",
                "W",
                "after",
                "/old.jpg",
                java.time.Instant.EPOCH,
                10.0,
                106.0,
                "superseded",
            )
        val state =
            WorkOrderDetailUiState.Success(
                detail = fixture.detail("repair"),
                reportNote = "Đã sửa bóng đèn",
                localEvidence = listOf(photo),
            )
        assertFalse(state.canSubmit())
    }
}
