package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Help
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.WbIncandescent
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.ui.components.LuxActionPair
import com.luxmap.core.ui.components.LuxBottomSheet
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.core.ui.components.LuxSecondaryButton
import com.luxmap.core.ui.components.LuxSegment
import com.luxmap.core.ui.components.LuxSegmented
import com.luxmap.core.ui.components.LuxTextButton
import com.luxmap.core.ui.components.PrimaryButton
import com.luxmap.core.ui.components.StatusBadge
import java.io.File
import kotlin.math.roundToInt

private val STATUS_CHOICES = listOf(Observation.ON, Observation.OFF).map { LuxSegment(it, it.label, it.icon) }

@Composable
internal fun SurveyConfirmationCard(
    row: PoleListRowState,
    canEdit: Boolean,
    onConfirm: (status: Observation, note: String?) -> Unit,
    onChange: () -> Unit,
    onRetake: () -> Unit,
    onRequestAuthorizationHeader: suspend () -> String? = { null },
    expanded: Boolean = true,
    onExpand: () -> Unit = {},
    routeLabel: String? = null,
) {
    val seen = row.observation ?: return
    val confirmed = row.confirmedStatus
    val choiceState = rememberSaveableStateHolder()
    LuxCard(modifier = Modifier.testTag("confirm_card_${row.poleId}")) {
        if (confirmed != null) {
            ConfirmedRow(row, confirmed, canEdit, onChange, onRequestAuthorizationHeader, routeLabel)
            return@LuxCard
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            SurveyPoleHeader(
                row,
                seen,
                canPlayVideo = true,
                onRequestAuthorizationHeader,
                showThumbnail = !expanded,
                routeLabel = routeLabel,
            )
            if (!expanded) {
                LuxTextButton(text = "Kiểm tra cột này", onClick = onExpand)
                return@Column
            }
            SurveyEvidencePreview(row, onRequestAuthorizationHeader)
            when {
                canEdit ->
                    choiceState.SaveableStateProvider(row.localMediaId ?: row.poleId) {
                        StatusChoice(
                            key = row.localMediaId ?: row.poleId,
                            initial = (row.chosenStatus ?: seen).takeIf { it != Observation.UNSURE },
                            retakeLabel = retakeLabel(row),
                            onConfirm = onConfirm,
                            onRetake = onRetake,
                        )
                    }
            }
        }
    }
}

@Composable
internal fun SurveyMatchRow(
    row: PoleListRowState,
    routeLabel: String? = null,
) {
    val seen = row.observation ?: return
    Box(modifier = Modifier.padding(Spacing.md).testTag("match_card_${row.poleId}")) {
        SurveyPoleHeader(row, seen, canPlayVideo = false, thumbSize = 56.dp, routeLabel = routeLabel)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SurveyPoleHeader(
    row: PoleListRowState,
    seen: Observation,
    canPlayVideo: Boolean,
    onRequestAuthorizationHeader: suspend () -> String? = { null },
    thumbSize: Dp = 88.dp,
    showThumbnail: Boolean = true,
    routeLabel: String? = null,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        if (showThumbnail) MediaThumbnail(row, canPlayVideo, onRequestAuthorizationHeader, thumbSize)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(text = row.displayCode, style = MaterialTheme.typography.titleMedium)
            poleLocationLine(row.position, routeLabel)?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                StatusBadge(
                    text = "Lúc chụp: ${seen.label}",
                    colors = seen.condition.badgeColors(),
                    icon = seen.icon,
                )
                val (aiCondition, aiIcon) = aiLook(row.cvState)
                StatusBadge(text = aiLabel(row), colors = aiCondition.badgeColors(), icon = aiIcon)
            }
        }
    }
}

@Composable
private fun StatusChoice(
    key: String,
    initial: Observation?,
    retakeLabel: String,
    onConfirm: (status: Observation, note: String?) -> Unit,
    onRetake: () -> Unit,
) {
    var selected by rememberSaveable(key) { mutableStateOf(initial) }
    var note by rememberSaveable(key) { mutableStateOf("") }
    var writingNote by rememberSaveable(key) { mutableStateOf(false) }
    Text(text = "Trạng thái đèn", style = MaterialTheme.typography.titleSmall)
    LuxSegmented(segments = STATUS_CHOICES, selected = selected, onSelect = { selected = it })
    if (writingNote) {
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Ghi chú (không bắt buộc)") },
            modifier = Modifier.fillMaxWidth().testTag("confirm_note_$key"),
        )
    } else {
        LuxTextButton(
            text = "+ Thêm ghi chú",
            onClick = { writingNote = true },
            modifier = Modifier.testTag("add_note_$key"),
        )
    }
    LuxActionPair(
        secondary = { LuxSecondaryButton(text = retakeLabel, onClick = onRetake, modifier = it) },
        primary = {
            PrimaryButton(
                text = "Xác nhận",
                onClick = { selected?.let { onConfirm(it, note.takeIf(String::isNotBlank)) } },
                enabled = selected != null,
                modifier = it,
            )
        },
    )
}

@Composable
private fun ConfirmedRow(
    row: PoleListRowState,
    status: Observation,
    canEdit: Boolean,
    onChange: () -> Unit,
    onRequestAuthorizationHeader: suspend () -> String?,
    routeLabel: String?,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        MediaThumbnail(row, canPlayVideo = true, onRequestAuthorizationHeader, size = 48.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(text = row.displayCode, style = MaterialTheme.typography.titleSmall)
            poleLocationLine(row.position, routeLabel)?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusBadge(
                text = "Đã xác nhận: ${status.label}",
                colors = status.condition.badgeColors(),
                icon = Icons.Rounded.CheckCircle,
            )
        }
        if (canEdit) LuxTextButton(text = "Đổi", onClick = onChange)
    }
}

@Composable
private fun MediaThumbnail(
    row: PoleListRowState,
    canPlayVideo: Boolean,
    onRequestAuthorizationHeader: suspend () -> String?,
    size: Dp,
) {
    if (row.mediaType == "video") {
        var playing by rememberSaveable(row.localMediaId) { mutableStateOf(false) }
        VideoFrameThumbnail(
            path = row.filePath,
            contentDescription = "Video cột ${row.displayCode}",
            modifier = Modifier.size(size).clip(MaterialTheme.shapes.small),
            remoteFrameUrl = row.remoteFrameUrl,
            onClick = row.filePath?.takeIf { canPlayVideo }?.let { { playing = true } },
        )
        val path = row.filePath
        if (playing && path != null) {
            PoleVideoPlayerDialog(
                path = path,
                videoUrl = row.videoUrl,
                title = row.displayCode,
                onRequestAuthorizationHeader = onRequestAuthorizationHeader,
                onDismiss = { playing = false },
            )
        }
    } else {
        var viewing by rememberSaveable(row.localMediaId) { mutableStateOf(false) }
        AsyncImage(
            model = row.filePath,
            contentDescription = "Ảnh cột ${row.displayCode}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(MaterialTheme.shapes.small).clickable { viewing = true },
        )
        if (viewing && row.filePath != null) {
            PhotoViewerDialog(filePath = row.filePath, onDismiss = { viewing = false })
        }
    }
}

private val PHOTO_MAX_HEIGHT = 260.dp
private val SHEET_PHOTO_MAX_HEIGHT = 420.dp

private fun retakeLabel(row: PoleListRowState) = if (row.mediaType == "video") "Quay lại video" else "Chụp lại ảnh"

internal fun aiLabel(row: PoleListRowState): String {
    val media = if (row.mediaType == "video") "video" else "ảnh"
    return when {
        row.aiStatus == null -> "AI chưa có kết quả"
        row.cvState == "on" || row.cvState == "off" -> {
            val confidence = row.confidence?.let { " (${(it * 100).roundToInt()}%)" }.orEmpty()
            "AI: ${cvStateLabel(row.cvState)}$confidence"
        }
        row.cvState == null -> "AI không đọc được $media"
        else -> "AI chưa kết luận được"
    }
}

private fun aiLook(cvState: String?): Pair<AssetCondition, ImageVector> =
    when (cvState) {
        "on" -> AssetCondition.NORMAL to Icons.Rounded.WbIncandescent
        "off" -> AssetCondition.OUT to Icons.Outlined.Lightbulb
        else -> AssetCondition.UNKNOWN to Icons.Rounded.Help
    }

@Composable
internal fun SurveyEvidencePreview(
    row: PoleListRowState,
    onRequestAuthorizationHeader: suspend () -> String?,
    photoMaxHeight: Dp = PHOTO_MAX_HEIGHT,
) {
    var viewing by rememberSaveable(row.localMediaId ?: row.poleId) { mutableStateOf(false) }
    if (row.mediaType == "video") {
        VideoFrameThumbnail(
            path = row.filePath,
            remoteFrameUrl = row.remoteFrameUrl,
            contentDescription = "Xem video cột ${row.displayCode}",
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            onClick = { viewing = true },
        )
        if (viewing) {
            PoleVideoPlayerDialog(
                path = row.filePath.orEmpty(),
                videoUrl = row.videoUrl,
                title = row.displayCode,
                onRequestAuthorizationHeader = onRequestAuthorizationHeader,
                onDismiss = { viewing = false },
            )
        }
    } else {
        var aspect by remember(row.filePath) { mutableStateOf<Float?>(null) }
        val frame =
            aspect?.let { ratio ->
                Modifier.heightIn(max = photoMaxHeight).aspectRatio(ratio, matchHeightConstraintsFirst = true)
            } ?: Modifier.fillMaxWidth().height(photoMaxHeight)
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                modifier =
                    frame
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(onClickLabel = "Phóng to ảnh") { viewing = true },
            ) {
                AsyncImage(
                    model = row.filePath?.let(::File),
                    contentDescription = "Xem ảnh cột ${row.displayCode}",
                    contentScale = ContentScale.Fit,
                    onSuccess = { loaded ->
                        val size = loaded.painter.intrinsicSize
                        if (size.width > 0f && size.height > 0f) aspect = size.width / size.height
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                Icon(
                    imageVector = Icons.Rounded.OpenInFull,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(Spacing.sm)
                            .size(32.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f),
                                CircleShape,
                            )
                            .padding(6.dp),
                )
            }
        }
        if (viewing && row.filePath != null) {
            PhotoViewerDialog(filePath = row.filePath, onDismiss = { viewing = false })
        }
    }
}

@Composable
internal fun SurveyEvidenceSheet(
    row: PoleListRowState,
    canRetake: Boolean,
    onDismiss: () -> Unit,
    onRetake: () -> Unit,
    onRequestAuthorizationHeader: suspend () -> String?,
) {
    LuxBottomSheet(
        title = "Bằng chứng cột ${row.displayCode}",
        onDismiss = onDismiss,
        contentModifier = Modifier.testTag("survey_evidence_sheet"),
    ) {
        row.observation?.let {
            StatusBadge(text = "Lúc chụp: ${it.label}", colors = it.condition.badgeColors(), icon = it.icon)
        }
        SurveyEvidencePreview(row, onRequestAuthorizationHeader, photoMaxHeight = SHEET_PHOTO_MAX_HEIGHT)
        row.lux?.let {
            Text(
                text = "${com.luxmap.feature.survey.ui.polephoto.lux.formatLux(it.luxValue)} lux",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (canRetake) {
            LuxSecondaryButton(text = retakeLabel(row), onClick = onRetake, modifier = Modifier.fillMaxWidth())
        }
    }
}
