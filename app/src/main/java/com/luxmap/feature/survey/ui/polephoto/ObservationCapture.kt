package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Help
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.WbIncandescent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.badgeColors

// The Field Engineer's own label for a pole photo, picked right after the shutter.
enum class Observation(
    val wireValue: String,
    val label: String,
    val icon: ImageVector,
    val condition: AssetCondition,
) {
    ON("on", "Sáng", Icons.Rounded.WbIncandescent, AssetCondition.NORMAL),
    OFF("off", "Tắt", Icons.Outlined.Lightbulb, AssetCondition.OUT),
    UNSURE("unsure", "Không rõ", Icons.Rounded.Help, AssetCondition.UNKNOWN),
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

// Bottom of the photo preview: saving the photo IS picking what the engineer saw, so there is
// no separate "Dùng ảnh này" step and no AI result to wait for. Sáng/Tắt are the two big,
// filled answers (gloves, one hand, at night); "Không rõ" is the deliberate third option below.
@Composable
fun ObservationActions(
    isSaving: Boolean,
    onObserve: (Observation) -> Unit,
    observeEnabled: Boolean = true,
    stepNumber: Int? = null,
) {
    val haptics = LocalHapticFeedback.current
    var chosen by remember { mutableStateOf<Observation?>(null) }

    fun observe(observation: Observation) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        chosen = observation
        onObserve(observation)
    }
    val enabled = !isSaving && observeEnabled
    CaptureStep(number = stepNumber, title = if (isSaving) "Đang lưu…" else "Đèn đang thế nào?") {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            ObservationTile(
                observation = Observation.ON,
                enabled = enabled,
                isSavingThis = isSaving && chosen == Observation.ON,
                onClick = ::observe,
                modifier = Modifier.weight(1f),
            )
            ObservationTile(
                observation = Observation.OFF,
                enabled = enabled,
                isSavingThis = isSaving && chosen == Observation.OFF,
                onClick = ::observe,
                modifier = Modifier.weight(1f),
            )
        }
        OutlinedButton(
            onClick = { observe(Observation.UNSURE) },
            enabled = enabled,
            shape = MaterialTheme.shapes.medium,
            border =
                BorderStroke(
                    1.dp,
                    if (enabled) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
                ),
            colors =
                ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    disabledContentColor = LuxTheme.colors.disabledContent,
                ),
            modifier =
                Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("observe_${Observation.UNSURE.wireValue}"),
        ) {
            if (isSaving && chosen == Observation.UNSURE) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Icon(imageVector = Observation.UNSURE.icon, contentDescription = null)
            }
            Text(
                text = Observation.UNSURE.label,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = Spacing.sm),
            )
        }
        Text(
            text = "Chạm để lưu ngay · tự gửi khi có mạng",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ObservationTile(
    observation: Observation,
    enabled: Boolean,
    isSavingThis: Boolean,
    onClick: (Observation) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = observation.condition.badgeColors()
    Button(
        onClick = { onClick(observation) },
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(2.dp, if (enabled || isSavingThis) colors.text else colors.text.copy(alpha = 0.38f)),
        contentPadding = PaddingValues(Spacing.md),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = colors.background,
                contentColor = colors.text,
                disabledContainerColor = colors.background.copy(alpha = if (isSavingThis) 1f else 0.38f),
                disabledContentColor = colors.text.copy(alpha = if (isSavingThis) 1f else 0.38f),
            ),
        modifier = modifier.heightIn(min = 96.dp).testTag("observe_${observation.wireValue}"),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            if (isSavingThis) {
                CircularProgressIndicator(
                    modifier = Modifier.size(32.dp),
                    color = colors.text,
                    strokeWidth = 3.dp,
                )
            } else {
                Icon(imageVector = observation.icon, contentDescription = null, modifier = Modifier.size(32.dp))
            }
            Text(text = observation.label, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        }
    }
}
