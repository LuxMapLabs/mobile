package com.luxmap.feature.workorder.ui.detail

import com.luxmap.feature.survey.data.PoleListItem
import com.luxmap.feature.workorder.data.WorkOrderDetail
import com.luxmap.feature.workorder.data.WorkOrderFaultDetail
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import com.luxmap.feature.workorder.repairfixture.data.FixtureChangeAction
import com.luxmap.feature.workorder.repairfixture.data.FixtureDeclaration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class RepairFixtureSubmitGateTest {
    private val today = LocalDate.of(2026, 12, 11)

    private fun fault(
        id: String,
        poleId: String?,
    ) = WorkOrderFaultDetail(id, poleId, 10.0, 106.0, "lamp_out", "in_progress", "high", null)

    private val detail =
        WorkOrderDetail(
            workOrderId = "WO-1",
            title = "Sửa đèn",
            woStatus = "in_progress",
            taskKind = "repair",
            dueDate = null,
            scheduledDate = null,
            note = null,
            allowedActions = listOf("complete"),
            faults = listOf(fault("F-1", "P-1"), fault("F-2", "P-1"), fault("F-3", "P-2"), fault("F-4", null)),
            assignedAt = Instant.parse("2026-12-09T01:00:00Z"),
        )

    private val after =
        LocalWorkOrderEvidenceEntity("A-1", "WO-1", "after", "/f", Instant.EPOCH, 0.0, 0.0, "draft", "P-1")

    private fun state(declarations: List<FixtureDeclaration>) =
        WorkOrderDetailUiState.Success(
            detail = detail,
            localEvidence = listOf(after),
            reportNote = "Đã thay bộ đèn cột 1",
            fixtureDeclarations = declarations,
            orderPoles = listOf(PoleListItem("P-1", 1, null, null, "out", fixtureId = "FX-1")),
            serverLabelPoleIds = setOf("P-1"),
            today = today,
        )

    private val p1 =
        FixtureDeclaration(
            "P-1",
            FixtureChangeAction.REPLACED,
            today,
            manufacturer = "Philips",
            lampWatt = 60,
            lampCount = 1,
        )

    @Test
    fun `fixture poles are the distinct poles of the order's faults`() {
        assertEquals(listOf("P-1", "P-2"), state(emptyList()).fixturePoleIds())
    }

    @Test
    fun `a repair cannot be submitted until every fault pole is declared without problems`() {
        assertFalse(state(listOf(p1)).canSubmit())
        assertFalse(state(listOf(p1, FixtureDeclaration("P-2", FixtureChangeAction.NOT_FIXED))).canSubmit())
        assertTrue(
            state(listOf(p1, FixtureDeclaration("P-2", FixtureChangeAction.NOT_FIXED, note = "Thiếu xe nâng")))
                .canSubmit(),
        )
    }

    @Test
    fun `the context knows the pole's fixture, the assignment day and the label photo`() {
        val context = state(emptyList()).fixtureContext("P-1")
        assertEquals(true, context.hasFixture)
        assertEquals(LocalDate.of(2026, 12, 9), context.assignedOn)
        assertTrue(context.hasLabelPhoto)
        assertNull(state(emptyList()).fixtureContext("P-2").hasFixture)
    }

    @Test
    fun `a local label photo of the pole counts`() {
        val label =
            LocalWorkOrderEvidenceEntity("L-1", "WO-1", "fixture_label", "/l", Instant.EPOCH, 0.0, 0.0, "draft", "P-2")
        val withLabel = state(emptyList()).copy(localEvidence = listOf(after, label))
        assertTrue(withLabel.fixtureContext("P-2").hasLabelPhoto)
    }

    @Test
    fun `an after photo counts only for its own pole`() {
        val unassigned =
            LocalWorkOrderEvidenceEntity("A-2", "WO-1", "after", "/g", Instant.EPOCH, 0.0, 0.0, "draft")
        val withUnassigned = state(emptyList()).copy(localEvidence = listOf(unassigned))
        assertFalse(withUnassigned.fixtureContext("P-1").hasAfterPhoto)
        assertTrue(state(emptyList()).fixtureContext("P-1").hasAfterPhoto)
        assertFalse(state(emptyList()).fixtureContext("P-2").hasAfterPhoto)
        assertTrue(state(emptyList()).copy(serverAfterPoleIds = setOf("P-2")).fixtureContext("P-2").hasAfterPhoto)
    }

    @Test
    fun `a repaired pole without its own after photo blocks submitting`() {
        val repaired = FixtureDeclaration("P-2", FixtureChangeAction.REPAIRED_IN_PLACE)
        assertFalse(state(listOf(p1, repaired)).canSubmit())
        assertTrue(state(listOf(p1, repaired)).copy(serverAfterPoleIds = setOf("P-2")).canSubmit())
    }

    @Test
    fun `photos move to the poles unless every fault pole is not fixed`() {
        val notFixed = { id: String -> FixtureDeclaration(id, FixtureChangeAction.NOT_FIXED, note = "Thiếu xe nâng") }
        assertTrue(state(emptyList()).repairPhotosPerPole())
        assertTrue(state(listOf(notFixed("P-1"))).repairPhotosPerPole())
        assertFalse(state(listOf(notFixed("P-1"), notFixed("P-2"))).repairPhotosPerPole())
        assertFalse(state(emptyList()).copy(detail = detail.copy(faults = emptyList())).repairPhotosPerPole())
    }

    @Test
    fun `a fixture error hides resend`() {
        val failed =
            state(
                listOf(
                    FixtureDeclaration(
                        "P-1",
                        FixtureChangeAction.REPAIRED_IN_PLACE,
                        serverErrorCode = "FIXTURE_CHANGES_REQUIRED",
                    ),
                ),
            )
        assertTrue(failed.hasFixtureServerError())
        assertEquals(
            listOf(CompletionRecovery.EDIT_REPORT),
            completionRecoveryActions(
                "repair",
                listOf("synced"),
                photoMissingOnServer = failed.hasFixtureServerError(),
            ),
        )
    }

    @Test
    fun `an unresolved server error blocks submitting until the pole is saved again`() {
        val note = FixtureDeclaration("P-2", FixtureChangeAction.NOT_FIXED, note = "Thiếu xe nâng")
        assertFalse(state(listOf(p1.copy(serverErrorCode = "LAMP_CODE_TAKEN"), note)).canSubmit())
        assertTrue(state(listOf(p1, note)).canSubmit())
    }

    @Test
    fun `the lock hint names the missing fixture declarations`() {
        val requirements = state(listOf(p1)).submissionRequirements().orEmpty()
        assertEquals("Còn 1 cột chưa khai báo xong", submitHint(null, requirements, emptyList(), null))
    }

    @Test
    fun `per-pole photos fold the photo and declaration items into one pole item`() {
        val labels = state(listOf(p1)).submissionRequirements().orEmpty().map { it.label }
        assertEquals(listOf("Hoàn tất từng cột (1/2)", "Đã ghi chú kết quả (≥ 10 ký tự)"), labels)
    }

    @Test
    fun `a repair without fault poles has no fixture requirement`() {
        val noPoles = state(emptyList()).copy(detail = detail.copy(faults = emptyList()))
        assertEquals(2, noPoles.submissionRequirements()?.size)
    }

    @Test
    fun `the submit summary counts fixed and unfixed poles from the declarations`() {
        val note = FixtureDeclaration("P-2", FixtureChangeAction.NOT_FIXED, note = "Thiếu xe nâng")
        assertEquals(FixtureOutcomeCounts(fixed = 1, notFixed = 1), state(listOf(p1, note)).fixtureOutcomeCounts())
    }

    @Test
    fun `a report the server refused for good hides resend even without a marked pole`() {
        assertTrue(state(emptyList()).copy(submissionError = "FIXTURE_CHANGES_REQUIRED").resendBlocked())
        assertTrue(state(emptyList()).copy(submissionError = "VALIDATION_FAILED").resendBlocked())
        assertFalse(state(emptyList()).copy(submissionError = "HTTP 503").resendBlocked())
        assertFalse(state(emptyList()).resendBlocked())
    }

    @Test
    fun `declarations of poles no longer on the order are dropped before submitting`() {
        val gone = FixtureDeclaration("P-9", FixtureChangeAction.REPAIRED_IN_PLACE)
        assertEquals(listOf("P-9"), state(listOf(p1, gone)).staleFixturePoleIds())
    }
}
