package com.luxmap.feature.survey.ui.polephoto.lux

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LuxTextButton
import com.luxmap.core.ui.components.PrimaryButton
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val VI = Locale.forLanguageTag("vi")
private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", VI)
private const val DAYLIGHT_HINT_LUX = 200.0

fun formatLux(value: Double): String = String.format(VI, "%.2f", value)

// The lux step of the capture review: one compact row (title + the one action that fits the
// state), expanded only while a reading is being taken.
@Composable
fun LuxMeasureCard(
    state: LuxCardUiState,
    isEnabled: Boolean,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onPair: () -> Unit,
    onRequestPermission: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onRetryConnect: () -> Unit,
    onRecord: () -> Unit,
    onRemeasure: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val action: Pair<String, () -> Unit> =
        when (state) {
            LuxCardUiState.Collapsed -> "Đo" to onExpand
            LuxCardUiState.NotPaired -> "Ghép nối" to onPair
            LuxCardUiState.PermissionMissing -> "Cấp quyền" to onRequestPermission
            LuxCardUiState.BluetoothOff -> "Bật Bluetooth" to onEnableBluetooth
            LuxCardUiState.Disconnected, LuxCardUiState.Unreachable -> "Thử lại" to onRetryConnect
            is LuxCardUiState.Recorded -> "Đo lại" to onRemeasure
            LuxCardUiState.Connecting, is LuxCardUiState.Live -> "Không đo" to onCollapse
        }
    Column(
        modifier = modifier.fillMaxWidth().testTag("lux_step"),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Đo lux · tuỳ chọn",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            LuxTextButton(text = action.first, onClick = action.second, enabled = isEnabled)
        }
        when (state) {
            LuxCardUiState.Collapsed -> Unit
            LuxCardUiState.NotPaired -> StatusLine("Chưa ghép máy đo lux.")
            LuxCardUiState.PermissionMissing -> StatusLine("Cần quyền Bluetooth để kết nối máy đo.")
            LuxCardUiState.BluetoothOff -> StatusLine("Bluetooth đang tắt.")
            LuxCardUiState.Disconnected -> StatusLine("Mất kết nối máy đo.")
            LuxCardUiState.Unreachable ->
                StatusLine("Không kết nối được máy đo. Kiểm tra máy đo đã bật và ở gần điện thoại.")
            LuxCardUiState.Connecting -> Connecting()
            is LuxCardUiState.Live -> Live(state = state, isEnabled = isEnabled, onRecord = onRecord)
            is LuxCardUiState.Recorded -> Recorded(state)
        }
    }
}

@Composable
private fun StatusLine(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Connecting() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        StatusLine("Đang kết nối máy đo…")
    }
}

@Composable
private fun Live(
    state: LuxCardUiState.Live,
    isEnabled: Boolean,
    onRecord: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    text = state.latestLux?.let(::formatLux) ?: "—",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "lux",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = Spacing.xs),
                )
            }
            Text(
                text =
                    if (state.stableLux != null) {
                        "Số đã ổn định"
                    } else {
                        "Giữ yên máy đo… (${state.sampleCount}/${state.requiredSamples})"
                    },
                style = MaterialTheme.typography.bodyMedium,
                color =
                    if (state.stableLux != null) {
                        LuxTheme.colors.success
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
        PrimaryButton(text = "Ghi nhận", onClick = onRecord, enabled = isEnabled && state.stableLux != null)
    }
    Text(
        text = "Số đo tương đối. Giữ máy đo yên dưới cột, cảm biến hướng lên đèn.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    DaylightHint(state.latestLux)
}

@Composable
private fun Recorded(state: LuxCardUiState.Recorded) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            text = "${formatLux(state.lux)} lux (tương đối)",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = LuxTheme.colors.success,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = "Đã ghi ${TIME_FORMAT.format(state.measuredAt.atZone(ZoneId.systemDefault()))}",
            style = MaterialTheme.typography.bodyMedium,
            color = LuxTheme.colors.success,
        )
    }
    DaylightHint(state.lux)
}

@Composable
private fun DaylightHint(value: Double?) {
    if (value != null && value > DAYLIGHT_HINT_LUX) {
        Text(
            text = "Số đo cao, có thể đang đo ban ngày.",
            style = MaterialTheme.typography.bodySmall,
            color = LuxTheme.colors.warning,
        )
    }
}
