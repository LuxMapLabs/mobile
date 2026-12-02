package com.luxmap.feature.workorder.ui.detail

import com.luxmap.core.theme.SyncStatus
import com.luxmap.core.theme.WorkOrderStatus
import com.luxmap.core.theme.label
import com.luxmap.core.theme.workOrderStatusFromWire
import com.luxmap.feature.workorder.data.WorkOrderDetail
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
): WorkOrderMessages {
    val status = workOrderStatusFromWire(detail.woStatus)
    val isPastSchedule = workOrderScheduleWindow(detail.scheduledDate, today).isPastSchedule
    val candidates = mutableListOf<WorkOrderMessage>()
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
    val isSurvey = detail.taskKind == "survey"
    if (syncFailed) candidates += submittedMessage(syncStatus, isSurvey)
    if (isPastSchedule && status == WorkOrderStatus.IN_PROGRESS) {
        candidates +=
            WorkOrderMessage(
                title = "Đã quá lịch",
                body = "Bạn vẫn làm và nộp báo cáo được. Quản lý sẽ thấy phiếu này trễ lịch.",
                tone = WorkOrderMessageTone.WARNING,
            )
    }
    if (isPastSchedule && status == WorkOrderStatus.ASSIGNED) {
        candidates +=
            WorkOrderMessage(
                title = "Đã quá lịch",
                body = "Bạn vẫn bắt đầu được. Quản lý sẽ thấy phiếu này trễ lịch.",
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
        candidates += submittedMessage(syncStatus, isSurvey)
    }

    val prominent = candidates.firstOrNull()
    val notes = mutableListOf<WorkOrderNote>()
    candidates.drop(1).forEach { message ->
        notes += WorkOrderNote(label = message.title, text = message.body.orEmpty())
    }
    if (reviewNote != null && status != WorkOrderStatus.IN_PROGRESS) {
        notes += WorkOrderNote(label = "Ghi chú duyệt", text = reviewNote)
    }
    detail.note?.takeIf { it.isNotBlank() }?.let {
        notes += WorkOrderNote(label = "Ghi chú giao việc", text = it)
    }
    return WorkOrderMessages(prominent = prominent, notes = notes, showOffline = !isOnline)
}

private fun submittedMessage(
    syncStatus: SyncStatus?,
    isSurvey: Boolean,
): WorkOrderMessage =
    when (syncStatus) {
        null, SyncStatus.DONE ->
            WorkOrderMessage(
                title = "Đã nộp báo cáo",
                body = "Đang chờ Quản lý duyệt.",
                tone = WorkOrderMessageTone.INFO,
            )
        SyncStatus.FAILED, SyncStatus.CONFLICT ->
            WorkOrderMessage(
                title = "Báo cáo chưa gửi được",
                body = "${syncStatus.label()}. Báo cáo vẫn được lưu trên thiết bị.",
                tone = WorkOrderMessageTone.WARNING,
            )
        SyncStatus.QUEUED_OFFLINE, SyncStatus.QUEUED_ONLINE, SyncStatus.SYNCING ->
            WorkOrderMessage(
                title = if (isSurvey) "Báo cáo đang chờ gửi" else "Đã nộp báo cáo",
                body = "${syncStatus.label()}. Quản lý sẽ duyệt sau khi đồng bộ.",
                tone = WorkOrderMessageTone.INFO,
            )
    }
