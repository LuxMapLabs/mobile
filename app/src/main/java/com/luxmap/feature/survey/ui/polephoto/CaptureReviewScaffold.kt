package com.luxmap.feature.survey.ui.polephoto

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.BadgeColors
import com.luxmap.core.theme.Dimens
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LightStatusBarIcons
import com.luxmap.core.ui.components.StatusBadge
import com.luxmap.core.ui.icons.LuxIcons
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal val CaptureFileSaver = Saver<File?, String>(save = { it?.absolutePath }, restore = { File(it) })

private val MIN_STAGE_HEIGHT = 200.dp

data class CaptureMediaChip(
    val icon: ImageVector,
    val text: String,
)

@Composable
fun CaptureReviewScaffold(
    poleLabel: String,
    overline: String?,
    progress: Float?,
    chip: CaptureMediaChip?,
    isSaving: Boolean,
    retakeLabel: String,
    onRetake: () -> Unit,
    onClose: () -> Unit,
    media: @Composable BoxScope.() -> Unit,
    panel: @Composable ColumnScope.() -> Unit,
    retakeIcon: ImageVector? = null,
    onExpand: (() -> Unit)? = null,
    stageWarning: String? = null,
) {
    LightStatusBarIcons()
    BackHandler { if (!isSaving) onClose() }
    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val panelMaxHeight = maxHeight * 0.5f
        Column(modifier = Modifier.fillMaxSize()) {
            CaptureReviewTopBar(
                poleLabel = poleLabel,
                overline = overline,
                progress = progress,
                isSaving = isSaving,
                retakeLabel = retakeLabel,
                retakeIcon = retakeIcon ?: LuxIcons.RefreshCw,
                onRetake = onRetake,
                onClose = onClose,
            )
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .heightIn(min = MIN_STAGE_HEIGHT)
                        .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .clip(MaterialTheme.shapes.large)
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                            .testTag("capture_stage"),
                    contentAlignment = Alignment.Center,
                    content = media,
                )
                Column(
                    modifier = Modifier.fillMaxWidth().align(Alignment.TopStart).padding(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (chip != null) StageChip(chip)
                        Box(Modifier.weight(1f))
                        if (onExpand != null) {
                            IconButton(
                                onClick = onExpand,
                                colors =
                                    IconButtonDefaults.iconButtonColors(
                                        containerColor =
                                            MaterialTheme.colorScheme.surfaceContainerHighest.copy(
                                                alpha = 0.85f,
                                            ),
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                    ),
                            ) {
                                Icon(
                                    imageVector = LuxIcons.Maximize2,
                                    contentDescription = "Mở ảnh toàn màn hình",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                    if (stageWarning != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth().testTag("capture_stage_warning"),
                        ) {
                            Text(
                                text = stageWarning,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                            )
                        }
                    }
                }
            }
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = panelMaxHeight)
                        .verticalScroll(rememberScrollState()),
                content = panel,
            )
            Spacer(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .windowInsetsBottomHeight(WindowInsets.navigationBars),
            )
        }
    }
}

@Composable
private fun CaptureReviewTopBar(
    poleLabel: String,
    overline: String?,
    progress: Float?,
    isSaving: Boolean,
    retakeLabel: String,
    retakeIcon: ImageVector,
    onRetake: () -> Unit,
    onClose: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.xs, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            IconButton(onClick = onClose, enabled = !isSaving) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Đóng",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                if (overline != null) {
                    Text(
                        text = overline,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = poleLabel,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(
                onClick = onRetake,
                enabled = !isSaving,
                modifier = Modifier.heightIn(min = Dimens.minTouchTarget).testTag("capture_retake"),
            ) {
                Icon(imageVector = retakeIcon, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(
                    text = retakeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(start = Spacing.xs),
                )
            }
        }
        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress },
                drawStopIndicator = {},
                gapSize = 0.dp,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth().height(4.dp).testTag("capture_route_progress"),
            )
        }
    }
}

@Composable
private fun StageChip(chip: CaptureMediaChip) {
    StatusBadge(
        text = chip.text,
        colors =
            BadgeColors(
                background = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f),
                text = MaterialTheme.colorScheme.onSurface,
            ),
        icon = chip.icon,
        modifier = Modifier.testTag("capture_media_chip"),
    )
}

fun captureOverline(
    progress: RouteProgress?,
    segmentLabel: String?,
): String? {
    val position = progress?.let { "Cột ${it.index}/${it.total}" }
    return when {
        position != null && segmentLabel != null -> "$position, tuyến $segmentLabel"
        position != null -> position
        segmentLabel != null -> "Tuyến $segmentLabel"
        else -> null
    }
}

fun RouteProgress?.fraction(): Float? = this?.let { if (it.total == 0) null else it.index.toFloat() / it.total }

@Composable
fun CaptureReviewPanel(
    luxStep: (@Composable () -> Unit)?,
    notices: (@Composable () -> Unit)?,
    choices: @Composable (stepNumber: Int?) -> Unit,
    luxDone: Boolean = false,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = CornerSize(0), bottomEnd = CornerSize(0)),
        modifier = Modifier.fillMaxWidth().testTag("capture_panel"),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (luxStep != null) {
                Column {
                    CaptureStep(number = 1, title = null, done = luxDone) { luxStep() }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            } else if (notices != null) {
                Column { notices() }
            }
            choices(if (luxStep != null) 2 else null)
        }
    }
}

@Composable
fun CaptureStep(
    number: Int?,
    title: String?,
    done: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (title == null && number != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            StepMarker(number, done, Modifier.padding(top = Spacing.md))
            Column(modifier = Modifier.weight(1f), content = content)
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        if (title != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                if (number != null) StepMarker(number, done)
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        content()
    }
}

@Composable
private fun StepMarker(
    number: Int,
    done: Boolean,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier =
            modifier
                .size(24.dp)
                .then(
                    if (done) {
                        Modifier.background(primary, CircleShape)
                    } else {
                        Modifier.border(1.5.dp, primary, CircleShape)
                    },
                ).testTag(if (done) "capture_step_${number}_done" else "capture_step_$number"),
        contentAlignment = Alignment.Center,
    ) {
        if (done) {
            Icon(
                imageVector = LuxIcons.Check,
                contentDescription = "Bước $number đã xong",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(16.dp),
            )
        } else {
            Text(text = "$number", style = MaterialTheme.typography.labelMedium, color = primary)
        }
    }
}

private val CLOCK_FORMAT = DateTimeFormatter.ofPattern("HH:mm")

fun formatClockTime(epochMillis: Long): String =
    CLOCK_FORMAT.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

fun formatClipDuration(durationMs: Long): String {
    val seconds = durationMs / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
