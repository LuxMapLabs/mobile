package com.luxmap.feature.workorder.ui.detail.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity

@Composable
internal fun RepairCompletionSection(
    beforePhotos: List<LocalWorkOrderEvidenceEntity>,
    photos: List<LocalWorkOrderEvidenceEntity>,
    photosPerPole: Boolean,
    reportNote: String,
    materialsUsed: String,
    materialsNote: String?,
    locked: Boolean,
    onReportNoteChanged: (String) -> Unit,
    onMaterialsUsedChanged: (String) -> Unit,
    onCaptureEvidence: () -> Unit,
    onCaptureBeforeEvidence: () -> Unit,
    onRemoveEvidence: (String) -> Unit,
) {
    val noteValid = reportNote.trim().length >= MIN_REPORT_NOTE_LENGTH
    val required = if (photosPerPole) listOf(noteValid) else listOf(photos.isNotEmpty(), noteValid)
    val unassigned = beforePhotos + photos

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        CountedSectionHeader(title = "Nghiệm thu", count = "${required.count { it }}/${required.size} bắt buộc")
        LuxCard(modifier = Modifier.fillMaxWidth()) {
            if (!photosPerPole) {
                CompletionEvidenceSection(
                    title = "Ảnh trước sửa chữa",
                    required = false,
                    photos = beforePhotos,
                    editable = !locked,
                    onAdd = onCaptureBeforeEvidence,
                    onRemove = onRemoveEvidence,
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = Spacing.lg),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                CompletionEvidenceSection(
                    title = "Ảnh sau sửa chữa",
                    required = true,
                    photos = photos,
                    editable = !locked,
                    onAdd = onCaptureEvidence,
                    onRemove = onRemoveEvidence,
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = Spacing.lg),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            } else if (unassigned.isNotEmpty()) {
                CompletionEvidenceSection(
                    title = "Ảnh chưa gắn cột",
                    required = false,
                    photos = unassigned,
                    editable = !locked,
                    canAdd = false,
                    onAdd = {},
                    onRemove = onRemoveEvidence,
                )
                Text(
                    text = "Không tính cho cột nào. Chụp ảnh trước và sau trong khai báo của từng cột.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = Spacing.lg),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }
            ReportNoteField(
                title = "Kết quả sửa chữa",
                value = reportNote,
                onValueChange = onReportNoteChanged,
                placeholder = "VD: Thay bóng LED, kiểm tra lại dây nguồn",
                locked = locked,
            )
            HorizontalDivider(
                modifier = Modifier.padding(vertical = Spacing.lg),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            MaterialsUsedField(
                title = "Vật tư đã thay",
                value = materialsUsed,
                onValueChange = onMaterialsUsedChanged,
                placeholder = "VD: dây nguồn 2m, đầu cốt",
                locked = locked,
                materialsNote = materialsNote,
            )
        }
    }
}
