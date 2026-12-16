package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.Dimens
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.BottomActionBar
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.core.ui.components.LuxChildTopBar
import com.luxmap.core.ui.components.LuxConfirmDialog
import com.luxmap.core.ui.components.LuxSectionHeader
import com.luxmap.core.ui.components.LuxSnackbarHost
import com.luxmap.core.ui.components.LuxSubmittedDialog
import com.luxmap.core.ui.components.LuxTextButton
import kotlinx.coroutines.withTimeoutOrNull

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
            snackbarHostState.showSnackbar("Chưa lưu được trạng thái đã xác nhận. Vui lòng thử lại.")
        }
    }
    (state as? PoleListUiState.Success)?.let { success ->
        PoleSurveySummaryScreen(
            state = success,
            onBack = onBack,
            onRetake = onRetake,
            onSubmit = viewModel::onComplete,
            onConfirmStatus = viewModel::onConfirmStatus,
            onChangeStatus = viewModel::onChangeStatus,
            onWaiveLux = viewModel::onWaiveLux,
            onRequestAuthorizationHeader = viewModel::currentAuthorizationHeader,
            snackbarHostState = snackbarHostState,
            onSubmittedAcknowledged = onSurveyCompleted,
        )
    }
}

// End-of-route check. Poles the AI read differently from the engineer, could not read, or that the
// engineer marked "Không rõ" must be settled to Sáng or Tắt here before the survey can be sent;
// that settled status is what reaches the server. The capture label is never overwritten.
@Composable
fun PoleSurveySummaryScreen(
    state: PoleListUiState.Success,
    onBack: () -> Unit,
    onRetake: (poleId: String, mediaType: String) -> Unit,
    onSubmit: () -> Unit,
    onConfirmStatus: (localMediaId: String, status: Observation, note: String?) -> Unit,
    onChangeStatus: (localMediaId: String) -> Unit,
    onRequestAuthorizationHeader: suspend () -> String? = { null },
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onSubmittedAcknowledged: () -> Unit = {},
    onWaiveLux: (localMediaId: String, reason: String) -> Unit = { _, _ -> },
) {
    var submittedAcknowledged by rememberSaveable { mutableStateOf(false) }
    val isSubmitted =
        state.submissionStatus == SurveySubmissionStatus.PENDING ||
            state.submissionStatus == SurveySubmissionStatus.SYNCED
    if (isSubmitted && !submittedAcknowledged) {
        LuxSubmittedDialog(
            onDismiss = {
                submittedAcknowledged = true
                onSubmittedAcknowledged()
            },
            title = "Đã lưu báo cáo",
            message =
                "Ứng dụng sẽ tự gửi cho Quản lý, kể cả khi đang mất mạng. " +
                    "Trạng thái gửi xem ở chi tiết lệnh.",
        )
    }
    var showConfirm by rememberSaveable { mutableStateOf(false) }
    var showMatching by rememberSaveable { mutableStateOf(false) }
    val disputed = state.needsConfirmation
    var expandedPoleId by rememberSaveable { mutableStateOf<String?>(null) }
    val activePoleId = expandedPoleId ?: disputed.firstOrNull { it.confirmedStatus == null }?.poleId
    val matching = state.poles.filter { it.reviewGroup() == SurveyReviewGroup.MATCHES_AI }
    val canReopen = state.submissionStatus.canRequestReopen
    val rejected = state.poles.filter { it.isUploadRejected && it.skipReason == null }
    val failedLux = state.poles.filter { it.skipReason == null && it.lux?.isSyncFailed == true }
    var waivingMediaId by rememberSaveable { mutableStateOf<String?>(null) }
    var waiverReason by rememberSaveable { mutableStateOf("") }
    val notes =
        listOfNotNull(
            rejected.takeIf { it.isNotEmpty() }?.let { poles ->
                "Máy chủ chưa nhận ảnh hoặc video của ${poles.joinToString(", ") { it.displayCode }}. " +
                    "Quay lại danh sách để chụp lại hoặc bỏ qua cột."
            },
            state.awaitingAiCount.takeIf { it > 0 }?.let {
                "$it cột đang chờ AI. Bạn vẫn gửi khảo sát được trong khi chờ."
            },
        )
    val listState = rememberLazyListState()
    val firstDisputedIndex = 1 + (if (canReopen) 1 else 0) + (if (notes.isNotEmpty()) 1 else 0) + failedLux.size + 1
    var lastUnconfirmed by remember { mutableIntStateOf(state.unconfirmedCount) }
    LaunchedEffect(state.unconfirmedCount) {
        if (state.unconfirmedCount < lastUnconfirmed) {
            val next = disputed.indexOfFirst { it.confirmedStatus == null }
            if (next >= 0) {
                expandedPoleId = disputed[next].poleId
                val target = firstDisputedIndex + next
                listState.animateScrollToItem(target)
                withTimeoutOrNull(EXPANDED_CARD_SETTLE_MS) {
                    snapshotFlow { listState.hiddenBottomOf(target) }.collect { hidden ->
                        if (hidden > 0) listState.animateScrollBy(hidden.toFloat())
                    }
                }
            }
        }
        lastUnconfirmed = state.unconfirmedCount
    }
    Scaffold(
        topBar = { LuxChildTopBar(title = "Kiểm tra trước khi gửi", onBack = onBack, titleMaxLines = 1) },
        snackbarHost = { LuxSnackbarHost(snackbarHostState) },
        bottomBar = {
            SummaryBottomBar(
                text =
                    when {
                        canReopen -> "Về danh sách cột"
                        state.submissionStatus == SurveySubmissionStatus.PENDING -> "Đang chờ đồng bộ"
                        state.submissionStatus == SurveySubmissionStatus.SYNCED -> "Đã gửi Quản lý"
                        else -> "Gửi khảo sát"
                    },
                hint =
                    "Còn ${state.unconfirmedCount} cột cần xác nhận"
                        .takeIf { !canReopen && !state.isCompleted && state.unconfirmedCount > 0 },
                enabled = state.canComplete || canReopen,
                onClick = if (canReopen) onBack else ({ showConfirm = true }),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding).testTag("pole_survey_summary"),
            contentPadding = PaddingValues(bottom = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item { PoleListOverview(state) }
            if (canReopen) {
                item {
                    Gutter {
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
            }
            if (notes.isNotEmpty()) {
                item {
                    Gutter {
                        LuxBanner(
                            title = "Lưu ý",
                            message = notes.joinToString("\n") { if (notes.size > 1) "• $it" else it },
                            tone = if (rejected.isNotEmpty()) LuxBannerTone.WARNING else LuxBannerTone.INFO,
                            modifier = Modifier.testTag("summary_notes"),
                        )
                    }
                }
            }
            items(failedLux, key = { "lux_${it.poleId}" }) { row ->
                Gutter {
                    LuxCard {
                        Text(
                            "Số lux của ${row.displayCode} chưa gửi được",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            "Bạn có thể thử đồng bộ lại hoặc ghi lý do gửi báo cáo thiếu số đo này.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        LuxTextButton(
                            text = "Gửi thiếu số đo",
                            enabled = row.localMediaId != null,
                            onClick = {
                                waiverReason = ""
                                waivingMediaId = row.localMediaId
                            },
                        )
                    }
                }
            }
            if (disputed.isNotEmpty()) {
                item {
                    val settled = disputed.size - state.unconfirmedCount
                    Column(Modifier.padding(horizontal = Spacing.lg)) {
                        LuxSectionHeader(title = "Cần xử lý", count = disputed.size)
                        Text(
                            text =
                                "Đã xác nhận $settled/${disputed.size}. " +
                                    "Xem ảnh và kết quả AI, chọn trạng thái đúng của đèn rồi bấm Xác nhận.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(disputed, key = { it.poleId }) { row ->
                    Gutter {
                        SurveyConfirmationCard(
                            row = row,
                            canEdit = !state.isCompleted,
                            onConfirm = { status, note -> row.localMediaId?.let { onConfirmStatus(it, status, note) } },
                            onChange = {
                                expandedPoleId = row.poleId
                                row.localMediaId?.let(onChangeStatus)
                            },
                            onRetake = { onRetake(row.poleId, row.mediaType) },
                            onRequestAuthorizationHeader = onRequestAuthorizationHeader,
                            expanded = row.poleId == activePoleId,
                            onExpand = { expandedPoleId = row.poleId },
                            routeLabel = state.routeLabelOf(row),
                        )
                    }
                }
            }
            if (matching.isNotEmpty()) {
                item {
                    Gutter {
                        MatchGroupHeader(
                            count = matching.size,
                            expanded = showMatching,
                            onToggle = { showMatching = !showMatching },
                        )
                    }
                }
                if (showMatching) {
                    item {
                        Gutter {
                            LuxCard(contentPadding = PaddingValues(0.dp)) {
                                Column {
                                    matching.forEachIndexed { index, row ->
                                        if (index > 0) {
                                            HorizontalDivider(
                                                color = MaterialTheme.colorScheme.outlineVariant,
                                            )
                                        }
                                        SurveyMatchRow(row, routeLabel = state.routeLabelOf(row))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    waivingMediaId?.let { mediaId ->
        AlertDialog(
            onDismissRequest = { waivingMediaId = null },
            title = { Text("Gửi thiếu số đo lux?") },
            text = {
                OutlinedTextField(
                    value = waiverReason,
                    onValueChange = { waiverReason = it.take(500) },
                    label = { Text("Lý do (ít nhất 10 ký tự)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                LuxTextButton(
                    text = "Xác nhận lý do",
                    enabled = waiverReason.trim().length >= 10,
                    onClick = {
                        onWaiveLux(mediaId, waiverReason.trim())
                        waivingMediaId = null
                    },
                )
            },
            dismissButton = { LuxTextButton(text = "Quay lại", onClick = { waivingMediaId = null }) },
        )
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

@Composable
private fun SummaryBottomBar(
    text: String,
    hint: String?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        BottomActionBar(ctaText = text, onCtaClick = onClick, ctaEnabled = enabled, progressText = hint)
    }
}

@Composable
private fun Gutter(content: @Composable () -> Unit) {
    Box(Modifier.padding(horizontal = Spacing.lg)) { content() }
}

@Composable
private fun MatchGroupHeader(
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.minTouchTarget)
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (expanded) "Thu gọn" else "Xem danh sách",
                    onClick = onToggle,
                ).testTag("match_group_header"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Khớp AI: $count cột",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val EXPANDED_CARD_SETTLE_MS = 1_000L

private fun LazyListState.hiddenBottomOf(index: Int): Int {
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return 0
    val visibleEnd = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
    return (item.offset + item.size - visibleEnd).coerceAtLeast(0)
}
