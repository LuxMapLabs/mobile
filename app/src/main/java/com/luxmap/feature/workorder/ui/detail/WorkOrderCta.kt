package com.luxmap.feature.workorder.ui.detail

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.luxmap.core.common.DateFormatUtils
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.SyncStatus
import com.luxmap.core.theme.WorkOrderStatus
import com.luxmap.core.theme.WorkOrderTaskKind
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.theme.workOrderStatusFromWire
import com.luxmap.core.theme.workOrderTaskKindFromWire
import com.luxmap.core.ui.icons.LuxIcons
import com.luxmap.feature.workorder.data.WorkOrderDetail
import java.time.LocalDate

internal data class WorkOrderCtaState(
    val text: String,
    val enabled: Boolean,
    val onClick: () -> Unit,
    val hint: String? = null,
    val hintColor: Color? = null,
    val progressText: String? = null,
    val progressSegments: List<Boolean>? = null,
    val requiresConfirmation: Boolean = false,
    val leadingIcon: ImageVector? = null,
    val isLoading: Boolean = false,
    val loadingText: String? = null,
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

// Single bottom-pinned CTA slot for every state this screen can be in.
// Submitted / synced / closed orders return null so the status stays near the overview
// without repeating a disabled button at the bottom.
@Composable
internal fun workOrderCtaState(
    state: WorkOrderDetailUiState.Success,
    onStart: () -> Unit,
    onSubmit: () -> Unit,
    onJumpToRequirement: (RequirementTarget) -> Unit = {},
    today: LocalDate = state.today,
): WorkOrderCtaState? {
    val detail = state.detail
    val kind = workOrderTaskKindFromWire(detail.taskKind)
    val scheduleWindow = workOrderScheduleWindow(detail.scheduledDate, today)
    val submitLock = scheduleSubmitLock(scheduleWindow)
    val canSubmitNow = state.canSubmitNow(today)
    val requirements = state.submissionRequirements().orEmpty()
    val hint =
        submitHint(
            submitLock = submitLock?.first,
            requirements = requirements,
            notes = state.submissionNotes(),
            pastScheduleHint = pastScheduleHint(detail.scheduledDate, scheduleWindow),
        )
    val startLabel = if (kind == WorkOrderTaskKind.SURVEY) "Bắt đầu khảo sát" else "Bắt đầu"
    return when {
        kind == WorkOrderTaskKind.UNKNOWN -> null
        "start" in detail.allowedActions && scheduleWindow.canActOnSchedule &&
            detail.cancellationRequestStatus == "pending" ->
            WorkOrderCtaState(
                text = startLabel,
                enabled = false,
                onClick = {},
                hint = "Đang chờ duyệt yêu cầu hủy",
                hintColor = SyncStatus.QUEUED_ONLINE.badgeColors().text,
            )
        "start" in detail.allowedActions && scheduleWindow.canActOnSchedule ->
            WorkOrderCtaState(
                text = startLabel,
                enabled = !state.isStarting,
                onClick = onStart,
                leadingIcon = LuxIcons.Play,
                isLoading = state.isStarting,
                loadingText = "Đang bắt đầu…",
            )
        // Only reached before the window opens: canActOnSchedule stays true once it has.
        "start" in detail.allowedActions ->
            WorkOrderCtaState(
                text = startLabel,
                enabled = false,
                onClick = {},
                hint = "Mở vào " + DateFormatUtils.formatPlainDate(scheduleWindow.unlocksOn.toString()),
                hintColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        "complete" in detail.allowedActions && state.hasActiveLocalCompletion() -> null
        "complete" in detail.allowedActions && kind == WorkOrderTaskKind.REPAIR -> {
            val firstMissing = requirements.firstOrNull { !it.met }
            if (submitLock == null && !state.isSubmitting && firstMissing?.target != null &&
                firstMissing.actionLabel != null
            ) {
                WorkOrderCtaState(
                    text = firstMissing.actionLabel,
                    enabled = true,
                    onClick = { onJumpToRequirement(firstMissing.target) },
                    hint = firstMissing.hint,
                    hintColor = LuxTheme.colors.dueToday,
                )
            } else {
                WorkOrderCtaState(
                    text = "Hoàn thành sửa chữa",
                    enabled = canSubmitNow,
                    onClick = onSubmit,
                    hint = hint,
                    hintColor = submitLock?.second ?: LuxTheme.colors.dueToday,
                    requiresConfirmation = true,
                    isLoading = state.isSubmitting,
                    loadingText = "Đang lưu…",
                )
            }
        }
        "complete" in detail.allowedActions && kind == WorkOrderTaskKind.INSPECTION -> {
            val recordedCount = detail.faults.count { state.faultOutcomes.containsKey(it.faultId) }
            WorkOrderCtaState(
                text = "Nộp báo cáo kiểm tra",
                enabled = canSubmitNow,
                onClick = onSubmit,
                hint = hint,
                hintColor = submitLock?.second ?: LuxTheme.colors.dueToday,
                progressText = "$recordedCount/${detail.faults.size} sự cố đã có kết quả",
                progressSegments = detail.faults.map { state.faultOutcomes.containsKey(it.faultId) },
                requiresConfirmation = true,
                isLoading = state.isSubmitting,
                loadingText = "Đang lưu…",
            )
        }
        "complete" in detail.allowedActions && kind == WorkOrderTaskKind.MAINTENANCE ->
            WorkOrderCtaState(
                text = "Hoàn thành bảo dưỡng",
                enabled = canSubmitNow,
                onClick = onSubmit,
                hint = hint,
                hintColor = submitLock?.second ?: LuxTheme.colors.dueToday,
                requiresConfirmation = true,
                isLoading = state.isSubmitting,
                loadingText = "Đang lưu…",
            )
        "complete" in detail.allowedActions && kind == WorkOrderTaskKind.POLE_GPS_UPDATE -> {
            val summary = state.poleGpsReportSummary()
            WorkOrderCtaState(
                text = "Nộp báo cáo",
                enabled = canSubmitNow,
                onClick = onSubmit,
                hint = hint,
                hintColor = submitLock?.second ?: LuxTheme.colors.dueToday,
                progressText = "${summary.includedCount}/${summary.assignedPoleIds.size} cột trong báo cáo",
                progressSegments = summary.assignedPoleIds.map(summary::isReady),
                requiresConfirmation = true,
                isLoading = state.isSubmitting,
                loadingText = "Đang lưu…",
            )
        }
        workOrderStatusFromWire(detail.woStatus) == WorkOrderStatus.DONE && "start" !in detail.allowedActions -> null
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
