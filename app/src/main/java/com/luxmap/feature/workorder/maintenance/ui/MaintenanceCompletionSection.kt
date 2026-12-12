package com.luxmap.feature.workorder.maintenance.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import com.luxmap.feature.workorder.ui.detail.sections.CompletionEvidenceSection
import com.luxmap.feature.workorder.ui.detail.sections.CountedSectionHeader
import com.luxmap.feature.workorder.ui.detail.sections.MIN_REPORT_NOTE_LENGTH
import com.luxmap.feature.workorder.ui.detail.sections.MaterialsUsedField
import com.luxmap.feature.workorder.ui.detail.sections.ReportNoteField

@Composable
internal fun MaintenanceCompletionSection(
    photos: List<LocalWorkOrderEvidenceEntity>,
    reportNote: String,
    materialsUsed: String,
    materialsNote: String?,
    locked: Boolean,
    onReportNoteChanged: (String) -> Unit,
    onMaterialsUsedChanged: (String) -> Unit,
    onRemoveEvidence: (String) -> Unit,
) {
    val noteValid = reportNote.trim().length >= MIN_REPORT_NOTE_LENGTH

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        CountedSectionHeader(title = "Kết quả bảo dưỡng", count = "${if (noteValid) 1 else 0}/1 bắt buộc")
        LuxCard(modifier = Modifier.fillMaxWidth()) {
            ReportNoteField(
                title = "Ghi chú kết quả",
                value = reportNote,
                onValueChange = onReportNoteChanged,
                placeholder = "VD: Vệ sinh tủ, siết lại đầu cốt, node hoạt động bình thường",
                locked = locked,
            )
            if (photos.isNotEmpty()) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = Spacing.lg),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                CompletionEvidenceSection(
                    title = "Ảnh chưa gắn tài sản",
                    required = false,
                    photos = photos,
                    editable = !locked,
                    canAdd = false,
                    onAdd = {},
                    onRemove = onRemoveEvidence,
                )
            }
            HorizontalDivider(
                modifier = Modifier.padding(vertical = Spacing.lg),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            MaterialsUsedField(
                title = "Vật tư đã dùng",
                value = materialsUsed,
                onValueChange = onMaterialsUsedChanged,
                placeholder = "VD: 2 đầu cốt, 1 CB 20A",
                locked = locked,
                materialsNote = materialsNote,
            )
        }
    }
}
