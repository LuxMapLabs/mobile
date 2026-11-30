package com.luxmap.feature.workorder.ui.detail

import com.luxmap.feature.workorder.data.FeederRepairError

enum class FeederRepairAvailability {
    HIDDEN,
    AVAILABLE,
    NEEDS_CONNECTION,
    START_NOT_SENT,
    REPORT_SUBMITTED,
}

internal fun WorkOrderDetailUiState.Success.feederRepairAvailability(): FeederRepairAvailability =
    when {
        detail.taskKind != "repair" || detail.woStatus != "in_progress" -> FeederRepairAvailability.HIDDEN
        justSubmitted || hasActiveLocalCompletion() -> FeederRepairAvailability.REPORT_SUBMITTED
        detail.startPendingSync -> FeederRepairAvailability.START_NOT_SENT
        !isOnline -> FeederRepairAvailability.NEEDS_CONNECTION
        else -> FeederRepairAvailability.AVAILABLE
    }

internal fun WorkOrderDetailUiState.Success.feederRepairClosed(): Boolean =
    detail.taskKind == "repair" &&
        (
            detail.woStatus in setOf("done", "verified", "cancelled") ||
                feederRepairAvailability() == FeederRepairAvailability.REPORT_SUBMITTED
        )

internal fun FeederRepairAvailability.message(): String? =
    when (this) {
        FeederRepairAvailability.HIDDEN, FeederRepairAvailability.AVAILABLE -> null
        FeederRepairAvailability.NEEDS_CONNECTION -> "Cần có mạng để báo bắt đầu hoặc kết thúc sửa mạch."
        FeederRepairAvailability.START_NOT_SENT -> "Chờ lệnh gửi lên máy chủ rồi mới báo sửa mạch được."
        FeederRepairAvailability.REPORT_SUBMITTED ->
            "Đã nộp báo cáo. Máy chủ tự kết thúc sửa mạch khi nhận báo cáo."
    }

internal fun FeederRepairError.message(): String =
    when (this) {
        FeederRepairError.NO_CONNECTION -> "Mất kết nối, chưa rõ máy chủ đã nhận chưa. Bấm lại khi có mạng."
        FeederRepairError.NO_FEEDER -> "Sự cố trong lệnh chưa gắn với mạch điện nào."
        FeederRepairError.ALREADY_REPAIRING -> "Mạch này đang được sửa trong một lệnh khác."
        FeederRepairError.NOT_STARTED -> "Máy chủ chưa ghi nhận bắt đầu sửa mạch này."
        FeederRepairError.NOT_IN_PROGRESS -> "Lệnh không còn ở trạng thái đang thực hiện. Hãy tải lại lệnh."
        FeederRepairError.NO_ACCESS -> "Lệnh không còn được giao cho bạn."
        FeederRepairError.UNKNOWN -> "Không gửi được. Vui lòng thử lại."
    }
