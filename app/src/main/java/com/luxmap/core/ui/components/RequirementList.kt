package com.luxmap.core.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.Dimens
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.icons.LuxIcons

data class Requirement(
    val label: String,
    val met: Boolean,
    val onClick: (() -> Unit)? = null,
)

@Composable
fun RequirementList(
    items: List<Requirement>,
    modifier: Modifier = Modifier,
    title: String = "Cần xong để nộp",
    notes: List<String> = emptyList(),
) {
    val done = items.count { it.met }
    LuxCard(modifier = modifier) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics {
                        heading()
                        contentDescription = "$title, đã xong $done trên ${items.size}"
                    },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$done/${items.size}",
                style = MaterialTheme.typography.labelLarge,
                color = if (done == items.size) LuxTheme.colors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Column(
            modifier = Modifier.padding(top = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            items.forEach { item -> RequirementRow(item) }
        }
        if (notes.isNotEmpty()) {
            Column(
                modifier = Modifier.padding(top = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                notes.forEach { note ->
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun RequirementRow(item: Requirement) {
    val clickableModifier =
        if (item.onClick != null) {
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button, onClick = item.onClick)
                .heightIn(min = Dimens.minTouchTarget)
                .padding(vertical = Spacing.xs)
        } else {
            Modifier.fillMaxWidth().padding(vertical = Spacing.xs)
        }
    Row(
        modifier =
            clickableModifier.semantics(mergeDescendants = true) {
                stateDescription = if (item.met) "Đã xong" else "Chưa xong"
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (item.met) LuxIcons.CircleCheck else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (item.met) LuxTheme.colors.success else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = item.label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(start = Spacing.sm),
        )
        if (item.onClick != null) {
            Icon(
                imageVector = LuxIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@LuxPreviews
@Composable
private fun RequirementListPreview() {
    LuxMapTheme {
        RequirementList(
            items =
                listOf(
                    Requirement("Đo GPS ít nhất 1 cột", met = true),
                    Requirement("Mỗi cột đã đo có ảnh", met = true),
                    Requirement("Ghi chú kết quả tối thiểu 10 ký tự", met = false, onClick = {}),
                ),
            notes = listOf("2 cột chưa đo, vẫn nộp được"),
            modifier = Modifier.padding(Spacing.lg),
        )
    }
}
