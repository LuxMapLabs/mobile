package com.luxmap.feature.workorder.data

import com.luxmap.feature.workorder.data.dto.CompleteWorkOrderRequestDto
import com.luxmap.feature.workorder.data.dto.FaultOutcomeRequestDto
import com.luxmap.feature.workorder.data.dto.WorkOrderDetailDto
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkOrderIotDtoTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun decode(metadata: String): WorkOrderFaultDetail =
        json.decodeFromString<WorkOrderDetailDto>(
            """{"work_order_id":"WO-1","title":"IoT","task_kind":"inspection","wo_status":"assigned",
            "faults":[{"fault_id":"FAULT-1","pole_id":null,"location":{"lat":10.97,"lng":106.49},
            "fault_type":"voltage_anomaly","fault_status":"detected","severity":"high"$metadata}]}""",
        ).toWorkOrderDetail().faults.single()

    @Test
    fun `IoT metadata survives decoding and domain mapping without a pole`() {
        val fault =
            decode(
                ""","origin_node_id":"NODE-004","feeder_id":"FDR-001","cabinet_id":"CAB-001",
                "iot_anomaly_code":"voltage_loss"""",
            )
        assertEquals("NODE-004", fault.originNodeId)
        assertEquals("FDR-001", fault.feederId)
        assertEquals("CAB-001", fault.cabinetId)
        assertEquals("voltage_loss", fault.iotAnomalyCode)
        assertTrue(fault.isElectricalIot())
        assertNull(fault.poleId)
        assertEquals(10.97, fault.lat, 0.0)
        assertEquals(106.49, fault.lng, 0.0)
    }

    @Test
    fun `old cached responses and explicit null metadata remain readable`() {
        listOf("", ""","origin_node_id":null,"feeder_id":null,"cabinet_id":null,"iot_anomaly_code":null""").forEach {
            val fault = decode(it)
            assertNull(fault.originNodeId)
            assertNull(fault.feederId)
            assertNull(fault.cabinetId)
            assertNull(fault.iotAnomalyCode)
            assertFalse(fault.isElectricalIot())
        }
    }

    @Test
    fun `inspection_reports decode with reported completed and superseded history`() {
        val detail =
            json.decodeFromString<WorkOrderDetailDto>(
                """{"work_order_id":"WO-1","title":"IoT","task_kind":"inspection","wo_status":"done",
                "faults":[],
                "inspection_reports":[
                  {"report_id":"04e01d57-50d1-43fa-82a5-7d932ba8d543","work_order_id":"WO-1",
                   "fault_id":"FAULT-0035","revision":1,"commune_id":"COM-070",
                   "diagnosis":"iot_measurement_fault","diagnosis_note":"IoT đo sai.",
                   "status":"superseded","reported_by":"USR-1","reported_at":"2026-12-18T08:00:00Z",
                   "server_id":null,"node_id":"NODE-004","feeder_id":"FDR-009","cabinet_id":"CAB-011",
                   "anomaly_code":"current_drop","superseded_at":"2026-12-18T09:00:00Z",
                   "completed_at":"2026-12-18T08:30:00Z","completed_by":"ADM-1",
                   "completion_note":"Đã hiệu chuẩn INA226.","evidence_url":"/api/v1/work-orders/WO-1/evidence"}
                ]}""",
            ).toWorkOrderDetail()
        val report = detail.inspectionReports.single()
        assertEquals("04e01d57-50d1-43fa-82a5-7d932ba8d543", report.reportId)
        assertEquals(1, report.revision)
        assertEquals("iot_measurement_fault", report.diagnosis)
        assertEquals("superseded", report.status)
        assertEquals("ADM-1", report.completedBy)
        assertEquals("Đã hiệu chuẩn INA226.", report.completionNote)
        assertNull(report.serverId)
    }

    @Test
    fun `fault_outcomes serialization includes diagnosis only when non-null`() {
        val request =
            CompleteWorkOrderRequestDto(
                reportNote = "Đã kiểm tra hiện trường.",
                faultOutcomes =
                    listOf(
                        FaultOutcomeRequestDto(
                            faultId = "FAULT-1",
                            outcome = "fault_present",
                            diagnosis = "circuit_fault",
                            diagnosisNote = "Đứt dây.",
                        ),
                        FaultOutcomeRequestDto(
                            faultId = "FAULT-2",
                            outcome = "inconclusive",
                        ),
                    ),
            )
        val encoded = json.parseToJsonElement(json.encodeToString(request)).jsonObject
        val items = encoded.getValue("fault_outcomes").jsonArray
        val first = items[0].jsonObject
        val second = items[1].jsonObject
        assertEquals("circuit_fault", first.getValue("diagnosis").jsonPrimitive.content)
        assertEquals("Đứt dây.", first.getValue("diagnosis_note").jsonPrimitive.content)
        assertFalse("diagnosis" in second)
        assertFalse("diagnosis_note" in second)
    }
}
