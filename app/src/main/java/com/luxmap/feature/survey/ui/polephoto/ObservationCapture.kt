package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Help
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.WbIncandescent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.ui.components.LuxBottomSheet
import com.luxmap.core.ui.components.LuxSecondaryButton
import com.luxmap.core.ui.components.LuxTextButton

// The Field Engineer's own label for a pole photo, picked right after the shutter.
enum class Observation(val wireValue: String, val label: String, val icon: ImageVector) {
    ON("on", "Sáng", Icons.Rounded.WbIncandescent),
    OFF("off", "Tắt", Icons.Outlined.Lightbulb),
    UNSURE("unsure", "Không rõ", Icons.Rounded.Help),
    ;

    companion object {
        fun fromWire(value: String?): Observation? = entries.firstOrNull { it.wireValue == value }
    }
}

const val MISSING_LOCATION_REASON = "Cột chưa có vị trí"
const val MISSING_LOCATION_MESSAGE =
    "Cột chưa có vị trí nên máy chủ không nhận ảnh. Hãy bỏ qua cột này và báo Quản lý giao đo GPS."

val SKIP_REASONS =
    listOf(
        "Không tìm thấy cột",
        "Bị cây hoặc vật cản che",
        "Không tiếp cận được",
        "Cột đã bị dỡ bỏ",
    )

fun routeTitle(
    poleLabel: String,
    progress: RouteProgress?,
): String = progress?.let { "Cột ${it.index}/${it.total}, $poleLabel" } ?: poleLabel

// Bottom of the photo preview: saving the photo IS picking what the engineer saw, so there is
// no separate "Dùng ảnh này" step and no AI result to wait for. Sáng/Tắt are the two big,
// filled answers (gloves, one hand, at night); "Không rõ" is the deliberate third option below.
@Composable
fun ObservationActions(
    isSaving: Boolean,
    retakeLabel: String,
    onObserve: (Observation) -> Unit,
    onRetake: () -> Unit,
    observeEnabled: Boolean = true,
    savedHint: String = "Chọn xong, ảnh được lưu ngay.",
) {
    val haptics = LocalHapticFeedback.current

    fun observe(observation: Observation) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onObserve(observation)
    }
    Column(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            text = if (isSaving) "Đang lưu…" else "Đèn đang thế nào?",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = savedHint,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            ObservationButton(
                observation = Observation.ON,
                condition = AssetCondition.NORMAL,
                enabled = !isSaving && observeEnabled,
                onClick = ::observe,
                modifier = Modifier.weight(1f),
            )
            ObservationButton(
                observation = Observation.OFF,
                condition = AssetCondition.OUT,
                enabled = !isSaving && observeEnabled,
                onClick = ::observe,
                modifier = Modifier.weight(1f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            LuxSecondaryButton(
                text = Observation.UNSURE.label,
                leadingIcon = Observation.UNSURE.icon,
                onClick = { observe(Observation.UNSURE) },
                enabled = !isSaving && observeEnabled,
                modifier = Modifier.weight(1f).testTag("observe_${Observation.UNSURE.wireValue}"),
            )
            LuxTextButton(
                text = retakeLabel,
                onClick = onRetake,
                enabled = !isSaving,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ObservationButton(
    observation: Observation,
    condition: AssetCondition,
    enabled: Boolean,
    onClick: (Observation) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = condition.badgeColors()
    Button(
        onClick = { onClick(observation) },
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        border = if (enabled) BorderStroke(2.dp, colors.text) else null,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = colors.background,
                contentColor = colors.text,
                disabledContainerColor = colors.background.copy(alpha = 0.4f),
                disabledContentColor = colors.text.copy(alpha = 0.5f),
            ),
        modifier = modifier.heightIn(min = 72.dp).testTag("observe_${observation.wireValue}"),
    ) {
        Icon(imageVector = observation.icon, contentDescription = null, modifier = Modifier.size(28.dp))
        Text(
            text = observation.label,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            modifier = Modifier.padding(start = Spacing.sm),
        )
    }
}

fun RouteHandoff.message(label: String = poleId): String =
    when (outcome) {
        RouteHandoff.SKIPPED -> "Đã bỏ qua $label"
        else -> "Đã lưu $label: ${Observation.fromWire(outcome)?.label.orEmpty()}"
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
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(role = Role.Button) { onPick(reason) }
                            .padding(vertical = Spacing.md),
                )
            }
        }
    }
}
