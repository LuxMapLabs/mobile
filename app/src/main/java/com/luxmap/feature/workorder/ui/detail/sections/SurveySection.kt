package com.luxmap.feature.workorder.ui.detail.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.core.ui.components.LuxSecondaryButton
import com.luxmap.core.ui.components.LuxSectionHeader
import com.luxmap.feature.survey.ui.polephoto.LabelCount
import com.luxmap.feature.survey.ui.polephoto.Observation
import com.luxmap.feature.survey.ui.polephoto.SurveyProgress

@Composable
internal fun SurveySection(
    started: Boolean,
    canStart: Boolean,
    progress: SurveyProgress?,
    routeCount: Int,
    onOpenSurvey: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        LuxSectionHeader(title = "Khảo sát tuyến")
        LuxCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                when {
                    progress != null && (started || progress.hasStarted) -> SurveyProgressSummary(progress)
                    progress != null ->
                        Text(
                            text =
                                if (routeCount > 1) {
                                    "$routeCount tuyến, ${progress.total} cột. Chụp ảnh hoặc quay video từng cột đèn."
                                } else {
                                    "Tuyến có ${progress.total} cột. Chụp ảnh hoặc quay video từng cột đèn."
                                },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    else ->
                        Text(
                            text = "Chụp ảnh hoặc quay video từng cột đèn trên tuyến.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                }
                if (started) {
                    val resume = progress?.hasStarted == true
                    LuxSecondaryButton(
                        text = if (resume) "Tiếp tục khảo sát" else "Mở danh sách cột",
                        onClick = onOpenSurvey,
                        leadingIcon =
                            if (resume) Icons.AutoMirrored.Rounded.ArrowForward else Icons.Rounded.PhotoCamera,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (canStart) {
                    Text(
                        text = "Bấm Bắt đầu ở cuối màn hình để mở danh sách cột cần chụp.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SurveyProgressSummary(progress: SurveyProgress) {
    Text(text = "Xong ${progress.done}/${progress.total} cột", style = MaterialTheme.typography.titleMedium)
    LinearProgressIndicator(
        progress = { if (progress.total == 0) 0f else progress.done.toFloat() / progress.total },
        drawStopIndicator = {},
        modifier = Modifier.fillMaxWidth().testTag("survey_route_progress"),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        LabelCount(Observation.ON, progress.onCount, Modifier.weight(1f))
        LabelCount(Observation.OFF, progress.offCount, Modifier.weight(1f))
        LabelCount(Observation.UNSURE, progress.unsureCount, Modifier.weight(1f))
    }
    if (progress.skippedCount > 0) {
        Text(
            text = "Bỏ qua ${progress.skippedCount} cột",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
