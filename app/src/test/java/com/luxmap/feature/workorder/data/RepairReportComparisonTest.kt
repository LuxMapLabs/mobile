package com.luxmap.feature.workorder.data

import com.luxmap.feature.workorder.data.dto.FixtureChangeRequestDto
import com.luxmap.feature.workorder.data.dto.WorkOrderDetailDto
import com.luxmap.feature.workorder.data.dto.WorkOrderFixtureChangeDto
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.sync.CompletionSyncPayload
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepairReportComparisonTest {
    private val completion =
        LocalWorkOrderCompletionEntity("WO-1", "Đã thay bộ đèn cột 1", null, null, "C-1", "pending")
    private val sent =
        listOf(
            FixtureChangeRequestDto(
                "P-1",
                "replaced",
                replacedOn = "2026-12-11",
                manufacturer = "Philips",
                lampWatt = 60,
                lampCount = 1,
            ),
        )
    private val remote =
        WorkOrderDetailDto(
            workOrderId = "WO-1",
            title = "t",
            taskKind = "repair",
            woStatus = "done",
            reportNote = "Đã thay bộ đèn cột 1",
            fixtureChanges =
                listOf(
                    WorkOrderFixtureChangeDto(
                        "P-1",
                        "replaced",
                        replacedOn = "2026-12-11",
                        manufacturer = "Philips",
                        lampWatt = 60,
                        lampCount = 2,
                        oldFixtureId = "FX-1",
                    ),
                ),
        )

    @Test
    fun `treats a server report with different fixture changes as not received`() {
        val payload = CompletionSyncPayload("WO-1", fixtureChanges = sent)
        assertFalse(remote.holdsReportOf(completion, payload))
        val same = remote.copy(fixtureChanges = listOf(remote.fixtureChanges[0].copy(lampCount = 1)))
        assertTrue(same.holdsReportOf(completion, payload))
    }

    @Test
    fun `a report without fixture changes keeps the old comparison`() {
        assertTrue(remote.holdsReportOf(completion, CompletionSyncPayload("WO-1")))
    }
}
