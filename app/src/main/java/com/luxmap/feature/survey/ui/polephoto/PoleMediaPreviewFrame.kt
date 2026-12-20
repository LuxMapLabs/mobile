package com.luxmap.feature.survey.ui.polephoto

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LuxActionPair
import com.luxmap.core.ui.components.LuxChildTopBar
import com.luxmap.core.ui.components.LuxSecondaryButton
import com.luxmap.core.ui.components.PrimaryButton
import com.luxmap.core.ui.icons.LuxIcons

private const val MEDIA_ASPECT_RATIO = 3f / 4f
private const val MAX_STAGE_SHARE = 0.40f
private const val MAX_STAGE_SHARE_WITH_FOOTER = 0.36f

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
    onExpand: (() -> Unit)? = null,
    mediaAspectRatio: Float? = null,
    media: @Composable BoxScope.() -> Unit,
) {
    PoleMediaPreviewScaffold(
        poleId = poleId,
        isSaving = isSaving,
        onClose = onClose,
        warning = warning,
        footer = footer,
        onExpand = onExpand,
        mediaAspectRatio = mediaAspectRatio,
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
    warning: String? = null,
    footer: (@Composable () -> Unit)? = null,
    onExpand: (() -> Unit)? = null,
    mediaAspectRatio: Float? = null,
    media: @Composable BoxScope.() -> Unit,
    actions: @Composable () -> Unit,
) {
    BackHandler { if (!isSaving) onClose() }
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LuxChildTopBar(
            title = poleId,
            onBack = onClose,
            titleMaxLines = 1,
            closeInsteadOfBack = true,
            navigationEnabled = !isSaving,
        )
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            // The media stage is capped to a share of the screen so the optional footer (the lux
            // card) is not pushed out of view by the tall action area below.
            val stageShare = if (footer != null) MAX_STAGE_SHARE_WITH_FOOTER else MAX_STAGE_SHARE
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().padding(start = Spacing.lg, top = Spacing.lg, end = Spacing.lg),
            ) {
                val maxStageHeight =
                    minOf(maxWidth / MEDIA_ASPECT_RATIO, LocalConfiguration.current.screenHeightDp.dp * stageShare)
                val stageHeight = mediaAspectRatio?.let { minOf(maxStageHeight, maxWidth / it) } ?: maxStageHeight
                val stageWidth = mediaAspectRatio?.let { stageHeight * it } ?: maxWidth
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.TopCenter)
                            .width(stageWidth)
                            .height(stageHeight)
                            .clip(MaterialTheme.shapes.large)
                            .background(Color.Black)
                            .testTag("pole_media_stage"),
                    contentAlignment = Alignment.Center,
                ) {
                    media()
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
                            modifier = Modifier.align(Alignment.TopEnd).padding(Spacing.sm),
                        ) {
                            Icon(
                                imageVector = LuxIcons.Maximize2,
                                contentDescription = "Mở ảnh toàn màn hình",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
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
