package com.luxmap.feature.workorder.ui.detail

import com.luxmap.core.theme.SyncStatus
import com.luxmap.core.theme.WorkOrderStatus
import com.luxmap.core.theme.WorkOrderTaskKind
import com.luxmap.core.theme.label
import com.luxmap.core.theme.workOrderStatusFromWire
import com.luxmap.core.theme.workOrderTaskKindFromWire
import com.luxmap.feature.workorder.data.WorkOrderDetail
import com.luxmap.feature.workorder.data.sync.FAULT_ADMIN_NO_RECIPIENT
import java.time.LocalDate

enum class WorkOrderMessageTone { ERROR, WARNING, NEUTRAL, INFO }

data class WorkOrderMessage(
    val title: String,
    val body: String?,
    val tone: WorkOrderMessageTone,
)

data class WorkOrderNote(
    val label: String,
    val text: String,
    val important: Boolean = false,
)

data class WorkOrderMessages(
    val prominent: WorkOrderMessage?,
    val notes: List<WorkOrderNote>,
    val showOffline: Boolean,
)

fun workOrderMessages(
    detail: WorkOrderDetail,
    hasActiveLocalCompletion: Boolean,
    syncStatus: SyncStatus?,
    isOnline: Boolean,
    today: LocalDate,
    unsentReportNote: String? = null,
    submissionError: String? = null,
): WorkOrderMessages {
    val status = workOrderStatusFromWire(detail.woStatus)
    val isPastSchedule = workOrderScheduleWindow(detail.scheduledDate, today).isPastSchedule
    val candidates = mutableListOf<WorkOrderMessage>()
    if (status == WorkOrderStatus.CANCELLED && unsentReportNote != null) {
        candidates +=
            WorkOrderMessage(
                title = "Quản lý đã hủy lệnh này",
                body =
                    "Báo cáo lưu trên máy không gửi được nữa. Liên hệ Quản lý nếu cần. " +
                        "Nội dung đã lưu: \"$unsentReportNote\"",
                tone = WorkOrderMessageTone.WARNING,
            )
    }
    if (detail.startPendingSync) {
        candidates +=
            WorkOrderMessage(
                title = "Đã bắt đầu khi không có mạng",
                body = "Ảnh và báo cáo được lưu trên máy, tự gửi khi có mạng trở lại.",
                tone = WorkOrderMessageTone.INFO,
            )
    }
    if (detail.startFailed) {
        candidates +=
            WorkOrderMessage(
                title = "Chưa gửi được lệnh Bắt đầu",
                body = "Ảnh và báo cáo vẫn còn trên máy. Bấm Bắt đầu hoặc Gửi lại báo cáo để gửi lại.",
                tone = WorkOrderMessageTone.WARNING,
            )
    }
    val syncFailed = hasActiveLocalCompletion && syncStatus in setOf(SyncStatus.FAILED, SyncStatus.CONFLICT)
    if (syncFailed) candidates += submittedMessage(syncStatus, submissionError)
    if (isPastSchedule && status == WorkOrderStatus.IN_PROGRESS) {
        candidates +=
            WorkOrderMessage(
                title = "Đã quá lịch",
                body = "Bạn vẫn làm và nộp báo cáo được. Quản lý sẽ thấy lệnh này trễ lịch.",
                tone = WorkOrderMessageTone.WARNING,
            )
    }
    if (isPastSchedule && status == WorkOrderStatus.ASSIGNED) {
        val isSurvey = workOrderTaskKindFromWire(detail.taskKind) == WorkOrderTaskKind.SURVEY
        candidates +=
            WorkOrderMessage(
                title = if (isSurvey) "Đã qua lịch khảo sát" else "Đã qua lịch",
                body = "Bạn vẫn có thể bắt đầu.",
                tone = WorkOrderMessageTone.WARNING,
            )
    }
    val reviewNote = detail.reviewNote?.takeIf { it.isNotBlank() }
    if (reviewNote != null && status == WorkOrderStatus.IN_PROGRESS) {
        candidates +=
            WorkOrderMessage(
                title = "Quản lý yêu cầu bổ sung",
                body = reviewNote,
                tone = WorkOrderMessageTone.WARNING,
            )
    }
    when (detail.cancellationRequestStatus) {
        "rejected" ->
            candidates +=
                WorkOrderMessage(
                    title = "Yêu cầu hủy bị từ chối",
                    body = detail.cancellationRejectNote?.takeIf { it.isNotBlank() },
                    tone = WorkOrderMessageTone.WARNING,
                )
        "pending" ->
            candidates +=
                WorkOrderMessage(
                    title = "Đã gửi yêu cầu hủy",
                    body = "Đang chờ Quản lý duyệt. Chưa thể bắt đầu lệnh.",
                    tone = WorkOrderMessageTone.NEUTRAL,
                )
    }
    if (!syncFailed && (hasActiveLocalCompletion || status == WorkOrderStatus.DONE)) {
        candidates += submittedMessage(syncStatus ?: SyncStatus.DONE.takeIf { status == WorkOrderStatus.DONE })
    }

    val prominent = candidates.firstOrNull()
    val notes = mutableListOf<WorkOrderNote>()
    candidates.drop(1).forEach { message ->
        notes +=
            WorkOrderNote(
                label = message.title,
                text = message.body.orEmpty(),
                important = message.tone == WorkOrderMessageTone.WARNING,
            )
    }
    if (reviewNote != null && status != WorkOrderStatus.IN_PROGRESS) {
        val label = if (status == WorkOrderStatus.CANCELLED) "Lý do hủy" else "Ghi chú duyệt"
        notes += WorkOrderNote(label = label, text = reviewNote)
    }
    detail.note?.takeIf { it.isNotBlank() }?.let {
        notes += WorkOrderNote(label = "Ghi chú giao việc", text = it)
    }
    return WorkOrderMessages(prominent = prominent, notes = notes, showOffline = !isOnline)
}

internal fun submissionStatusText(syncStatus: SyncStatus?): String =
    when (syncStatus) {
        SyncStatus.DONE -> "Đã gửi báo cáo chờ Quản lý duyệt"
        SyncStatus.SYNCING -> "Đang đồng bộ báo cáo"
        SyncStatus.FAILED -> "Báo cáo chưa gửi được"
        SyncStatus.CONFLICT -> "Báo cáo có xung đột"
        else -> "Báo cáo đang chờ gửi"
    }

private fun submittedMessage(
    syncStatus: SyncStatus?,
    submissionError: String? = null,
): WorkOrderMessage =
    WorkOrderMessage(
        title = submissionStatusText(syncStatus),
        body =
            when {
                syncStatus == SyncStatus.FAILED && submissionError == FAULT_ADMIN_NO_RECIPIENT ->
                    "Hệ thống chưa có Quản trị viên hoạt động để tiếp nhận báo cáo IoT đo sai. " +
                        "Báo cáo vẫn được lưu trên thiết bị — hãy thử gửi lại sau hoặc liên hệ Quản lý."
                syncStatus == SyncStatus.DONE -> null
                syncStatus == SyncStatus.SYNCING -> "Đang gửi báo cáo lên hệ thống."
                syncStatus == SyncStatus.CONFLICT -> "Cần đối chiếu với máy chủ. Báo cáo vẫn được lưu trên thiết bị."
                syncStatus == SyncStatus.FAILED -> "${syncStatus.label()}. Báo cáo vẫn được lưu trên thiết bị."
                syncStatus == null -> "Báo cáo đã được lưu trên thiết bị và sẽ gửi khi có kết nối."
                else -> "${syncStatus.label()}. Quản lý sẽ duyệt sau khi đồng bộ."
            },
        tone =
            when (syncStatus) {
                SyncStatus.FAILED, SyncStatus.CONFLICT -> WorkOrderMessageTone.WARNING
                else -> WorkOrderMessageTone.INFO
            },
    )
