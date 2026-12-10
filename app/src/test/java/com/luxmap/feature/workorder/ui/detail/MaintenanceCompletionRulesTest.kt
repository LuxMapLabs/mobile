package com.luxmap.feature.workorder.ui.detail

import com.luxmap.feature.workorder.data.WorkOrderDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MaintenanceCompletionRulesTest {
    private val detail =
        WorkOrderDetail(
            workOrderId = "WO-9",
            title = "Bảo dưỡng tủ chợ",
            woStatus = "in_progress",
            taskKind = "maintenance",
            dueDate = null,
            scheduledDate = null,
            note = null,
            allowedActions = listOf("complete"),
            faults = emptyList(),
        )

    private fun state(note: String) = WorkOrderDetailUiState.Success(detail = detail, reportNote = note)

    @Test
    fun `a maintenance report needs 10 to 2000 characters and nothing else`() {
        assertFalse(state("  ngắn  ").canSubmit())
        assertTrue(state("Đã vệ sinh tủ và siết đầu cốt").canSubmit())
        assertTrue(state("x".repeat(MAX_REPORT_NOTE_LENGTH)).canSubmit())
        assertFalse(state("x".repeat(MAX_REPORT_NOTE_LENGTH + 1)).canSubmit())
    }

    @Test
    fun `a failed maintenance report can be sent again or edited, a conflict is reconciled`() {
        assertEquals(
            listOf(CompletionRecovery.RESEND, CompletionRecovery.EDIT_REPORT),
            completionRecoveryActions("maintenance", listOf("synced"), photoMissingOnServer = false),
        )
        assertEquals(
            listOf(CompletionRecovery.RECONCILE),
            completionRecoveryActions(
                "maintenance",
                emptyList(),
                photoMissingOnServer = false,
                submissionStatus = "conflict",
            ),
        )
    }
}
