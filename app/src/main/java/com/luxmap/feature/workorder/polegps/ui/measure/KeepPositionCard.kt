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

private val CHOICES =
    listOf(
        LuxSegment(false, "Cập nhật vị trí mới"),
        LuxSegment(true, "Giữ vị trí cũ"),
    )

// PG-24: a pole that already has a position is moved to the photo's position, unless the engineer keeps the old one.
@Composable
internal fun KeepPositionCard(
    keep: Boolean,
    onKeepChanged: (Boolean) -> Unit,
    enabled: Boolean,
) {
    LuxCard(contentPadding = PaddingValues(Spacing.md)) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                text = "Vị trí cột",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            LuxSegmented(segments = CHOICES, selected = keep, onSelect = onKeepChanged, enabled = enabled)
            Text(
                text =
                    if (keep) {
                        "Vị trí cột giữ nguyên, chỉ ghi trạng thái đèn."
                    } else {
                        "Cột sẽ được dời tới vị trí chụp ảnh khi phiếu được duyệt."
                    },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
