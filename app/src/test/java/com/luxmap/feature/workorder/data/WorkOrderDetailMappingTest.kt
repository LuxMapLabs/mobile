package com.luxmap.feature.workorder.data

import com.luxmap.feature.workorder.data.dto.FixtureChangeRequestDto
import com.luxmap.feature.workorder.data.dto.WorkOrderDetailDto
import com.luxmap.feature.workorder.data.dto.WorkOrderFaultDetailDto
import com.luxmap.feature.workorder.data.dto.WorkOrderFaultLocationDto
import com.luxmap.feature.workorder.data.dto.asRequest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class WorkOrderDetailMappingTest {
    @Test
    fun `maps every top-level field and flattens fault location into lat-lng`() {
        val dto =
            WorkOrderDetailDto(
                workOrderId = "WO-1",
                title = "Sửa đèn tuyến A",
                taskKind = "repair",
                woStatus = "assigned",
                dueDate = "2026-10-10",
                scheduledDate = "2026-10-09",
                note = "Ưu tiên xử lý trước mưa",
                allowedActions = listOf("start"),
                faults =
                    listOf(
                        WorkOrderFaultDetailDto(
                            faultId = "FAULT-1",
                            poleId = "POLE-0047",
                            location = WorkOrderFaultLocationDto(lat = 10.97, lng = 106.49),
                            faultType = "lamp_out",
                            faultStatus = "confirmed",
                            severity = "high",
                            inspectionOutcome = "fault_present",
                        ),
                    ),
            )

        val detail = dto.toWorkOrderDetail()

        assertEquals("WO-1", detail.workOrderId)
        assertEquals("Sửa đèn tuyến A", detail.title)
        assertEquals("repair", detail.taskKind)
        assertEquals("assigned", detail.woStatus)
        assertEquals("2026-10-10", detail.dueDate)
        assertEquals("2026-10-09", detail.scheduledDate)
        assertEquals("Ưu tiên xử lý trước mưa", detail.note)
        assertEquals(listOf("start"), detail.allowedActions)
        val fault = detail.faults.single()
        assertEquals("FAULT-1", fault.faultId)
        assertEquals("POLE-0047", fault.poleId)
        assertTrue(fault.lat == 10.97)
        assertTrue(fault.lng == 106.49)
        assertEquals("lamp_out", fault.faultType)
        assertEquals("confirmed", fault.faultStatus)
        assertEquals("high", fault.severity)
        assertEquals("fault_present", fault.inspectionOutcome)
    }

    @Test
    fun `a fault with no pole_id (a segment-level fault) maps to a null poleId, not a crash`() {
        val dto =
            WorkOrderDetailDto(
                workOrderId = "WO-3",
                title = "Sửa mất điện tuyến C",
                taskKind = "repair",
                woStatus = "assigned",
                dueDate = null,
                scheduledDate = null,
                note = null,
                allowedActions = listOf("start"),
                faults =
                    listOf(
                        WorkOrderFaultDetailDto(
                            faultId = "FAULT-2",
                            poleId = null,
                            location = WorkOrderFaultLocationDto(lat = 10.97, lng = 106.49),
                            faultType = "segment_outage",
                            faultStatus = "confirmed",
                            severity = "critical",
                            inspectionOutcome = null,
                        ),
                    ),
            )

        val fault = dto.toWorkOrderDetail().faults.single()

        assertEquals(null, fault.poleId)
    }

    @Test
    fun `hasLocation is false when lat and lng both come back 0 - the backend's no-coordinate sentinel`() {
        val noLocation =
            WorkOrderFaultDetail(
                faultId = "FAULT-3",
                poleId = null,
                lat = 0.0,
                lng = 0.0,
                faultType = "segment_outage",
                faultStatus = "confirmed",
                severity = "critical",
                inspectionOutcome = null,
            )

        assertTrue(!noLocation.hasLocation())
    }

    @Test
    fun `hasLocation is true for a real coordinate`() {
        val located =
            WorkOrderFaultDetail(
                faultId = "FAULT-1",
                poleId = "POLE-0047",
                lat = 10.97,
                lng = 106.49,
                faultType = "lamp_out",
                faultStatus = "confirmed",
                severity = "high",
                inspectionOutcome = null,
            )

        assertTrue(located.hasLocation())
    }

    @Test
    fun `a survey order has no faults and that maps to an empty list, not a crash`() {
        val dto =
            WorkOrderDetailDto(
                workOrderId = "WO-2",
                title = "Khảo sát tuyến B",
                taskKind = "survey",
                woStatus = "assigned",
                dueDate = null,
                scheduledDate = null,
                note = null,
                allowedActions = emptyList(),
                faults = emptyList(),
            )

        val detail = dto.toWorkOrderDetail()

        assertEquals("survey", detail.taskKind)
        assertTrue(detail.faults.isEmpty())
        assertEquals(null, detail.dueDate)
        assertEquals(null, detail.note)
    }

    @Test
    fun `maps reviewNote, reportNote and materialsUsed when present`() {
        val dto =
            WorkOrderDetailDto(
                workOrderId = "WO-4",
                title = "Sửa đèn tuyến D",
                taskKind = "repair",
                woStatus = "in_progress",
                dueDate = null,
                scheduledDate = null,
                note = null,
                reviewNote = "Chưa đủ ảnh sau, bổ sung thêm",
                reportNote = "Đã thay bóng đèn",
                materialsNote = "2 bóng LED 30W, 1 aptomat 16A",
                materialsUsed = "1 bóng LED 30W",
                allowedActions = listOf("complete"),
                faults = emptyList(),
            )

        val detail = dto.toWorkOrderDetail()

        assertEquals("Chưa đủ ảnh sau, bổ sung thêm", detail.reviewNote)
        assertEquals("Đã thay bóng đèn", detail.reportNote)
        assertEquals("1 bóng LED 30W", detail.materialsUsed)
        assertEquals("2 bóng LED 30W, 1 aptomat 16A", detail.materialsNote)
    }

    @Test
    fun `reviewNote, reportNote and materialsUsed default to null when absent`() {
        val dto =
            WorkOrderDetailDto(
                workOrderId = "WO-5",
                title = "Sửa đèn tuyến E",
                taskKind = "repair",
                woStatus = "assigned",
                dueDate = null,
                scheduledDate = null,
                note = null,
                allowedActions = listOf("start"),
                faults = emptyList(),
            )

        val detail = dto.toWorkOrderDetail()

        assertEquals(null, detail.reviewNote)
        assertEquals(null, detail.reportNote)
        assertEquals(null, detail.materialsUsed)
        assertEquals(null, detail.materialsNote)
    }

    @Test
    fun `maps assigned_at and the fixture changes the server holds`() {
        val dto =
            Json { ignoreUnknownKeys = true }.decodeFromString<WorkOrderDetailDto>(
                """
                {"work_order_id":"WO-1","title":"t","task_kind":"repair","wo_status":"done",
                 "assigned_at":"2026-12-10T02:00:00Z",
                 "fixture_changes":[
                   {"pole_id":"P-1","action":"replaced","replaced_on":"2026-12-11","manufacturer":"Rạng Đông",
                    "lamp_model":null,"lamp_code":"RD-01","lamp_watt":100,"lamp_count":1,"warranty_months":24,
                    "label_photo_missing_reason":null,"note":null,"old_fixture_id":"FX-1","new_fixture_id":null,
                    "fixture_missing":false},
                   {"pole_id":"P-2","action":"repaired_in_place","replaced_on":null,"manufacturer":null,
                    "lamp_model":null,"lamp_code":null,"lamp_watt":null,"lamp_count":null,"warranty_months":null,
                    "label_photo_missing_reason":null,"note":"Siết lại đầu cốt","old_fixture_id":null,
                    "new_fixture_id":null,"fixture_missing":true}
                 ]}
                """.trimIndent(),
            )

        val detail = dto.toWorkOrderDetail()

        assertEquals(Instant.parse("2026-12-10T02:00:00Z"), detail.assignedAt)
        assertEquals(2, detail.fixtureChanges.size)
        assertEquals("replaced", detail.fixtureChanges[0].action)
        assertEquals(24, detail.fixtureChanges[0].warrantyMonths)
        assertTrue(detail.fixtureChanges[1].fixtureMissing)
        assertEquals(
            FixtureChangeRequestDto(
                poleId = "P-1",
                action = "replaced",
                replacedOn = "2026-12-11",
                manufacturer = "Rạng Đông",
                lampCode = "RD-01",
                lampWatt = 100,
                lampCount = 1,
                warrantyMonths = 24,
            ),
            dto.fixtureChanges[0].asRequest(),
        )
    }

    @Test
    fun `an order without fixture_changes maps to an empty list`() {
        val dto =
            Json { ignoreUnknownKeys = true }.decodeFromString<WorkOrderDetailDto>(
                """{"work_order_id":"WO-1","title":"t","task_kind":"repair","wo_status":"in_progress"}""",
            )
        assertEquals(emptyList<WorkOrderFixtureChange>(), dto.toWorkOrderDetail().fixtureChanges)
        assertNull(dto.toWorkOrderDetail().assignedAt)
    }
}
