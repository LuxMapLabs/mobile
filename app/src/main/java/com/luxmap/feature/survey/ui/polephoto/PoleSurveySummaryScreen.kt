package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Help
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WbIncandescent
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.SyncStatus
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.theme.icon
import com.luxmap.core.ui.components.LuxActionPair
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.core.ui.components.LuxChildTopBar
import com.luxmap.core.ui.components.LuxConfirmDialog
import com.luxmap.core.ui.components.LuxSecondaryButton
import com.luxmap.core.ui.components.LuxSectionHeader
import com.luxmap.core.ui.components.LuxSnackbarHost
import com.luxmap.core.ui.components.LuxSubmittedDialog
import com.luxmap.core.ui.components.PrimaryButton
import com.luxmap.core.ui.components.StatusBadge
import kotlin.math.roundToInt

@Composable
fun PoleSurveySummaryRoute(
    viewModel: PoleListViewModel,
    onBack: () -> Unit,
    onRetake: (poleId: String, mediaType: String) -> Unit,
    onSurveyCompleted: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.surveyCompleteFailed.collect { reason ->
            snackbarHostState.showSnackbar("Không lưu được báo cáo: $reason")
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.aiComparisonFailed.collect {
            snackbarHostState.showSnackbar("Chưa lưu được xác nhận. Vui lòng thử lại.")
        }
    }
    (state as? PoleListUiState.Success)?.let { success ->
        PoleSurveySummaryScreen(
            state = success,
            onBack = onBack,
            onRetake = onRetake,
            onSubmit = viewModel::onComplete,
            onConfirmStatus = { localMediaId, status -> viewModel.onConfirmStatus(localMediaId, status) },
            snackbarHostState = snackbarHostState,
            onSubmittedAcknowledged = onSurveyCompleted,
        )
    }
}

// End-of-route check, shown once every pole is photographed or skipped. Lists only the poles
// where the AI read the photo differently from the engineer, or could not decide. Nothing here
// adopts the AI's answer: the engineer keeps their label or retakes the photo, and either way
// the survey can be sent - the Manager reviews these poles first.
@Composable
fun PoleSurveySummaryScreen(
    state: PoleListUiState.Success,
    onBack: () -> Unit,
    onRetake: (poleId: String, mediaType: String) -> Unit,
    onSubmit: () -> Unit,
    onConfirmStatus: (localMediaId: String, status: Observation) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onSubmittedAcknowledged: () -> Unit = {},
) {
    when (state.submissionStatus) {
        SurveySubmissionStatus.PENDING ->
            LuxSubmittedDialog(
                onDismiss = onSubmittedAcknowledged,
                title = "Báo cáo đang chờ gửi",
                message = "Báo cáo đã lưu trên máy. Ứng dụng sẽ tự gửi khi có kết nối.",
            )
        SurveySubmissionStatus.SYNCED ->
            LuxSubmittedDialog(
                onDismiss = onSubmittedAcknowledged,
                message = "Máy chủ đã nhận báo cáo và chuyển cho Quản lý duyệt.",
            )
        else -> Unit
    }
    var showConfirm by rememberSaveable { mutableStateOf(false) }
    val mismatches = state.aiMismatches
    Scaffold(
        topBar = { LuxChildTopBar(title = "Kiểm tra trước khi gửi", onBack = onBack, subtitle = state.segmentLabel) },
        snackbarHost = { LuxSnackbarHost(snackbarHostState) },
        bottomBar = {
            SummaryBottomBar(
                text = if (state.submissionStatus.canRequestReopen) "Về danh sách cột" else "Gửi khảo sát",
                enabled = state.canComplete || state.submissionStatus.canRequestReopen,
                onClick = if (state.submissionStatus.canRequestReopen) onBack else ({ showConfirm = true }),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).testTag("pole_survey_summary"),
            contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (state.submissionStatus.canRequestReopen) {
                item {
                    LuxBanner(
                        message =
                            if (state.submissionStatus == SurveySubmissionStatus.CONFLICT) {
                                "Khảo sát xung đột với trạng thái trên máy chủ. Về danh sách cột để kiểm tra."
                            } else {
                                "Chưa gửi được khảo sát. Về danh sách cột để mở lại tuyến."
                            },
                        tone = LuxBannerTone.WARNING,
                    )
                }
            }
            item {
                LuxSectionHeader(title = "Toàn tuyến · ${state.poles.size} cột")
                PoleListOverview(state)
            }
            val rejected = state.poles.filter { it.isUploadRejected && it.skipReason == null }
            if (rejected.isNotEmpty()) {
                item {
                    LuxBanner(
                        message =
                            "Máy chủ chưa nhận ảnh hoặc video của ${rejected.joinToString(", ") { it.displayCode }}. " +
                                "Quay lại danh sách để chụp hoặc quay lại, hoặc bỏ qua cột.",
                        tone = LuxBannerTone.WARNING,
                    )
                }
            }
            if (state.awaitingAiCount > 0) {
                item {
                    LuxBanner(
                        message =
                            "Chờ AI · ${state.awaitingAiCount} cột. " +
                                "Bạn có thể gửi khảo sát trong khi chờ kết quả.",
                        tone = LuxBannerTone.INFO,
                    )
                }
            }
            if (state.aiAgreementCount > 0) {
                item {
                    LuxBanner(
                        message = "AI trùng nhãn · ${state.aiAgreementCount} cột",
                        tone = LuxBannerTone.SUCCESS,
                    )
                }
            }
            if (mismatches.isNotEmpty()) {
                item {
                    LuxSectionHeader(title = "Cần đối chiếu với AI · ${mismatches.size} cột")
                    Text(
                        text = "Nhãn đã lưu khi khảo sát. Bấm Xác nhận để ghi nhận bạn đã đối chiếu.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(mismatches, key = { it.poleId }) { mismatch ->
                    MismatchCard(
                        mismatch = mismatch,
                        canEdit = !state.isCompleted,
                        onKeep = { mismatch.localMediaId?.let { onConfirmStatus(it, mismatch.observation) } },
                        onRetake = { onRetake(mismatch.poleId, mismatch.mediaType) },
                    )
                }
            }
        }
    }

    if (showConfirm && state.canComplete) {
        LuxConfirmDialog(
            title = "Gửi khảo sát tuyến?",
            message = "Kết quả ${state.poles.size} cột sẽ gửi cho Quản lý duyệt.",
            confirmLabel = "Gửi",
            dismissLabel = "Kiểm tra lại",
            confirmModifier = Modifier.testTag("confirm_survey_complete"),
            onDismiss = { showConfirm = false },
            onConfirm = {
                showConfirm = false
                onSubmit()
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MismatchCard(
    mismatch: AiMismatch,
    canEdit: Boolean,
    onKeep: () -> Unit,
    onRetake: () -> Unit,
) {
    LuxCard(modifier = Modifier.testTag("mismatch_${mismatch.poleId}")) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            if (mismatch.mediaType == "video") {
                Box(
                    modifier =
                        Modifier
                            .size(88.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = "Video cột ${mismatch.displayCode}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                AsyncImage(
                    model = mismatch.filePath,
                    contentDescription = "Ảnh cột ${mismatch.displayCode}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(88.dp).clip(MaterialTheme.shapes.small),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    text = mismatch.position?.let { "Cột $it, ${mismatch.displayCode}" } ?: mismatch.displayCode,
                    style = MaterialTheme.typography.titleMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    StatusBadge(
                        text = "Bạn: ${mismatch.observation.label}",
                        colors = mismatch.observation.condition.badgeColors(),
                        icon = mismatch.observation.icon,
                    )
                    val (aiCondition, aiIcon) = aiLook(mismatch.cvState)
                    StatusBadge(text = aiLabel(mismatch), colors = aiCondition.badgeColors(), icon = aiIcon)
                }
            }
        }
        if (mismatch.isAcknowledged) {
            StatusBadge(
                text = "Đã giữ nhãn của bạn",
                colors = SyncStatus.DONE.badgeColors(),
                icon = SyncStatus.DONE.icon(),
                modifier = Modifier.padding(top = Spacing.sm),
            )
        }
        if (canEdit) {
            val retakeLabel = if (mismatch.mediaType == "video") "Quay lại" else "Chụp lại"
            if (mismatch.isAcknowledged) {
                LuxSecondaryButton(
                    text = retakeLabel,
                    onClick = onRetake,
                    modifier = Modifier.padding(top = Spacing.md),
                )
            } else {
                LuxActionPair(
                    modifier = Modifier.padding(top = Spacing.md),
                    secondary = { LuxSecondaryButton(text = retakeLabel, onClick = onRetake, modifier = it) },
                    primary = { LuxSecondaryButton(text = "Xác nhận", onClick = onKeep, modifier = it) },
                )
            }
        }
    }
}

private fun aiLabel(mismatch: AiMismatch): String =
    when (mismatch.cvState) {
        "on", "off" -> {
            val confidence = mismatch.confidence?.let { " (${(it * 100).roundToInt()}%)" }.orEmpty()
            "AI: ${cvStateLabel(mismatch.cvState)}$confidence"
        }
        null -> if (mismatch.mediaType == "video") "AI không đọc được video" else "AI không đọc được ảnh"
        else -> "AI chưa kết luận được"
    }

@Composable
private fun SummaryBottomBar(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            PrimaryButton(
                text = text,
                onClick = onClick,
                enabled = enabled,
                branded = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.md),
            )
        }
    }
}

private fun aiLook(cvState: String?): Pair<AssetCondition, ImageVector> =
    when (cvState) {
        "on" -> AssetCondition.NORMAL to Icons.Rounded.WbIncandescent
        "off" -> AssetCondition.OUT to Icons.Outlined.Lightbulb
        else -> AssetCondition.UNKNOWN to Icons.Rounded.Help
    }
