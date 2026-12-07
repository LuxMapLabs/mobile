package com.luxmap.feature.workorder.polegps.ui.measure

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.WbIncandescent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.core.ui.components.LuxSegment
import com.luxmap.core.ui.components.LuxSegmented
import com.luxmap.feature.workorder.polegps.data.ObservedLampState

internal fun ObservedLampState?.label(): String =
    when (this) {
        ObservedLampState.ON -> "Đèn sáng"
        ObservedLampState.OFF -> "Đèn tắt"
        null -> "Không rõ"
    }

private val SEGMENTS =
    listOf(
        LuxSegment<ObservedLampState?>(ObservedLampState.ON, "Đèn sáng", Icons.Rounded.WbIncandescent),
        LuxSegment<ObservedLampState?>(ObservedLampState.OFF, "Đèn tắt", Icons.Rounded.Lightbulb),
        LuxSegment<ObservedLampState?>(null, "Không rõ"),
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
                text = if (required) "Trạng thái đèn khi chụp (bắt buộc)" else "Trạng thái đèn khi chụp (tuỳ chọn)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (required) {
                Text(
                    text = "Cột đã có toạ độ: vị trí giữ nguyên, chỉ ghi trạng thái đèn.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LuxSegmented(
                segments = if (required) SEGMENTS.filter { it.value != null } else SEGMENTS,
                selected = selected,
                onSelect = onSelect,
                enabled = enabled,
            )
        }
    }
}
