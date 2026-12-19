package com.luxmap.feature.workorder.ui.detail.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.luxmap.core.common.DateFormatUtils
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.WorkOrderStatus
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.core.ui.components.LuxSectionHeader
import com.luxmap.core.ui.components.LuxSegment
import com.luxmap.core.ui.components.LuxSegmented
import com.luxmap.core.ui.components.StatusBadge
import com.luxmap.core.ui.icons.LuxIcons
import com.luxmap.feature.workorder.data.DIAGNOSIS_CIRCUIT_FAULT
import com.luxmap.feature.workorder.data.DIAGNOSIS_IOT_MEASUREMENT_FAULT
import com.luxmap.feature.workorder.data.ELECTRICAL_IOT_DIAGNOSES
import com.luxmap.feature.workorder.data.IotInspectionReport
import com.luxmap.feature.workorder.data.MAX_DIAGNOSIS_NOTE_LENGTH
import com.luxmap.feature.workorder.data.WorkOrderFaultDetail
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import com.luxmap.feature.workorder.data.isElectricalIot
import com.luxmap.feature.workorder.ui.detail.faultTypeLabel
import com.luxmap.feature.workorder.ui.detail.inspectionDiagnosisLabel
import com.luxmap.feature.workorder.ui.detail.inspectionReportStatusLabel

private val OUTCOME_SEGMENTS =
    listOf(
        LuxSegment("fault_present", "Có sự cố"),
        LuxSegment("fault_absent", "Không có"),
        LuxSegment("inconclusive", "Chưa rõ"),
    )

private val ELECTRICAL_IOT_OUTCOME_SEGMENTS =
    listOf(
        LuxSegment("fault_present", "Có sự cố"),
        LuxSegment("fault_absent", "Không có"),
    )

@Composable
internal fun InspectionSection(
    faults: List<WorkOrderFaultDetail>,
    selectedOutcomes: Map<String, String>,
    diagnoses: Map<String, String> = emptyMap(),
    diagnosisNotes: Map<String, String> = emptyMap(),
    inspectionReports: List<IotInspectionReport> = emptyList(),
    reportNote: String,
    editable: Boolean,
    locked: Boolean,
    onNavigateFault: (lat: Double, lng: Double) -> Unit,
    onFaultOutcomeSelected: (faultId: String, outcome: String) -> Unit,
    onFaultDiagnosisNoteChanged: (faultId: String, value: String) -> Unit = { _, _ -> },
    onReportNoteChanged: (String) -> Unit,
    onOpenPoleOnMap: ((poleId: String, lat: Double, lng: Double) -> Unit)? = null,
    poleCodes: Map<String, String> = emptyMap(),
    photosOf: (poleId: String) -> List<LocalWorkOrderEvidenceEntity> = { emptyList() },
    photosEditable: Boolean = false,
    onCapturePolePhoto: (poleId: String) -> Unit = {},
    onRemovePhoto: (String) -> Unit = {},
    orderPhotos: List<LocalWorkOrderEvidenceEntity> = emptyList(),
    showOrderPhotos: Boolean = false,
    canAddOrderPhotos: Boolean = false,
    orderPhotosTitle: String = "Ảnh hiện trường",
    onCaptureOrderEvidence: () -> Unit = {},
    onRemoveOrderEvidence: (String) -> Unit = {},
) {
    val photoFaultIds = faults.filter { it.poleId != null }.distinctBy { it.poleId }.map { it.faultId }.toSet()
    val reportsByFault = inspectionReports.groupBy { it.faultId }
    val assessedCount =
        faults.count { fault ->
            if (editable) {
                val outcome = selectedOutcomes[fault.faultId] ?: return@count false
                if (fault.isElectricalIot()) {
                    outcome == "fault_absent" ||
                        outcome == "fault_present" && diagnoses[fault.faultId] in ELECTRICAL_IOT_DIAGNOSES &&
                        diagnosisNotes[fault.faultId].orEmpty().trim().length in 1..MAX_DIAGNOSIS_NOTE_LENGTH
                } else {
                    true
                }
            } else {
                selectedOutcomes[fault.faultId] != null || fault.inspectionOutcome != null
            }
        }
    val countLabel =
        if (editable && faults.isNotEmpty()) {
            "Đã đánh giá $assessedCount/${faults.size}"
        } else {
            null
        }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xl)) {
        FaultListCard(
            title = "Sự cố cần kiểm tra",
            faults = faults,
            onNavigateFault = onNavigateFault,
            onOpenPoleOnMap = onOpenPoleOnMap,
            showLocation = false,
            poleCodes = poleCodes,
            countLabel = countLabel,
            footer = { fault ->
                val faultReports =
                    reportsByFault[fault.faultId]
                        .orEmpty()
                        .sortedByDescending { it.revision }
                if (editable) {
                    val isElectrical = fault.isElectricalIot()
                    val selectedOutcome =
                        selectedOutcomes[fault.faultId]?.takeIf {
                            !isElectrical || it == "fault_present" || it == "fault_absent"
                        }
                    val diagnosis =
                        diagnoses[fault.faultId]?.takeIf {
                            selectedOutcome == "fault_present" && it in ELECTRICAL_IOT_DIAGNOSES
                        }
                    FaultFooter {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            LuxSegmented(
                                segments = if (isElectrical) ELECTRICAL_IOT_OUTCOME_SEGMENTS else OUTCOME_SEGMENTS,
                                selected = selectedOutcome,
                                onSelect = { outcome -> onFaultOutcomeSelected(fault.faultId, outcome) },
                                enabled = !locked,
                                modifier =
                                    Modifier.semantics {
                                        contentDescription = "Kết quả kiểm tra ${faultTypeLabel(fault.faultType)} " +
                                            (fault.poleId?.let { poleCodes[it] ?: it }).orEmpty()
                                    },
                            )
                            if (isElectrical && diagnosis != null) {
                                ElectricalDiagnosisEditor(
                                    diagnosis = diagnosis,
                                    note = diagnosisNotes[fault.faultId].orEmpty(),
                                    onNoteChanged = { onFaultDiagnosisNoteChanged(fault.faultId, it) },
                                    locked = locked,
                                )
                            }
                        }
                    }
                } else {
                    fault.inspectionOutcome?.let { outcome ->
                        FaultFooter { InspectionOutcomeBadge(outcome) }
                    }
                }
                if (faultReports.isNotEmpty()) {
                    FaultFooter {
                        InspectionReportHistoryList(reports = faultReports)
                    }
                }
                val poleId = fault.poleId
                if (poleId != null && !fault.isElectricalIot() && fault.faultId in photoFaultIds) {
                    val photos = photosOf(poleId)
                    if (photosEditable || photos.isNotEmpty()) {
                        FaultFooter {
                            CompletionEvidenceSection(
                                title = "Ảnh cột ${poleCodes[poleId] ?: poleId}",
                                required = false,
                                photos = photos,
                                editable = photosEditable,
                                onAdd = { onCapturePolePhoto(poleId) },
                                onRemove = onRemovePhoto,
                            )
                        }
                    }
                }
            },
        )
        if (showOrderPhotos || editable || reportNote.isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                LuxSectionHeader(title = "Kết quả kiểm tra")
                LuxCard(modifier = Modifier.fillMaxWidth()) {
                    if (showOrderPhotos) {
                        CompletionEvidenceSection(
                            title = orderPhotosTitle,
                            required = false,
                            photos = orderPhotos,
                            editable = editable && !locked,
                            canAdd = canAddOrderPhotos,
                            onAdd = onCaptureOrderEvidence,
                            onRemove = onRemoveOrderEvidence,
                        )
                        if (editable || reportNote.isNotBlank()) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = Spacing.lg),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                    }
                    if (editable) {
                        ReportNoteField(
                            title = "Ghi chú kiểm tra",
                            value = reportNote,
                            onValueChange = onReportNoteChanged,
                            placeholder = "VD: Cảm biến mất tín hiệu từ 08/10",
                            locked = locked,
                        )
                    } else if (reportNote.isNotBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            CompletionFieldHeader(title = "Ghi chú kiểm tra", required = false)
                            Text(
                                text = reportNote,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ElectricalDiagnosisEditor(
    diagnosis: String,
    note: String,
    onNoteChanged: (String) -> Unit,
    locked: Boolean,
) {
    val focusManager = LocalFocusManager.current
    val trimmedLength = note.trim().length
    val isTooLong = trimmedLength > MAX_DIAGNOSIS_NOTE_LENGTH
    val caption =
        if (diagnosis == DIAGNOSIS_CIRCUIT_FAULT) {
            "Kết luận: Lỗi mạch thực tế — gửi báo cáo Quản lý"
        } else {
            "Kết luận: IoT đo sai — gửi báo cáo Quản lý và Admin"
        }
    val placeholder =
        if (diagnosis == DIAGNOSIS_CIRCUIT_FAULT) {
            "VD: Đường dây bị đứt tại tủ điện, cần sửa chữa"
        } else {
            "VD: Đồng hồ đối chiếu đo bình thường nhưng cảm biến báo lệch"
        }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            text = caption,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        OutlinedTextField(
            value = note,
            onValueChange = onNoteChanged,
            label = { Text("Ghi chú kết luận *") },
            placeholder = { Text(placeholder) },
            enabled = !locked,
            isError = isTooLong,
            minLines = 2,
            maxLines = 4,
            supportingText = {
                val hint =
                    if (isTooLong) {
                        "Vượt quá $MAX_DIAGNOSIS_NOTE_LENGTH ký tự ($trimmedLength/$MAX_DIAGNOSIS_NOTE_LENGTH)"
                    } else {
                        "Bắt buộc · $trimmedLength/$MAX_DIAGNOSIS_NOTE_LENGTH ký tự"
                    }
                Text(hint)
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InspectionReportHistoryList(reports: List<IotInspectionReport>) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            text = "Báo cáo kết luận lỗi điện IoT",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        reports.forEach { report ->
            val superseded = report.status == "superseded"
            val statusColors =
                when (report.status) {
                    "completed" -> AssetCondition.NORMAL.badgeColors()
                    "superseded" -> WorkOrderStatus.OPEN.badgeColors()
                    else ->
                        if (report.diagnosis == DIAGNOSIS_IOT_MEASUREMENT_FAULT) {
                            AssetCondition.DIM.badgeColors()
                        } else {
                            AssetCondition.OUT.badgeColors()
                        }
                }
            val statusIcon =
                when (report.status) {
                    "completed" -> LuxIcons.CircleCheck
                    "superseded" -> LuxIcons.Clock
                    else -> LuxIcons.Info
                }
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerLow,
                            MaterialTheme.shapes.medium,
                        )
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                            MaterialTheme.shapes.medium,
                        )
                        .padding(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    StatusBadge(
                        text = inspectionDiagnosisLabel(report.diagnosis),
                        colors =
                            if (superseded) {
                                WorkOrderStatus.OPEN.badgeColors()
                            } else if (report.diagnosis == DIAGNOSIS_CIRCUIT_FAULT) {
                                AssetCondition.OUT.badgeColors()
                            } else {
                                AssetCondition.DIM.badgeColors()
                            },
                    )
                    StatusBadge(
                        text = inspectionReportStatusLabel(report.diagnosis, report.status),
                        colors = statusColors,
                        icon = statusIcon,
                    )
                }
                Text(
                    text = "Phiên bản ${report.revision} · ${DateFormatUtils.formatInstant(report.reportedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = report.diagnosisNote,
                    style = MaterialTheme.typography.bodyMedium,
                    color =
                        if (superseded) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                )
                if (report.completedAt != null || !report.completionNote.isNullOrBlank()) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = Spacing.xs),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    Text(
                        text =
                            buildString {
                                append("Admin hoàn thành")
                                report.completedAt?.let { append(" · ${DateFormatUtils.formatInstant(it)}") }
                                report.completedBy?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                            },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    report.completionNote?.takeIf { it.isNotBlank() }?.let { completionNote ->
                        Text(
                            text = completionNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}
