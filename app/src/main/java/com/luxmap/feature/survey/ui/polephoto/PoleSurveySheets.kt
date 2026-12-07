package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxBottomSheet

@Composable
internal fun ReportMethodSheet(
    poleLabel: String,
    positionLabel: String?,
    isMissingLocation: Boolean,
    onDismiss: () -> Unit,
    onChoosePhoto: () -> Unit,
    onChooseGallery: () -> Unit,
    onChooseVideo: () -> Unit,
    onChooseVideoGallery: () -> Unit,
    onChooseSkip: () -> Unit,
) {
    var showGallery by rememberSaveable { mutableStateOf(false) }
    LuxBottomSheet(title = poleLabel, onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().testTag("report_method_sheet"),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (positionLabel != null) {
                Text(
                    text = positionLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isMissingLocation) {
                LuxBanner(message = MISSING_LOCATION_MESSAGE, tone = LuxBannerTone.WARNING)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    CaptureMethodTile(
                        icon = Icons.Rounded.PhotoCamera,
                        label = "Chụp ảnh",
                        onClick = onChoosePhoto,
                        modifier = Modifier.weight(1f),
                    )
                    CaptureMethodTile(
                        icon = Icons.Rounded.Videocam,
                        label = "Quay video",
                        onClick = onChooseVideo,
                        modifier = Modifier.weight(1f),
                    )
                }
                SheetOptionRow(
                    icon = Icons.Rounded.PhotoLibrary,
                    label = "Chọn từ thư viện",
                    supporting = "Không đo lux được",
                    trailing = if (showGallery) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    onClick = { showGallery = !showGallery },
                )
                if (showGallery) {
                    SheetOptionRow(
                        icon = Icons.Rounded.PhotoLibrary,
                        label = "Ảnh từ thư viện",
                        onClick = onChooseGallery,
                        modifier = Modifier.padding(start = Spacing.xl),
                    )
                    SheetOptionRow(
                        icon = Icons.Rounded.VideoLibrary,
                        label = "Video từ thư viện",
                        onClick = onChooseVideoGallery,
                        modifier = Modifier.padding(start = Spacing.xl),
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SheetOptionRow(
                icon = Icons.Rounded.SkipNext,
                label = "Bỏ qua cột này",
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = onChooseSkip,
            )
        }
    }
}

@Composable
fun SkipReasonSheet(
    poleLabel: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
    isMissingLocation: Boolean = false,
) {
    val reasons = if (isMissingLocation) listOf(MISSING_LOCATION_REASON) + SKIP_REASONS else SKIP_REASONS
    LuxBottomSheet(title = "Vì sao bỏ qua $poleLabel?", onDismiss = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth()) {
            reasons.forEach { reason ->
                SheetOptionRow(
                    icon = skipReasonIcon(reason),
                    label = reason,
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    trailing = null,
                    onClick = { onPick(reason) },
                )
            }
        }
    }
}

private fun skipReasonIcon(reason: String): ImageVector =
    when (reason) {
        MISSING_LOCATION_REASON -> Icons.Rounded.LocationOff
        "Không tìm thấy cột" -> Icons.Rounded.SearchOff
        "Bị cây hoặc vật cản che" -> Icons.Rounded.Park
        "Không tiếp cận được" -> Icons.Rounded.Block
        "Cột đã bị dỡ bỏ" -> Icons.Rounded.DeleteOutline
        else -> Icons.Rounded.SkipNext
    }

@Composable
private fun CaptureMethodTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier.heightIn(min = 104.dp),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterVertically),
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(32.dp))
            Text(text = label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun SheetOptionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    trailing: ImageVector? = Icons.Rounded.ChevronRight,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = iconTint)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            if (supporting != null) {
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (trailing != null) {
            Icon(imageVector = trailing, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
