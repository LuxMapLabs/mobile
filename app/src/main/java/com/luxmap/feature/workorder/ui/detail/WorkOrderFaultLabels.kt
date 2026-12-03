package com.luxmap.feature.workorder.ui.detail

fun faultTypeLabel(value: String): String =
    when (value) {
        "lamp_out" -> "Đèn tắt"
        "lamp_dim" -> "Đèn mờ"
        "segment_outage" -> "Mất điện cả tuyến"
        "node_offline" -> "Mất kết nối cảm biến"
        "runtime_decline" -> "Suy giảm thời gian chiếu sáng"
        "no_light_output" -> "Mất tín hiệu ánh sáng"
        "voltage_anomaly" -> "Điện áp bất thường"
        "iot_hardware_fault" -> "Lỗi phần cứng IoT"
        else -> value
    }

fun inspectionOutcomeLabel(value: String): String =
    when (value) {
        "fault_present" -> "Xác nhận có sự cố"
        "fault_absent" -> "Không phát hiện sự cố"
        "inconclusive" -> "Chưa xác định"
        else -> value
    }
