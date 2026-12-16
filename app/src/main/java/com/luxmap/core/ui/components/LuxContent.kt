package com.luxmap.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.LuxSpacing
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.WorkOrderStatus
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.theme.label

private val ListLeadingBoxSize = 44.dp
private val ListLeadingIconSize = 26.dp
private val OneLineItemHeight = 56.dp
private val TwoLineItemHeight = 72.dp
private val ThreeLineItemHeight = 88.dp

enum class LuxCardTier { Summary, Content }

@Composable
fun LuxCard(
    modifier: Modifier = Modifier,
    tier: LuxCardTier = LuxCardTier.Content,
    onClick: (() -> Unit)? = null,
    selected: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(Spacing.lg),
    content: @Composable ColumnScope.() -> Unit,
) {
    val summary = tier == LuxCardTier.Summary
    val colors =
        CardDefaults.cardColors(
            containerColor = if (summary) LuxTheme.colors.summaryContainer else LuxTheme.colors.cardContainer,
        )
    val border =
        when {
            selected -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            summary && LuxTheme.colors.summaryBorder == Color.Transparent -> null
            summary -> BorderStroke(1.dp, LuxTheme.colors.summaryBorder)
            else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        }
    val shadow = if (summary) LuxTheme.elevation.summary else 0.dp
    val elevation = CardDefaults.cardElevation(defaultElevation = shadow, pressedElevation = shadow)
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().semantics { role = Role.Button },
            shape = MaterialTheme.shapes.medium,
            colors = colors,
            border = border,
            elevation = elevation,
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Card(
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            colors = colors,
            border = border,
            elevation = elevation,
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}

@Composable
fun LuxSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    count: Int? = null,
    padded: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (padded) Modifier.padding(top = LuxSpacing.sectionGap, bottom = Spacing.sm) else Modifier)
                .heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f).semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (count != null) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier =
                        Modifier
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                            .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            LuxTextButton(text = actionLabel, onClick = onAction)
        }
    }
}

@Composable
fun LuxListItem(
    headline: String,
    modifier: Modifier = Modifier,
    overline: String? = null,
    supporting: String? = null,
    leadingIcon: ImageVector? = null,
    leading: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    showChevron: Boolean = onClick != null,
    trailing: (@Composable () -> Unit)? = null,
    supportingMaxLines: Int = 2,
) {
    val minHeight =
        when {
            overline != null && supporting != null -> ThreeLineItemHeight
            overline != null || supporting != null -> TwoLineItemHeight
            else -> OneLineItemHeight
        }
    val clickModifier =
        if (onClick != null) {
            Modifier.clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick)
        } else {
            Modifier.semantics(mergeDescendants = true) {}
        }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .then(clickModifier)
                .heightIn(min = minHeight)
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (leadingIcon != null) {
            Box(
                modifier =
                    Modifier
                        .size(ListLeadingBoxSize)
                        .background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(ListLeadingIconSize),
                )
            }
        } else {
            leading?.invoke()
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            if (overline != null) {
                Text(
                    text = overline,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = headline,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (supporting != null) {
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = supportingMaxLines,
                )
            }
        }
        trailing?.invoke()
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun <T> LuxRowGroup(
    items: List<T>,
    modifier: Modifier = Modifier,
    row: @Composable (T) -> Unit,
) {
    LuxCard(modifier = modifier, contentPadding = PaddingValues(0.dp)) {
        items.forEachIndexed { index, item ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            row(item)
        }
    }
}

@Composable
fun Modifier.luxRowGroupItem(
    index: Int,
    count: Int,
): Modifier {
    val base = MaterialTheme.shapes.medium
    val square = CornerSize(0.dp)
    val first = index == 0
    val last = index == count - 1
    val shape =
        base.copy(
            topStart = if (first) base.topStart else square,
            topEnd = if (first) base.topEnd else square,
            bottomStart = if (last) base.bottomStart else square,
            bottomEnd = if (last) base.bottomEnd else square,
        )
    val container = LuxTheme.colors.cardContainer
    val line = MaterialTheme.colorScheme.outlineVariant
    return clip(shape).background(container).drawWithContent {
        drawContent()
        val stroke = 1.dp.toPx()
        val outline = shape.createOutline(size, layoutDirection, this)
        drawOutline(outline, line, style = Stroke(width = stroke * 2))
        if (!last) {
            drawRect(
                color = container,
                topLeft = Offset(stroke, size.height - stroke),
                size = Size(size.width - stroke * 2, stroke),
            )
        }
    }
}

@LuxPreviews
@Composable
private fun LuxContentPreview() {
    LuxMapTheme {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            LuxSectionHeader(title = "Sự cố cần sửa", count = 3, actionLabel = "Xem tất cả", onAction = {})
            LuxCard(contentPadding = PaddingValues(0.dp)) {
                LuxListItem(
                    overline = "Sửa chữa WO-1042",
                    headline = "Tuyến ĐH-12 (Xã Tân Phú)",
                    supporting = "Hạn hôm nay",
                    leadingIcon = Icons.Rounded.Build,
                    onClick = {},
                    trailing = {
                        StatusBadge(
                            text = WorkOrderStatus.IN_PROGRESS.label(),
                            colors = WorkOrderStatus.IN_PROGRESS.badgeColors(),
                        )
                    },
                )
            }
            LuxRowGroup(items = listOf("LB-001", "LB-002")) { code ->
                LuxListItem(
                    headline = code,
                    supporting = "Chưa chụp",
                    leading = {
                        Box(
                            modifier =
                                Modifier
                                    .size(ListLeadingBoxSize)
                                    .background(
                                        MaterialTheme.colorScheme.surfaceContainerHigh,
                                        MaterialTheme.shapes.small,
                                    ),
                        )
                    },
                    onClick = {},
                    trailing = {
                        StatusBadge(
                            text = AssetCondition.NORMAL.label(),
                            colors = AssetCondition.NORMAL.badgeColors(),
                        )
                    },
                )
            }
            LuxCard(tier = LuxCardTier.Summary) { Text("Thẻ tóm tắt") }
            LuxCard(selected = true) { Text("Thẻ đang chọn") }
        }
    }
}
