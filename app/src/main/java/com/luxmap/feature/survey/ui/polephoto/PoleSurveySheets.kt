package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.clearFocusOnTapOutside
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxBottomSheet
import com.luxmap.core.ui.components.PrimaryButton
import com.luxmap.core.ui.icons.LuxIcons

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
    LuxBottomSheet(title = poleLabel, onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().testTag("report_method_sheet"),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (positionLabel != null) {
                Text(
                    text = positionLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (isMissingLocation) {
                LuxBanner(message = MISSING_LOCATION_MESSAGE, tone = LuxBannerTone.WARNING)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    CaptureMethodTile(
                        icon = LuxIcons.Camera,
                        label = "Chụp ảnh",
                        onClick = onChoosePhoto,
                        modifier = Modifier.weight(1f),
                    )
                    CaptureMethodTile(
                        icon = LuxIcons.Video,
                        label = "Quay video",
                        onClick = onChooseVideo,
                        modifier = Modifier.weight(1f),
                    )
                }
                SheetOptionRow(
                    icon = LuxIcons.Images,
                    label = "Chọn ảnh từ thư viện",
                    onClick = onChooseGallery,
                )
                SheetOptionRow(
                    icon = LuxIcons.Images,
                    label = "Chọn video từ thư viện",
                    onClick = onChooseVideoGallery,
                )
                Text(
                    text = "Ảnh/video có sẵn không đo lux được.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SheetOptionRow(
                icon = LuxIcons.ArrowRight,
                label = "Bỏ qua cột này",
                supporting = "Cần chọn lý do, cột sẽ không có ảnh trong báo cáo.",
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
    var writingOther by rememberSaveable { mutableStateOf(false) }
    var otherReason by rememberSaveable { mutableStateOf("") }
    LuxBottomSheet(
        title = "Vì sao bỏ qua $poleLabel?",
        onDismiss = onDismiss,
        contentModifier = Modifier.clearFocusOnTapOutside(),
    ) {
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
            SheetOptionRow(
                icon = LuxIcons.Pencil,
                label = OTHER_SKIP_REASON_LABEL,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                trailing = null,
                onClick = { writingOther = true },
                modifier = Modifier.testTag("skip_reason_other"),
            )
        }
        if (writingOther) {
            OutlinedTextField(
                value = otherReason,
                onValueChange = { otherReason = it.take(OTHER_SKIP_REASON_MAX_LENGTH) },
                label = { Text("Lý do bỏ qua") },
                supportingText = { Text("${otherReason.length}/$OTHER_SKIP_REASON_MAX_LENGTH") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().testTag("skip_reason_other_input"),
            )
            PrimaryButton(
                text = "Bỏ qua cột",
                onClick = { onPick(otherReason.trim()) },
                enabled = otherReason.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("skip_reason_other_confirm"),
            )
        }
    }
}

const val OTHER_SKIP_REASON_LABEL = "Khác"
const val OTHER_SKIP_REASON_MAX_LENGTH = 100

@Composable
private fun skipReasonIcon(reason: String): ImageVector =
    when (reason) {
        MISSING_LOCATION_REASON -> LuxIcons.MapPin
        "Không tìm thấy cột" -> LuxIcons.CircleHelp
        "Bị cây hoặc vật cản che" -> LuxIcons.TriangleAlert
        "Không tiếp cận được" -> LuxIcons.Lock
        "Cột đã bị dỡ bỏ" -> LuxIcons.CircleAlert
        else -> LuxIcons.ArrowRight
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
    trailing: ImageVector? = LuxIcons.ChevronRight,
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
