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
import com.luxmap.core.theme.label
import com.luxmap.core.theme.workOrderStatusFromWire
import com.luxmap.core.theme.workOrderTaskKindFromWire
import com.luxmap.core.ui.components.Requirement
import com.luxmap.feature.workorder.data.WorkOrderDetail
import com.luxmap.feature.workorder.polegps.data.MeasurementSource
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
                hint =
                    submitLock?.first ?: missingRequirementsHint(repairRequirements(state))
                        ?: pastScheduleHint(detail.scheduledDate, scheduleWindow),
                hintColor = submitLock?.second ?: LuxTheme.colors.dueToday,
                requiresConfirmation = true,
            )
        "complete" in detail.allowedActions && kind == WorkOrderTaskKind.INSPECTION -> {
            val recordedCount = detail.faults.count { state.faultOutcomes.containsKey(it.faultId) }
            val missingCount = detail.faults.size - recordedCount
            WorkOrderCtaState(
                text = "Nộp báo cáo kiểm tra",
                icon = if (canSubmitNow) Icons.Rounded.Send else Icons.Rounded.Lock,
                enabled = canSubmitNow,
                onClick = onSubmit,
                hint =
                    submitLock?.first ?: when {
                        state.reportNote.trim().length < 10 -> "Cần ghi chú kiểm tra tối thiểu 10 ký tự"
                        missingCount > 0 -> "Còn $missingCount sự cố chưa có kết quả"
                        else -> pastScheduleHint(detail.scheduledDate, scheduleWindow)
                    },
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
                hint =
                    submitLock?.first ?: when {
                        state.reportNote.trim().length < 10 -> "Cần ghi chú kết quả tối thiểu 10 ký tự"
                        state.reportNote.trim().length > MAX_REPORT_NOTE_LENGTH ->
                            "Ghi chú kết quả tối đa $MAX_REPORT_NOTE_LENGTH ký tự"
                        state.unsentPhotosWithoutAsset() > 0 ->
                            "Xoá ảnh chưa gắn tài sản rồi chụp lại ở từng tài sản"
                        else -> pastScheduleHint(detail.scheduledDate, scheduleWindow)
                    },
                hintColor = submitLock?.second ?: LuxTheme.colors.dueToday,
                requiresConfirmation = true,
            )
        "complete" in detail.allowedActions && kind == WorkOrderTaskKind.POLE_GPS_UPDATE -> {
            val summary = state.poleGpsReportSummary()
            val measuredOnDevice =
                state.poleMeasurements.any { it.poleId in detail.poleIds && it.source == MeasurementSource.DEVICE }
            WorkOrderCtaState(
                text = "Nộp báo cáo",
                icon = if (canSubmitNow) Icons.Rounded.Send else Icons.Rounded.Lock,
                enabled = canSubmitNow,
                onClick = onSubmit,
                hint =
                    submitLock?.first ?: when {
                        summary.missingPhotoPoleIds.isNotEmpty() ->
                            "Còn ${summary.missingPhotoPoleIds.size} cột thiếu ảnh"
                        summary.unverifiedPhotoPoleIds.isNotEmpty() ->
                            "Chưa xác minh ảnh của ${summary.unverifiedPhotoPoleIds.size} cột, cần có mạng"
                        !measuredOnDevice -> "Cần đo ít nhất 1 cột"
                        state.reportNote.trim().length < 10 -> "Cần ghi chú báo cáo tối thiểu 10 ký tự"
                        summary.notIncludedPoleIds.isNotEmpty() ->
                            "${summary.notIncludedPoleIds.size} cột chưa đo, vẫn nộp được"
                        else -> pastScheduleHint(detail.scheduledDate, scheduleWindow)
                    },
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

// Same 2 requirements RequirementList shows in the "Nghiệm thu" card, reused here to build the
// "Cần ..." lock hint instead of duplicating the wording in 2 places.
internal fun repairRequirements(state: WorkOrderDetailUiState.Success): List<Requirement> =
    listOfNotNull(
        Requirement("Có ít nhất 1 ảnh sau sửa chữa", met = state.hasAfterEvidence()),
        Requirement("Đã ghi chú kết quả (≥ 10 ký tự)", met = state.reportNote.trim().length >= 10),
        Requirement("Khai báo bộ đèn đủ mọi cột", met = state.fixtureDeclarationsReady())
            .takeIf { state.fixturePoleIds().isNotEmpty() },
    )

internal fun missingRequirementsHint(requirements: List<Requirement>): String? {
    val missing = requirements.filterNot { it.met }
    if (missing.isEmpty()) return null
    return "Cần " + missing.joinToString(" và ") { it.label.lowercase() }
}
