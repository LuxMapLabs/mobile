package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Help
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WbIncandescent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LightStatusBarIcons
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxBottomSheet
import com.luxmap.core.ui.components.LuxSecondaryButton
import com.luxmap.core.ui.components.LuxTextButton
import com.luxmap.core.ui.components.PoleIdentificationDetails
import com.luxmap.core.ui.components.PrimaryButton
import com.luxmap.feature.survey.data.PoleListItem

// The Field Engineer's own label for a pole photo, picked right after the shutter.
enum class Observation(val wireValue: String, val label: String, val icon: ImageVector) {
    ON("on", "Sáng", Icons.Rounded.WbIncandescent),
    OFF("off", "Tắt", Icons.Rounded.Lightbulb),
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
                enabled = !isSaving && observeEnabled,
                onClick = ::observe,
                modifier = Modifier.weight(1f),
            )
            ObservationButton(
                observation = Observation.OFF,
                enabled = !isSaving && observeEnabled,
                onClick = ::observe,
                modifier = Modifier.weight(1f),
            )
        }
        LuxSecondaryButton(
            text = Observation.UNSURE.label,
            leadingIcon = Observation.UNSURE.icon,
            onClick = { observe(Observation.UNSURE) },
            enabled = !isSaving && observeEnabled,
            modifier = Modifier.fillMaxWidth().testTag("observe_${Observation.UNSURE.wireValue}"),
        )
        LuxTextButton(
            text = retakeLabel,
            onClick = onRetake,
            enabled = !isSaving,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun ObservationButton(
    observation: Observation,
    enabled: Boolean,
    onClick: (Observation) -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = { onClick(observation) },
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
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

// Route mode shows this before every camera launch: which pole is next, enough to recognise it
// on the street (segment, note, fixture, map), and that the previous pole was saved. One extra
// tap per pole, traded for not photographing the wrong lamp - the system camera cannot show
// the pole id itself.
@Composable
fun RoutePoleCard(
    poleId: String,
    poleLabel: String,
    progress: RouteProgress?,
    pole: PoleListItem?,
    previous: RouteHandoff?,
    previousLabel: String?,
    cameraWasClosed: Boolean,
    onCapture: () -> Unit,
    onRecordVideo: () -> Unit,
    onSkip: () -> Unit,
    onStop: () -> Unit,
    onOpenMap: () -> Unit,
) {
    LightStatusBarIcons()
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (progress != null) {
            Text(
                text = "Cột ${progress.index}/${progress.total}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinearProgressIndicator(
                progress = { (progress.index - 1).toFloat() / progress.total },
                drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (previous != null && !cameraWasClosed) {
            LuxBanner(
                message = previous.message(previousLabel ?: previous.poleId),
                tone = if (previous.outcome == RouteHandoff.SKIPPED) LuxBannerTone.NEUTRAL else LuxBannerTone.SUCCESS,
                modifier = Modifier.testTag("route_previous"),
            )
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = if (cameraWasClosed) "Chưa có ảnh cho cột này" else "Cột tiếp theo",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = poleLabel,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (pole != null) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    PoleIdentificationDetails(
                        poleId = pole.poleId,
                        displayCode = pole.displayCode,
                        segmentLabel = pole.segmentLabel,
                        position = pole.position,
                        segmentId = pole.segmentId,
                        note = pole.note,
                        fixtureType = pole.fixtureType,
                        lampWatt = pole.lampWatt,
                        lampCount = pole.lampCount,
                        fixtureCount = pole.fixtureCount,
                        nearSensitivePoi = pole.nearSensitivePoi,
                        lat = pole.lat,
                        lng = pole.lng,
                        onOpenMap = onOpenMap,
                    )
                }
                if (pole.lat != null && pole.lng != null) {
                    LuxSecondaryButton(
                        text = "Xem trên bản đồ",
                        leadingIcon = Icons.Rounded.Map,
                        onClick = onOpenMap,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (pole?.isMissingLocation() == true) {
            LuxBanner(message = MISSING_LOCATION_MESSAGE, tone = LuxBannerTone.WARNING)
        } else {
            PrimaryButton(
                text = "Chụp cột này",
                onClick = onCapture,
                trailingIcon = Icons.Rounded.PhotoCamera,
                branded = true,
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("route_capture"),
            )
            LuxSecondaryButton(
                text = "Quay video cột này",
                onClick = onRecordVideo,
                leadingIcon = Icons.Rounded.Videocam,
                modifier = Modifier.fillMaxWidth().testTag("route_record_video"),
            )
        }
        LuxSecondaryButton(
            text = "Bỏ qua cột này",
            onClick = onSkip,
            modifier = Modifier.fillMaxWidth().testTag("route_skip"),
        )
        LuxTextButton(
            text = "Dừng, về danh sách cột",
            onClick = onStop,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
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
