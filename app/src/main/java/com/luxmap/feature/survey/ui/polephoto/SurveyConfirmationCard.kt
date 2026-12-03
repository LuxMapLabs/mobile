package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Help
import androidx.compose.material.icons.rounded.WbIncandescent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.luxmap.core.theme.SyncStatus
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.theme.icon
import com.luxmap.core.ui.components.LuxActionPair
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.core.ui.components.LuxSecondaryButton
import com.luxmap.core.ui.components.LuxSegment
import com.luxmap.core.ui.components.LuxSegmented
import com.luxmap.core.ui.components.LuxTextButton
import com.luxmap.core.ui.components.PrimaryButton
import com.luxmap.core.ui.components.StatusBadge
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
) {
    val seen = row.observation ?: return
    val confirmed = row.confirmedStatus
    LuxCard(modifier = Modifier.testTag("confirm_card_${row.poleId}")) {
        if (confirmed != null) {
            ConfirmedRow(row, confirmed, canEdit, onChange, onRequestAuthorizationHeader)
            return@LuxCard
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            SurveyPoleHeader(row, seen, canPlayVideo = true, onRequestAuthorizationHeader)
            when {
                canEdit ->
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

@Composable
internal fun SurveyMatchRow(row: PoleListRowState) {
    val seen = row.observation ?: return
    Box(modifier = Modifier.padding(Spacing.md).testTag("match_card_${row.poleId}")) {
        SurveyPoleHeader(row, seen, canPlayVideo = false, thumbSize = 56.dp)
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
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        MediaThumbnail(row, canPlayVideo, onRequestAuthorizationHeader, thumbSize)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                text = row.position?.let { "Cột $it · ${row.displayCode}" } ?: row.displayCode,
                style = MaterialTheme.typography.titleMedium,
            )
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
                text = "Chốt",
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
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        MediaThumbnail(row, canPlayVideo = true, onRequestAuthorizationHeader, size = 48.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                text = row.position?.let { "Cột $it · ${row.displayCode}" } ?: row.displayCode,
                style = MaterialTheme.typography.titleSmall,
            )
            StatusBadge(
                text = "Đã chốt: ${status.label}",
                colors = SyncStatus.DONE.badgeColors(),
                icon = SyncStatus.DONE.icon(),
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
        AsyncImage(
            model = row.filePath,
            contentDescription = "Ảnh cột ${row.displayCode}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(MaterialTheme.shapes.small),
        )
    }
}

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
