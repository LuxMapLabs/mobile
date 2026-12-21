package com.luxmap.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.Dimens
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.LuxSpacing
import com.luxmap.core.theme.Spacing

@Composable
fun LuxCollapsibleSection(
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
    expandOn: Any? = null,
    contentPadding: PaddingValues =
        PaddingValues(
            start = LuxSpacing.cardPadding,
            end = LuxSpacing.cardPadding,
            bottom = LuxSpacing.cardPadding,
        ),
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(expandOn != null) }
    LaunchedEffect(expandOn) { if (expandOn != null) expanded = true }
    LuxCard(modifier = modifier, contentPadding = PaddingValues(0.dp)) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = if (expanded) "Thu gọn" else "Mở rộng") {
                        expanded = !expanded
                    }.semantics(mergeDescendants = true) {
                        heading()
                        stateDescription = if (expanded) "Đã mở rộng" else "Đã thu gọn"
                    }.heightIn(min = Dimens.minTouchTarget)
                    .padding(horizontal = LuxSpacing.cardPadding, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!expanded) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(contentPadding),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                content = content,
            )
        }
    }
}

@LuxPreviews
@Composable
private fun LuxCollapsibleSectionPreview() {
    LuxMapTheme {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            LuxCollapsibleSection(title = "Ghi chú & lịch sử", summary = "2 ghi chú · cập nhật 15/12") {
                Text("Quản lý: Kiểm tra kỹ cột cot-lan111")
            }
            LuxCollapsibleSection(
                title = "Tệp đính kèm",
                summary = "1 tệp PDF",
                expandOn = Unit,
            ) {
                Text("bien-ban-nghiem-thu.pdf")
            }
        }
    }
}
