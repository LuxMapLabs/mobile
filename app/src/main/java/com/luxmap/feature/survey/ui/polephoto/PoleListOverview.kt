package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.ui.components.LuxCard

@Composable
internal fun PoleListOverview(
    state: PoleListUiState.Success,
    modifier: Modifier = Modifier,
) {
    val total = state.poles.size
    val done = total - state.remainingCount
    LuxCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(text = "Xong $done/$total cột", style = MaterialTheme.typography.titleLarge)
            LinearProgressIndicator(
                progress = { if (total == 0) 0f else done.toFloat() / total },
                drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth().testTag("route_progress"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Observation.entries.forEach { observation ->
                    LabelCount(observation, state.countOf(observation), Modifier.weight(1f))
                }
            }
            if (state.skippedCount > 0) {
                OverviewNote(text = "Bỏ qua ${state.skippedCount} cột")
            }
            if (state.failedUploadCount > 0) {
                OverviewNote(
                    text = "${state.failedUploadCount} cột gửi lỗi, cần xử lý",
                    icon = Icons.Rounded.Error,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (state.pendingUploadCount > 0) {
                OverviewNote(text = "${state.pendingUploadCount} cột đang chờ gửi")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RouteProgressStrip(
    state: PoleListUiState.Success,
    modifier: Modifier = Modifier,
) {
    val total = state.poles.size
    val done = total - state.remainingCount
    Surface(color = MaterialTheme.colorScheme.surface, modifier = modifier.fillMaxWidth()) {
        Column {
            Column(
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Text(text = "Xong $done/$total cột", style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(
                    progress = { if (total == 0) 0f else done.toFloat() / total },
                    drawStopIndicator = {},
                    modifier = Modifier.fillMaxWidth().testTag("route_progress"),
                )
                if (state.skippedCount + state.pendingUploadCount + state.failedUploadCount > 0) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                    ) {
                        if (state.failedUploadCount > 0) {
                            OverviewNote(
                                text = "${state.failedUploadCount} gửi lỗi",
                                icon = Icons.Rounded.Error,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        if (state.pendingUploadCount > 0) {
                            OverviewNote(text = "${state.pendingUploadCount} chờ gửi", icon = Icons.Rounded.CloudUpload)
                        }
                        if (state.skippedCount > 0) {
                            OverviewNote(text = "${state.skippedCount} bỏ qua", icon = Icons.Rounded.SkipNext)
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
internal fun LabelCount(
    observation: Observation,
    count: Int,
    modifier: Modifier = Modifier,
) {
    val colors = observation.condition.badgeColors()
    Column(
        modifier =
            modifier
                .background(colors.background, MaterialTheme.shapes.small)
                .padding(horizontal = Spacing.sm, vertical = Spacing.md)
                .testTag("overview_${observation.wireValue}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Icon(
                imageVector = observation.icon,
                contentDescription = null,
                tint = colors.text,
                modifier = Modifier.size(20.dp),
            )
            Text(text = count.toString(), style = MaterialTheme.typography.titleLarge, color = colors.text)
        }
        Text(text = observation.label, style = MaterialTheme.typography.bodySmall, color = colors.text)
    }
}

@Composable
private fun OverviewNote(
    text: String,
    icon: ImageVector? = null,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        }
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}
