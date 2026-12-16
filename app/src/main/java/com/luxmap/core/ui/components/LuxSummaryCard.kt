package com.luxmap.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.SyncStatus
import com.luxmap.core.theme.WorkOrderStatus
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.theme.icon
import com.luxmap.core.theme.label

@Composable
fun LuxSummaryCard(
    title: String,
    modifier: Modifier = Modifier,
    overline: String? = null,
    overlineEnd: String? = null,
    overlapsTopBar: Boolean = false,
    badges: (@Composable () -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    if (overlapsTopBar) {
        LuxTopBarExtension(modifier = modifier) {
            SummaryCardBody(title, Modifier, overline, overlineEnd, badges, content)
        }
    } else {
        SummaryCardBody(title, modifier, overline, overlineEnd, badges, content)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryCardBody(
    title: String,
    modifier: Modifier,
    overline: String?,
    overlineEnd: String?,
    badges: (@Composable () -> Unit)?,
    content: (@Composable ColumnScope.() -> Unit)?,
) {
    LuxCard(modifier = modifier, tier = LuxCardTier.Summary) {
        if (overline != null || overlineEnd != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Text(
                    text = overline.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (overlineEnd != null) {
                    Text(
                        text = overlineEnd,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(Spacing.xs))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(lineBreak = LineBreak.Heading),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        if (badges != null) {
            FlowRow(
                modifier = Modifier.padding(top = Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                badges()
            }
        }
        if (content != null) {
            Spacer(Modifier.height(Spacing.md))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm), content = content)
        }
    }
}

@LuxPreviews
@Composable
private fun LuxSummaryCardPreview() {
    LuxMapTheme {
        Column(modifier = Modifier.padding(Spacing.lg)) {
            LuxSummaryCard(
                overline = "Sửa chữa",
                overlineEnd = "WO-0012",
                title = "Sửa đèn tuyến nhánh Đông, đoạn từ cầu Long Bình tới trạm biến áp số 3",
                badges = {
                    StatusBadge(
                        text = WorkOrderStatus.IN_PROGRESS.label(),
                        colors = WorkOrderStatus.IN_PROGRESS.badgeColors(),
                        icon = WorkOrderStatus.IN_PROGRESS.icon(),
                    )
                    StatusBadge(
                        text = SyncStatus.QUEUED_ONLINE.label(),
                        colors = SyncStatus.QUEUED_ONLINE.badgeColors(),
                        icon = SyncStatus.QUEUED_ONLINE.icon(),
                    )
                },
            ) {
                Text("Hạn xử lý 18/12/2026", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
