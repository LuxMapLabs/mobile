package com.luxmap.feature.workorder.ui.detail

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.luxmap.core.common.DateFormatUtils
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.SyncStatus
import com.luxmap.core.theme.WorkOrderStatus
import com.luxmap.core.theme.WorkOrderTaskKind
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.theme.icon
import com.luxmap.core.theme.workOrderStatusFromWire
import com.luxmap.core.theme.workOrderTaskKindFromWire
import com.luxmap.feature.workorder.data.WorkOrderDetail
import java.time.LocalDate

internal data class WorkOrderCtaState(
    val text: String,
    val icon: ImageVector,
    val enabled: Boolean,
    val onClick: () -> Unit,
    val hint: String? = null,
    val hintColor: Color? = null,
    val progressText: String? = null,
    val progressSegments: List<Boolean>? = null,
    val requiresConfirmation: Boolean = false,
)

internal fun isReturnedForRework(state: WorkOrderDetailUiState.Success): Boolean =
    !state.justSubmitted &&
        (state.localCompletion == null || state.localCompletion.submitStatus == "synced") &&
        workOrderStatusFromWire(state.detail.woStatus) == WorkOrderStatus.IN_PROGRESS &&
        !state.detail.reviewNote.isNullOrBlank()

// A cached in-progress snapshot can belong to the round that was just submitted.
// Only a fresh return after that snapshot can unlock the next round in this screen.
internal fun WorkOrderDetailUiState.Success.confirmsNewReturn(latest: WorkOrderDetail): Boolean {
    if (!justSubmitted || localCompletion?.submitStatus != "synced" || latest.isStale ||
        latest.workOrderId != detail.workOrderId || latest.woStatus != "in_progress" ||
        "complete" !in latest.allowedActions || latest.reviewNote.isNullOrBlank()
    ) {
        return false
    }
    return detail.woStatus == "done" || detail.reviewNote.isNullOrBlank() ||
        (latest.updatedAt != null && detail.updatedAt != null && latest.updatedAt != detail.updatedAt)
}

// Single bottom-pinned CTA slot for every state this screen can be in - matches the F09
// redesign mockup, which always pins exactly one button (start/complete/locked/done) instead of
// the old layout's separate inline buttons for each case.
@Composable
internal fun workOrderCtaState(
    state: WorkOrderDetailUiState.Success,
    onStart: () -> Unit,
    onSubmit: () -> Unit,
    today: LocalDate = LocalDate.now(),
): WorkOrderCtaState? {
    val detail = state.detail
    val kind = workOrderTaskKindFromWire(detail.taskKind)
    val scheduleWindow = workOrderScheduleWindow(detail.scheduledDate, today)
    val submitLock = scheduleSubmitLock(scheduleWindow)
    val canSubmitNow = state.canSubmit() && !state.isSubmitting && submitLock == null
    val hint =
        submitHint(
            submitLock = submitLock?.first,
            requirements = state.submissionRequirements().orEmpty(),
            notes = state.submissionNotes(),
            pastScheduleHint = pastScheduleHint(detail.scheduledDate, scheduleWindow),
        )
    return when {
        kind == WorkOrderTaskKind.UNKNOWN -> null
        "start" in detail.allowedActions && scheduleWindow.canActOnSchedule &&
            detail.cancellationRequestStatus == "pending" ->
            WorkOrderCtaState(
                text = "Bắt đầu",
                icon = Icons.Rounded.Lock,
                enabled = false,
                onClick = {},
                hint = "Đang chờ duyệt yêu cầu hủy",
                hintColor = SyncStatus.QUEUED_ONLINE.badgeColors().text,
            )
        "start" in detail.allowedActions && scheduleWindow.canActOnSchedule ->
            WorkOrderCtaState(
                text = "Bắt đầu",
                icon = Icons.Rounded.PlayArrow,
                enabled = !state.isStarting,
                onClick = onStart,
                hint = pastScheduleHint(detail.scheduledDate, scheduleWindow),
                hintColor = LuxTheme.colors.dueToday,
            )
        // Only reached before the window opens: canActOnSchedule stays true once it has.
        "start" in detail.allowedActions ->
            WorkOrderCtaState(
                text = "Bắt đầu",
                icon = Icons.Rounded.Lock,
                enabled = false,
                onClick = {},
                hint = "Mở vào " + DateFormatUtils.formatPlainDate(scheduleWindow.unlocksOn.toString()),
                hintColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        "complete" in detail.allowedActions && state.hasActiveLocalCompletion() ->
            WorkOrderCtaState(
                text = submissionStatusText(state.syncStatus()),
                icon = Icons.Rounded.HourglassTop,
                enabled = false,
                onClick = {},
            )
        "complete" in detail.allowedActions && kind == WorkOrderTaskKind.REPAIR ->
            WorkOrderCtaState(
                text = "Hoàn thành lệnh",
                icon = if (canSubmitNow) Icons.Rounded.Check else Icons.Rounded.Lock,
                enabled = canSubmitNow,
                onClick = onSubmit,
                hint = hint,
                hintColor = submitLock?.second ?: LuxTheme.colors.dueToday,
                requiresConfirmation = true,
            )
        "complete" in detail.allowedActions && kind == WorkOrderTaskKind.INSPECTION -> {
            val recordedCount = detail.faults.count { state.faultOutcomes.containsKey(it.faultId) }
            WorkOrderCtaState(
                text = "Nộp báo cáo kiểm tra",
                icon = if (canSubmitNow) Icons.Rounded.Send else Icons.Rounded.Lock,
                enabled = canSubmitNow,
                onClick = onSubmit,
                hint = hint,
                hintColor = submitLock?.second ?: LuxTheme.colors.dueToday,
                progressText = "$recordedCount/${detail.faults.size} sự cố đã có kết quả",
                progressSegments = detail.faults.map { state.faultOutcomes.containsKey(it.faultId) },
                requiresConfirmation = true,
            )
        }
        "complete" in detail.allowedActions && kind == WorkOrderTaskKind.MAINTENANCE ->
            WorkOrderCtaState(
                text = "Hoàn thành bảo dưỡng",
                icon = if (canSubmitNow) Icons.Rounded.Check else Icons.Rounded.Lock,
                enabled = canSubmitNow,
                onClick = onSubmit,
                hint = hint,
                hintColor = submitLock?.second ?: LuxTheme.colors.dueToday,
                requiresConfirmation = true,
            )
        "complete" in detail.allowedActions && kind == WorkOrderTaskKind.POLE_GPS_UPDATE -> {
            val summary = state.poleGpsReportSummary()
            WorkOrderCtaState(
                text = "Nộp báo cáo",
                icon = if (canSubmitNow) Icons.Rounded.Send else Icons.Rounded.Lock,
                enabled = canSubmitNow,
                onClick = onSubmit,
                hint = hint,
                hintColor = submitLock?.second ?: LuxTheme.colors.dueToday,
                progressText = "${summary.includedCount}/${summary.assignedPoleIds.size} cột trong báo cáo",
                progressSegments = summary.assignedPoleIds.map(summary::isReady),
                requiresConfirmation = true,
            )
        }
        workOrderStatusFromWire(detail.woStatus) == WorkOrderStatus.DONE && "start" !in detail.allowedActions ->
            WorkOrderCtaState(
                text = submissionStatusText(SyncStatus.DONE),
                icon = Icons.Rounded.HourglassTop,
                enabled = false,
                onClick = {},
                hint = "Chờ Quản lý duyệt",
                hintColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        else -> null
    }
}

// A late work order stays workable; the engineer just sees that it is late.
internal fun pastScheduleHint(
    scheduledDate: String?,
    window: WorkOrderScheduleWindow,
): String? =
    if (window.isPastSchedule && scheduledDate != null) {
        "Đã quá lịch " + DateFormatUtils.formatPlainDate(scheduledDate) + ", vẫn làm tiếp được"
    } else {
        null
    }

@Composable
private fun scheduleSubmitLock(window: WorkOrderScheduleWindow): Pair<String, Color>? =
    when {
        window.submitOpensOn != null ->
            "Nộp được từ " + DateFormatUtils.formatPlainDate(window.submitOpensOn.toString()) to
                MaterialTheme.colorScheme.onSurfaceVariant
        else -> null
    }
