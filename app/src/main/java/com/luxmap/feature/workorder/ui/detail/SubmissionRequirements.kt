package com.luxmap.feature.workorder.ui.detail

import com.luxmap.core.ui.components.Requirement
import com.luxmap.feature.workorder.data.MAX_DIAGNOSIS_NOTE_LENGTH
import com.luxmap.feature.workorder.polegps.data.MeasurementSource
import com.luxmap.feature.workorder.polegps.data.ROUTE_CORRIDOR_METRES
import java.time.LocalDate

internal enum class RequirementTarget {
    REPAIR_AFTER_PHOTO,
    REPAIR_NOTE,
    REPAIR_FIXTURE,
}

internal data class SubmitRequirement(
    val label: String,
    val met: Boolean,
    val hint: String,
    val target: RequirementTarget? = null,
)

internal fun SubmitRequirement.toRequirement(onClick: (() -> Unit)? = null): Requirement =
    Requirement(label = label, met = met, onClick = onClick)

private const val MIN_REPORT_NOTE_LENGTH = 10

internal fun WorkOrderDetailUiState.Success.submissionRequirements(): List<SubmitRequirement>? {
    val noteLength = reportNote.trim().length
    val noteValid = noteLength >= MIN_REPORT_NOTE_LENGTH
    return when (detail.taskKind) {
        "repair" -> repairSubmitRequirements(noteValid)
        "inspection" -> {
            val missing = detail.faults.count { !isFaultOutcomeSelected(it) }
            val electricalDecided = detail.faults.filter { faultRequiresDiagnosisNote(it) }
            val missingDiagnosisNotes =
                electricalDecided.count { faultDiagnosisNotes[it.faultId].orEmpty().trim().isEmpty() }
            val tooLongDiagnosisNotes =
                electricalDecided.count {
                    faultDiagnosisNotes[it.faultId].orEmpty().trim().length > MAX_DIAGNOSIS_NOTE_LENGTH
                }
            val diagnosisNotesValid = missingDiagnosisNotes == 0 && tooLongDiagnosisNotes == 0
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
                SubmitRequirement(
                    label = "Đủ ghi chú kết luận lỗi điện IoT",
                    met = diagnosisNotesValid,
                    hint =
                        when {
                            tooLongDiagnosisNotes > 0 ->
                                "Ghi chú kết luận tối đa $MAX_DIAGNOSIS_NOTE_LENGTH ký tự"
                            else -> "Còn $missingDiagnosisNotes lỗi điện IoT thiếu ghi chú kết luận"
                        },
                ).takeIf { electricalDecided.isNotEmpty() },
            )
        }
        "maintenance" -> {
            val unassigned = unsentPhotosWithoutAsset()
            val noteMet = noteValid && noteLength <= MAX_REPORT_NOTE_LENGTH
            listOfNotNull(
                SubmitRequirement(
                    label =
                        if (noteMet) {
                            "Đã có ghi chú kết quả"
                        } else {
                            "Ghi chú kết quả từ 10 đến $MAX_REPORT_NOTE_LENGTH ký tự"
                        },
                    met = noteMet,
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
                    label = "Mọi cột cách tuyến đường không quá ${ROUTE_CORRIDOR_METRES.toInt()} m",
                    met = summary.outsideCorridor.isEmpty(),
                    hint =
                        "Còn ${summary.outsideCorridor.size} cột xa tuyến đường quá " +
                            "${ROUTE_CORRIDOR_METRES.toInt()} m, cần đo lại",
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

private fun WorkOrderDetailUiState.Success.repairSubmitRequirements(noteValid: Boolean): List<SubmitRequirement> {
    if (repairPhotosPerPole()) {
        val poleIds = fixturePoleIds()
        val done = poleIds.count(::isFixturePoleDone)
        return listOf(
            repairRequirement(
                label =
                    if (done == poleIds.size) "Đã hoàn tất mọi cột" else "Hoàn tất từng cột ($done/${poleIds.size})",
                met = done == poleIds.size,
                hint = "Còn ${poleIds.size - done} cột chưa khai báo xong",
                target = RequirementTarget.REPAIR_FIXTURE,
            ),
            repairNoteRequirement(noteValid),
        )
    }
    return listOfNotNull(
        repairRequirement(
            label = if (hasAfterEvidence()) "Có ít nhất 1 ảnh sau sửa chữa" else "Thêm ảnh sau sửa chữa",
            met = hasAfterEvidence(),
            hint = "Cần có ít nhất 1 ảnh sau sửa chữa",
            target = RequirementTarget.REPAIR_AFTER_PHOTO,
        ),
        repairNoteRequirement(noteValid),
        repairRequirement(
            label = if (fixtureDeclarationsReady()) "Khai báo bộ đèn đủ mọi cột" else "Khai báo bộ đèn",
            met = fixtureDeclarationsReady(),
            hint = "Cần khai báo bộ đèn đủ mọi cột",
            target = RequirementTarget.REPAIR_FIXTURE,
        ).takeIf { fixturePoleIds().isNotEmpty() },
    )
}

private fun repairNoteRequirement(noteValid: Boolean) =
    repairRequirement(
        label = if (noteValid) "Đã ghi chú kết quả (≥ 10 ký tự)" else "Ghi kết quả sửa chữa",
        met = noteValid,
        hint = "Cần ghi chú kết quả tối thiểu 10 ký tự",
        target = RequirementTarget.REPAIR_NOTE,
    )

private fun repairRequirement(
    label: String,
    met: Boolean,
    hint: String = "Cần " + label.lowercase(),
    target: RequirementTarget? = null,
) = SubmitRequirement(label = label, met = met, hint = hint, target = target)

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
