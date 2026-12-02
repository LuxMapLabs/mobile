package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luxmap.core.common.poleLampLabel
import com.luxmap.core.common.polePositionLabel
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LightStatusBarIcons
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxSecondaryButton
import com.luxmap.core.ui.components.PrimaryButton
import com.luxmap.core.ui.components.StatusBadge
import com.luxmap.feature.survey.data.PoleListItem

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
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        RouteTopRow(
            progress = progress,
            canOpenMap = pole?.lat != null && pole.lng != null,
            onStop = onStop,
            onOpenMap = onOpenMap,
        )
        if (progress != null) {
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
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterVertically),
        ) {
            Text(
                text = if (cameraWasClosed) "Chưa có ảnh cho cột này" else "Cột tiếp theo",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = poleLabel,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (pole != null) PoleRecognitionFacts(pole)
        }
        RouteActions(
            canCapture = pole?.isMissingLocation() != true,
            onCapture = onCapture,
            onRecordVideo = onRecordVideo,
            onSkip = onSkip,
        )
    }
}

@Composable
private fun RouteTopRow(
    progress: RouteProgress?,
    canOpenMap: Boolean,
    onStop: () -> Unit,
    onOpenMap: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onStop, modifier = Modifier.testTag("route_stop")) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Dừng, về danh sách cột",
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = progress?.let { "Cột ${it.index}/${it.total}" }.orEmpty(),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(start = Spacing.xs),
        )
        if (canOpenMap) {
            IconButton(onClick = onOpenMap, modifier = Modifier.testTag("route_map")) {
                Icon(
                    imageVector = Icons.Rounded.Map,
                    contentDescription = "Xem trên bản đồ",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun PoleRecognitionFacts(pole: PoleListItem) {
    val position = polePositionLabel(pole.position, pole.segmentLabel ?: pole.segmentId)
    val lamp = poleLampLabel(pole.fixtureType, pole.lampWatt, pole.lampCount, pole.fixtureCount)
    position?.let {
        Text(text = it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    pole.note?.takeIf { it.isNotBlank() }?.let {
        Text(
            text = it,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
    }
    lamp?.let {
        Text(text = it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (pole.nearSensitivePoi == true) {
        StatusBadge(text = "Gần trường/cầu", colors = LuxTheme.status.kind)
    }
}

@Composable
private fun RouteActions(
    canCapture: Boolean,
    onCapture: () -> Unit,
    onRecordVideo: () -> Unit,
    onSkip: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        if (canCapture) {
            PrimaryButton(
                text = "Chụp cột này",
                onClick = onCapture,
                trailingIcon = Icons.Rounded.PhotoCamera,
                branded = true,
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("route_capture"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                LuxSecondaryButton(
                    text = "Quay video",
                    onClick = onRecordVideo,
                    leadingIcon = Icons.Rounded.Videocam,
                    modifier = Modifier.weight(1f).testTag("route_record_video"),
                )
                LuxSecondaryButton(
                    text = "Bỏ qua",
                    onClick = onSkip,
                    modifier = Modifier.weight(1f).testTag("route_skip"),
                )
            }
        } else {
            LuxBanner(message = MISSING_LOCATION_MESSAGE, tone = LuxBannerTone.WARNING)
            LuxSecondaryButton(
                text = "Bỏ qua cột này",
                onClick = onSkip,
                modifier = Modifier.fillMaxWidth().testTag("route_skip"),
            )
        }
    }
}
