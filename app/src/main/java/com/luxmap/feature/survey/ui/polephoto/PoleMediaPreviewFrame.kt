package com.luxmap.feature.survey.ui.polephoto

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LightStatusBarIcons
import com.luxmap.core.ui.components.LuxActionPair
import com.luxmap.core.ui.components.LuxSecondaryButton
import com.luxmap.core.ui.components.PrimaryButton

private const val MEDIA_ASPECT_RATIO = 3f / 4f
private const val MAX_STAGE_SHARE = 0.40f
private const val MAX_STAGE_SHARE_WITH_FOOTER = 0.20f
private val MIN_FILLED_STAGE = 160.dp
private val MAX_FILLED_STAGE_EXTRAS = 280.dp

@Composable
fun PoleMediaPreviewFrame(
    poleId: String,
    isSaving: Boolean,
    retakeLabel: String,
    confirmLabel: String,
    onClose: () -> Unit,
    onRetake: () -> Unit,
    onConfirm: () -> Unit,
    confirmEnabled: Boolean = true,
    warning: String? = null,
    keepRetakeLabelOnOneLine: Boolean = false,
    footer: (@Composable () -> Unit)? = null,
    media: @Composable BoxScope.() -> Unit,
) {
    PoleMediaPreviewScaffold(
        poleId = poleId,
        isSaving = isSaving,
        onClose = onClose,
        warning = warning,
        footer = footer,
        media = media,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(Spacing.lg)) {
            val stackActions =
                keepRetakeLabelOnOneLine && !retakeLabelFitsHalfWidth(retakeLabel, maxWidth)
            LuxActionPair(
                stackActions = stackActions,
                secondary = {
                    LuxSecondaryButton(text = retakeLabel, onClick = onRetake, enabled = !isSaving, modifier = it)
                },
                primary = {
                    PrimaryButton(
                        text = if (isSaving) "Đang lưu…" else confirmLabel,
                        onClick = onConfirm,
                        enabled = confirmEnabled && !isSaving,
                        isLoading = isSaving,
                        modifier = it,
                    )
                },
            )
        }
    }
}

// Same frame as PoleMediaPreviewFrame, with the caller's own action area at the bottom.
@Composable
fun PoleMediaPreviewScaffold(
    poleId: String,
    isSaving: Boolean,
    onClose: () -> Unit,
    overline: String? = null,
    warning: String? = null,
    footer: (@Composable () -> Unit)? = null,
    fillStage: Boolean = false,
    media: @Composable BoxScope.() -> Unit,
    actions: @Composable () -> Unit,
) {
    LightStatusBarIcons()
    BackHandler { if (!isSaving) onClose() }
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            IconButton(onClick = onClose, enabled = !isSaving) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Đóng",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Column {
                if (overline != null) {
                    Text(
                        text = overline,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = poleId,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (fillStage) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().heightIn(min = MIN_FILLED_STAGE).background(Color.Black),
                contentAlignment = Alignment.Center,
                content = media,
            )
            if (warning != null || footer != null) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = MAX_FILLED_STAGE_EXTRAS)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    if (warning != null) {
                        Text(
                            text = warning,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    footer?.invoke()
                }
            }
        } else {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                // The media stage is capped to a share of the screen so the optional footer (the lux
                // card) is not pushed out of view by the tall action area below.
                val stageShare = if (footer != null) MAX_STAGE_SHARE_WITH_FOOTER else MAX_STAGE_SHARE
                BoxWithConstraints(modifier = Modifier.fillMaxWidth().background(Color.Black)) {
                    val stageHeight =
                        minOf(maxWidth / MEDIA_ASPECT_RATIO, LocalConfiguration.current.screenHeightDp.dp * stageShare)
                    Box(
                        modifier = Modifier.fillMaxWidth().height(stageHeight),
                        contentAlignment = Alignment.Center,
                        content = media,
                    )
                }
                if (warning != null) {
                    Text(
                        text = warning,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = Spacing.lg),
                    )
                }
                if (footer != null) {
                    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg)) { footer() }
                }
            }
        }
        actions()
    }
}

@Composable
private fun retakeLabelFitsHalfWidth(
    label: String,
    availableWidth: Dp,
): Boolean {
    val textWidth = rememberTextMeasurer().measure(label, style = MaterialTheme.typography.labelLarge).size.width
    val padding = ButtonDefaults.ContentPadding
    val direction = LocalLayoutDirection.current
    val buttonPadding = padding.calculateLeftPadding(direction) + padding.calculateRightPadding(direction)
    val halfWidth = (availableWidth - Spacing.sm) / 2
    return with(LocalDensity.current) { textWidth <= (halfWidth - buttonPadding).toPx() }
}
