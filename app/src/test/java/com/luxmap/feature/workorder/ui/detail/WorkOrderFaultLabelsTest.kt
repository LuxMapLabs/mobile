package com.luxmap.feature.workorder.ui.detail

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkOrderFaultLabelsTest {
    @Test
    fun `fault type labels`() {
        assertEquals("Đèn tắt", faultTypeLabel("lamp_out"))
        assertEquals("Đèn mờ", faultTypeLabel("lamp_dim"))
        assertEquals("Mất điện cả tuyến", faultTypeLabel("segment_outage"))
        assertEquals("Mất kết nối cảm biến", faultTypeLabel("node_offline"))
        assertEquals("Suy giảm thời gian chiếu sáng", faultTypeLabel("runtime_decline"))
        assertEquals("Điện áp bất thường", faultTypeLabel("voltage_anomaly"))
        assertEquals("Dòng điện bất thường", faultTypeLabel("current_anomaly"))
        assertEquals("Lỗi phần cứng IoT", faultTypeLabel("iot_hardware_fault"))
        assertEquals("future_type", faultTypeLabel("future_type"))
    }

    @Test
    fun `inspection outcome labels, with a fallback for an unknown value`() {
        assertEquals("Xác nhận có sự cố", inspectionOutcomeLabel("fault_present"))
        assertEquals("Không phát hiện sự cố", inspectionOutcomeLabel("fault_absent"))
        assertEquals("Chưa xác định", inspectionOutcomeLabel("inconclusive"))
        assertEquals("future_outcome", inspectionOutcomeLabel("future_outcome"))
    }

    @Test
    fun `inspection diagnosis and report status labels`() {
        assertEquals("Lỗi mạch thực tế", inspectionDiagnosisLabel("circuit_fault"))
        assertEquals("IoT đo sai", inspectionDiagnosisLabel("iot_measurement_fault"))
        assertEquals("Đã báo Quản lý", inspectionReportStatusLabel("circuit_fault", "reported"))
        assertEquals("Đã chuyển Admin", inspectionReportStatusLabel("iot_measurement_fault", "reported"))
        assertEquals("Chờ Quản lý xem xét", inspectionReportStatusLabel("iot_measurement_fault", "pending_review"))
        assertEquals("Admin đã hoàn thành", inspectionReportStatusLabel("iot_measurement_fault", "completed"))
        assertEquals("Đã thay thế", inspectionReportStatusLabel("iot_measurement_fault", "superseded"))
    }
}
