package com.luxmap.feature.workorder.ui.detail

import com.luxmap.feature.workorder.data.DIAGNOSIS_CIRCUIT_FAULT
import com.luxmap.feature.workorder.data.DIAGNOSIS_IOT_MEASUREMENT_FAULT

fun faultTypeLabel(value: String): String =
    when (value) {
        "lamp_out" -> "Đèn tắt"
        "lamp_dim" -> "Đèn mờ"
        "segment_outage" -> "Mất điện cả tuyến"
        "node_offline" -> "Mất kết nối cảm biến"
        "runtime_decline" -> "Suy giảm thời gian chiếu sáng"
        "no_light_output" -> "Mất tín hiệu ánh sáng"
        "voltage_anomaly" -> "Điện áp bất thường"
        "current_anomaly" -> "Dòng điện bất thường"
        "iot_hardware_fault" -> "Lỗi phần cứng IoT"
        else -> value
    }

fun iotAnomalyLabel(code: String): String =
    when (code) {
        "current_drop" -> "Dòng điện sụt giảm"
        "current_when_off" -> "Có dòng khi đèn tắt"
        "voltage_loss" -> "Mất điện áp"
        "voltage_deviation" -> "Điện áp lệch chuẩn"
        else -> code
    }

fun inspectionOutcomeLabel(value: String): String =
    when (value) {
        "fault_present" -> "Xác nhận có sự cố"
        "fault_absent" -> "Không phát hiện sự cố"
        "inconclusive" -> "Chưa xác định"
        else -> value
    }

fun inspectionDiagnosisLabel(diagnosis: String): String =
    when (diagnosis) {
        DIAGNOSIS_CIRCUIT_FAULT -> "Lỗi mạch thực tế"
        DIAGNOSIS_IOT_MEASUREMENT_FAULT -> "IoT đo sai"
        else -> diagnosis
    }

fun inspectionReportStatusLabel(
    diagnosis: String,
    status: String,
): String =
    when (status) {
        "completed" -> "Admin đã hoàn thành"
        "superseded" -> "Đã thay thế"
        "pending_review" -> "Chờ Quản lý xem xét"
        "reported" ->
            if (diagnosis == DIAGNOSIS_IOT_MEASUREMENT_FAULT) "Đã chuyển Admin" else "Đã báo Quản lý"
        else -> status
    }
