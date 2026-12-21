package com.luxmap.feature.workorder.polegps.ui.measure

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.core.ui.components.LuxSegment
import com.luxmap.core.ui.components.LuxSegmented
import com.luxmap.core.ui.components.LuxTextButton
import com.luxmap.core.ui.icons.LuxIcons
import com.luxmap.feature.workorder.polegps.data.ObservedLampState

internal fun ObservedLampState?.label(): String =
    when (this) {
        ObservedLampState.ON -> "Đèn sáng"
        ObservedLampState.OFF -> "Đèn tắt"
        null -> "Chưa ghi nhận"
    }

@Composable
private fun lampStateSegments(): List<LuxSegment<ObservedLampState?>> =
    listOf(
        LuxSegment<ObservedLampState?>(ObservedLampState.ON, "Đèn sáng", LuxIcons.Lightbulb),
        LuxSegment<ObservedLampState?>(ObservedLampState.OFF, "Đèn tắt", LuxIcons.LightbulbOff),
    )

// A pole that keeps its position (PG-24) is reported for its lamp state alone, so the state is required there.
@Composable
internal fun LampStateCard(
    selected: ObservedLampState?,
    onSelect: (ObservedLampState?) -> Unit,
    enabled: Boolean,
    required: Boolean = false,
) {
    LuxCard(contentPadding = PaddingValues(Spacing.md)) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                text = if (required) "Trạng thái đèn khi chụp (bắt buộc)" else "Trạng thái đèn khi chụp (tùy chọn)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            LuxSegmented(
                segments = lampStateSegments(),
                selected = selected,
                onSelect = onSelect,
                enabled = enabled,
            )
            if (!required && selected != null) {
                LuxTextButton(text = "Bỏ chọn", onClick = { onSelect(null) }, enabled = enabled)
            }
        }
    }
}
