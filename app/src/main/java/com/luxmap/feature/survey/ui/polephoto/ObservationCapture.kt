package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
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
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.ui.icons.LuxIcons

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

@Composable
fun Observation.luxIcon(): ImageVector =
    when (this) {
        Observation.ON -> LuxIcons.Lightbulb
        Observation.OFF -> LuxIcons.LightbulbOff
        Observation.UNSURE -> LuxIcons.CircleHelp
    }

val PICKABLE_OBSERVATIONS = listOf(Observation.ON, Observation.OFF)

fun countedObservations(countOf: (Observation) -> Int): List<Observation> =
    Observation.entries.filter { it != Observation.UNSURE || countOf(it) > 0 }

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
// no separate "Dùng ảnh này" step and no AI result to wait for. Sáng/Tắt sit in one
// row of filled answers that stay well above the 48dp target (gloves, one hand, at night).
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
            PICKABLE_OBSERVATIONS.forEach { observation ->
                ObservationTile(
                    observation = observation,
                    enabled = enabled,
                    isSavingThis = isSaving && chosen == observation,
                    onClick = ::observe,
                    modifier = Modifier.weight(1f),
                )
            }
        }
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
        contentPadding = PaddingValues(horizontal = Spacing.xs, vertical = Spacing.sm),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = colors.background,
                contentColor = colors.text,
                disabledContainerColor = colors.background.copy(alpha = if (isSavingThis) 1f else 0.38f),
                disabledContentColor = colors.text.copy(alpha = if (isSavingThis) 1f else 0.38f),
            ),
        modifier = modifier.heightIn(min = 64.dp).testTag("observe_${observation.wireValue}"),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            if (isSavingThis) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = colors.text,
                    strokeWidth = 3.dp,
                )
            } else {
                Icon(imageVector = observation.luxIcon(), contentDescription = null, modifier = Modifier.size(24.dp))
            }
            Text(text = observation.label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}
