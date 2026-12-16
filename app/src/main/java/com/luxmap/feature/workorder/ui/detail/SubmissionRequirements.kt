package com.luxmap.feature.workorder.ui.detail

import com.luxmap.core.ui.components.Requirement
import com.luxmap.feature.workorder.polegps.data.MeasurementSource
import java.time.LocalDate

internal data class SubmitRequirement(
    val label: String,
    val met: Boolean,
    val hint: String,
)

internal fun SubmitRequirement.toRequirement(): Requirement = Requirement(label, met)

private const val MIN_REPORT_NOTE_LENGTH = 10

internal fun WorkOrderDetailUiState.Success.submissionRequirements(): List<SubmitRequirement>? {
    val noteLength = reportNote.trim().length
    val noteValid = noteLength >= MIN_REPORT_NOTE_LENGTH
    return when (detail.taskKind) {
        "repair" -> repairSubmitRequirements(noteValid)
        "inspection" -> {
            val missing = detail.faults.count { !faultOutcomes.containsKey(it.faultId) }
            listOfNotNull(
                SubmitRequirement(
                    label = "Ghi chú kiểm tra tối thiểu 10 ký tự",
                    met = noteValid,
                    hint = "Cần ghi chú kiểm tra tối thiểu 10 ký tự",
                ),
                SubmitRequirement(
                    label = "Mọi sự cố đã có kết quả",
                    met = missing == 0,
                    hint = "Còn $missing sự cố chưa có kết quả",
                ).takeIf { detail.faults.isNotEmpty() },
            )
        }
        "maintenance" -> {
            val unassigned = unsentPhotosWithoutAsset()
            listOfNotNull(
                SubmitRequirement(
                    label = "Ghi chú kết quả từ 10 đến $MAX_REPORT_NOTE_LENGTH ký tự",
                    met = noteValid && noteLength <= MAX_REPORT_NOTE_LENGTH,
                    hint =
                        if (noteValid) {
                            "Ghi chú kết quả tối đa $MAX_REPORT_NOTE_LENGTH ký tự"
                        } else {
                            "Cần ghi chú kết quả tối thiểu 10 ký tự"
                        },
                ),
                SubmitRequirement(
                    label = "Mọi ảnh đã gắn tài sản",
                    met = false,
                    hint = "Xoá ảnh chưa gắn tài sản rồi chụp lại ở từng tài sản",
                ).takeIf { unassigned > 0 },
            )
        }
        "pole_gps_update" -> {
            val summary = poleGpsReportSummary()
            val measuredOnDevice =
                poleMeasurements.any { it.poleId in detail.poleIds && it.source == MeasurementSource.DEVICE }
            listOf(
                SubmitRequirement(
                    label = "Mỗi cột đã đo có ảnh",
                    met = polesMissingPhoto().isEmpty(),
                    hint = "Còn ${summary.missingPhotoPoleIds.size} cột thiếu ảnh",
                ),
                SubmitRequirement(
                    label = "Ảnh của mọi cột đã được xác minh",
                    met = polesWithUnverifiedPhoto().isEmpty(),
                    hint = "Chưa xác minh ảnh của ${summary.unverifiedPhotoPoleIds.size} cột, cần có mạng",
                ),
                SubmitRequirement(
                    label = "Đo ít nhất 1 cột",
                    met = measuredOnDevice,
                    hint = "Cần đo ít nhất 1 cột",
                ),
                SubmitRequirement(
                    label = "Ghi chú báo cáo tối thiểu 10 ký tự",
                    met = noteValid,
                    hint = "Cần ghi chú báo cáo tối thiểu 10 ký tự",
                ),
            )
        }
        else -> null
    }
}

private fun WorkOrderDetailUiState.Success.repairSubmitRequirements(noteValid: Boolean): List<SubmitRequirement> =
    listOfNotNull(
        repairRequirement("Có ít nhất 1 ảnh sau sửa chữa", hasAfterEvidence()),
        repairRequirement(
            "Đã ghi chú kết quả (≥ 10 ký tự)",
            noteValid,
            hint = "Cần ghi chú kết quả tối thiểu 10 ký tự",
        ),
        repairRequirement("Khai báo bộ đèn đủ mọi cột", fixtureDeclarationsReady())
            .takeIf { fixturePoleIds().isNotEmpty() },
    )

private fun repairRequirement(
    label: String,
    met: Boolean,
    hint: String = "Cần " + label.lowercase(),
) = SubmitRequirement(label = label, met = met, hint = hint)

internal fun WorkOrderDetailUiState.Success.submissionNotes(): List<String> {
    if (submissionRequirements()?.all { it.met } != true) return emptyList()
    return when (detail.taskKind) {
        "pole_gps_update" -> {
            val notMeasured = poleGpsReportSummary().notIncludedPoleIds.size
            listOfNotNull("$notMeasured cột chưa đo, vẫn nộp được".takeIf { notMeasured > 0 })
        }
        else -> emptyList()
    }
}

internal fun WorkOrderDetailUiState.Success.canSubmitNow(today: LocalDate): Boolean =
    canSubmit() && !isSubmitting && workOrderScheduleWindow(detail.scheduledDate, today).submitOpensOn == null

internal fun submitHint(
    submitLock: String?,
    requirements: List<SubmitRequirement>,
    notes: List<String>,
    pastScheduleHint: String?,
): String? = submitLock ?: requirements.firstOrNull { !it.met }?.hint ?: notes.firstOrNull() ?: pastScheduleHint
