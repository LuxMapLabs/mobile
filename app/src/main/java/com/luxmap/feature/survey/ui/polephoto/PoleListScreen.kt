package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Help
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.WbIncandescent
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.BadgeColors
import com.luxmap.core.theme.Dimens
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.SyncStatus
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.theme.icon
import com.luxmap.core.theme.label
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxChildTopBar
import com.luxmap.core.ui.components.LuxEmptyState
import com.luxmap.core.ui.components.LuxErrorKind
import com.luxmap.core.ui.components.LuxErrorState
import com.luxmap.core.ui.components.LuxFilterChip
import com.luxmap.core.ui.components.LuxLoadingRegion
import com.luxmap.core.ui.components.LuxRowGroup
import com.luxmap.core.ui.components.LuxSectionHeader
import com.luxmap.core.ui.components.LuxSkeleton
import com.luxmap.core.ui.components.LuxSnackbarHost
import com.luxmap.core.ui.components.LuxTextButton
import com.luxmap.core.ui.components.PoleIdentificationDetails
import com.luxmap.core.ui.components.PrimaryButton
import com.luxmap.core.ui.components.StatusBadge
import com.luxmap.feature.survey.ui.polephoto.lux.formatLux
import kotlinx.coroutines.delay

@Composable
fun PoleListRoute(
    workOrderId: String,
    onCapturePole: (poleId: String, source: PolePhotoCaptureSource) -> Unit,
    onCaptureVideo: (poleId: String, source: PoleVideoCaptureSource) -> Unit,
    onViewAiResult: (serverPhotoId: String) -> Unit,
    onDone: () -> Unit,
    onOpenSummary: () -> Unit = {},
    justSavedPoleId: String? = null,
    onJustSavedShown: () -> Unit = {},
    onOpenMap: (String, Double?, Double?) -> Unit = { _, _, _ -> },
    viewModel: PoleListViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.surveyReopenFailed.collect {
            snackbarHostState.showSnackbar("Chưa thể mở lại. Kiểm tra kết nối và trạng thái lệnh trên máy chủ.")
        }
    }

    PoleListScreen(
        snackbarHostState = snackbarHostState,
        workOrderId = workOrderId,
        state = uiState,
        onCapturePole = onCapturePole,
        onCaptureVideo = onCaptureVideo,
        // Pure navigation - this used to also silently call onComplete() (found on a real
        // device, 2026-10-29), so tapping the back arrow after capturing just 1 photo would
        // mark the whole survey complete even if the user only meant to leave.
        onBack = onDone,
        onOpenSummary = onOpenSummary,
        onSkipPole = viewModel::onSkipPole,
        onReopen = viewModel::onReopenSurvey,
        onRetry = viewModel::onRetry,
        onOpenMap = onOpenMap,
        onViewAiResult = onViewAiResult,
        justSavedPoleId = justSavedPoleId,
        onJustSavedShown = onJustSavedShown,
        onRequestAuthorizationHeader = viewModel::currentAuthorizationHeader,
    )
}

@Composable
fun PoleListScreen(
    workOrderId: String,
    state: PoleListUiState,
    onCapturePole: (poleId: String, source: PolePhotoCaptureSource) -> Unit,
    onCaptureVideo: (poleId: String, source: PoleVideoCaptureSource) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    onOpenSummary: () -> Unit = {},
    onSkipPole: (poleId: String, reason: String) -> Unit = { _, _ -> },
    onReopen: () -> Unit = {},
    onRetry: () -> Unit = {},
    onViewAiResult: (serverPhotoId: String) -> Unit = {},
    onOpenMap: (String, Double?, Double?) -> Unit = { _, _, _ -> },
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    justSavedPoleId: String? = null,
    onJustSavedShown: () -> Unit = {},
    onRequestAuthorizationHeader: suspend () -> String? = { null },
) {
    // Which pole's "Bao loi" method chooser (Chup anh / Quay video) is open, if any - matches
    // the design mock's sheet trigger, but only offers the choice itself here.
    // Khao Sat v4 mock's "Hoan tat khao sat tuyen?" confirm sheet - added 2026-10-29, this used
    // to call onComplete() and navigate away in the same tap, no confirmation and no way to tell
    // afterward that it worked (see CLAUDE.md).
    var reportMethodSheetPoleId by rememberSaveable { mutableStateOf<String?>(null) }
    var skipReasonPoleId by rememberSaveable { mutableStateOf<String?>(null) }
    var savedPoleToAnnounce by rememberSaveable { mutableStateOf<String?>(null) }
    var viewingPoleId by rememberSaveable { mutableStateOf<String?>(null) }
    var lastCaptureMethod by rememberSaveable(workOrderId) { mutableStateOf<String?>(null) }
    var selectedRouteKey by rememberSaveable(workOrderId) { mutableStateOf<String?>(null) }

    fun canReuseCaptureMethod(pole: PoleListRowState) = !pole.isMissingLocation && lastCaptureMethod != null

    fun captureNext(pole: PoleListRowState) {
        selectedRouteKey = pole.identification?.segmentId ?: OFF_ROUTE_LABEL
        when {
            !canReuseCaptureMethod(pole) -> reportMethodSheetPoleId = pole.poleId
            lastCaptureMethod == "video" -> onCaptureVideo(pole.poleId, PoleVideoCaptureSource.CAMERA)
            else -> onCapturePole(pole.poleId, PolePhotoCaptureSource.CAMERA)
        }
    }
    LaunchedEffect(justSavedPoleId) {
        if (justSavedPoleId != null) {
            savedPoleToAnnounce = justSavedPoleId
            onJustSavedShown()
        }
    }
    val listState = state as? PoleListUiState.Success
    var savedNotice by remember { mutableStateOf<SavedPoleNotice?>(null) }
    LaunchedEffect(savedPoleToAnnounce, listState != null) {
        val savedId = savedPoleToAnnounce ?: return@LaunchedEffect
        val poles = listState?.poles ?: return@LaunchedEffect
        val saved = poles.firstOrNull { it.poleId == savedId }
        savedNotice =
            SavedPoleNotice(
                label = saved?.displayCode ?: savedId,
                observation = saved?.observation,
            )
        savedPoleToAnnounce = null
    }
    LaunchedEffect(savedNotice) {
        if (savedNotice != null) {
            delay(SAVED_NOTICE_MILLIS)
            savedNotice = null
        }
    }
    Scaffold(
        snackbarHost = { LuxSnackbarHost(snackbarHostState) },
        topBar = {
            LuxChildTopBar(title = "Khảo sát cột đèn", onBack = onBack, titleMaxLines = 1)
        },
        bottomBar = {
            if (state is PoleListUiState.Success) {
                val nextPole = state.nextRemainingPole
                Column {
                    savedNotice?.let { notice ->
                        SavedPoleNoticeCard(
                            notice = notice,
                            onDismiss = { savedNotice = null },
                        )
                    }
                    PoleListBottomBar(
                        remaining = state.remainingCount,
                        nextPole = nextPole,
                        showChangeMethod = nextPole != null && canReuseCaptureMethod(nextPole),
                        status = state.submissionStatus,
                        onReopen = onReopen,
                        onCaptureNext = ::captureNext,
                        onChangeMethod = { reportMethodSheetPoleId = it.poleId },
                        onTapComplete = onOpenSummary,
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            Box(Modifier.fillMaxSize()) {
                when (state) {
                    is PoleListUiState.Loading ->
                        LuxLoadingRegion(
                            description = "Đang tải danh sách cột",
                            modifier = Modifier.padding(Spacing.lg),
                        ) {
                            LuxSkeleton(Modifier.fillMaxWidth().height(24.dp), MaterialTheme.shapes.small)
                            repeat(5) {
                                LuxSkeleton(Modifier.fillMaxWidth().height(64.dp), MaterialTheme.shapes.medium)
                            }
                        }

                    is PoleListUiState.Success -> {
                        val nextPoleId = state.nextRemainingPole?.poleId
                        val routes =
                            if (state.isMultiSegment) {
                                groupBySegment(state.poles) { it.identification }
                            } else {
                                listOf(RouteSegment(null, "Danh sách cột", state.poles))
                            }
                        val nextRouteKey =
                            routes.firstOrNull {
                                    route ->
                                route.items.any { it.poleId == nextPoleId }
                            }?.key
                        LaunchedEffect(nextRouteKey) {
                            if (nextRouteKey != null) selectedRouteKey = nextRouteKey
                        }
                        val shownRoutes =
                            if (state.isMultiSegment) {
                                listOf(routes.firstOrNull { it.key == selectedRouteKey } ?: routes.first())
                            } else {
                                routes
                            }
                        Column(Modifier.fillMaxSize()) {
                            RouteProgressStrip(state, workOrderId)
                            if (state.isMultiSegment) {
                                RouteChips(
                                    routes = routes,
                                    selectedKey = shownRoutes.first().key,
                                    onSelect = { selectedRouteKey = it },
                                )
                            }
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
                                verticalArrangement = Arrangement.spacedBy(Spacing.md),
                            ) {
                                if (state.isStale) {
                                    item {
                                        LuxBanner(
                                            message =
                                                "Đang xem danh sách cột đã lưu trên máy, " +
                                                    "có thể chưa phải bản mới nhất",
                                            tone = LuxBannerTone.INFO,
                                        )
                                    }
                                }
                                if (state.submissionStatus.canRequestReopen) {
                                    item {
                                        LuxBanner(
                                            message =
                                                if (state.submissionStatus == SurveySubmissionStatus.CONFLICT) {
                                                    "Khảo sát xung đột với trạng thái trên máy chủ. " +
                                                        "Bấm Kiểm tra để xem có thể mở lại tuyến không."
                                                } else {
                                                    "Chưa gửi được khảo sát. " +
                                                        "Bấm Mở lại, xử lý các cột bị lỗi rồi gửi lại."
                                                },
                                            tone = LuxBannerTone.WARNING,
                                        )
                                    }
                                }
                                for (route in shownRoutes) {
                                    if (!state.isMultiSegment) {
                                        item(key = "route:${route.segmentId}") {
                                            LuxSectionHeader(title = route.label)
                                        }
                                    }
                                    item(key = "poles:${route.segmentId}") {
                                        LuxRowGroup(items = route.items) { pole ->
                                            val action = poleRowAction(pole, state.isCompleted)
                                            PoleRow(
                                                pole = pole,
                                                isNext = pole.poleId == nextPoleId,
                                                action = action,
                                                onOpenMap = onOpenMap,
                                                onClick = {
                                                    when {
                                                        pole.filePath != null -> viewingPoleId = pole.poleId
                                                        action is PoleRowAction.OpenAiResult ->
                                                            onViewAiResult(
                                                                action.serverPhotoId,
                                                            )
                                                        action == PoleRowAction.OpenReportSheet ->
                                                            reportMethodSheetPoleId = pole.poleId
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    is PoleListUiState.Empty ->
                        LuxEmptyState(
                            title = "Tuyến này chưa có cột đèn nào",
                            message = "Liên hệ Quản lý nếu bạn cho rằng đây là nhầm lẫn.",
                        )

                    is PoleListUiState.Error ->
                        LuxErrorState(
                            onRetry = onRetry,
                            kind = if (state.isNetworkError) LuxErrorKind.NETWORK else LuxErrorKind.GENERIC,
                            title = "Không tải được danh sách cột",
                            message =
                                if (state.isNetworkError) {
                                    "Kiểm tra kết nối rồi thử lại."
                                } else {
                                    "Vui lòng thử lại sau ít phút."
                                },
                        )
                }
            }
        }
    }

    val methodSheetPoleId = reportMethodSheetPoleId
    val poleLabelOf = { id: String ->
        (state as? PoleListUiState.Success)?.poles?.firstOrNull { it.poleId == id }?.displayCode ?: id
    }
    val missingLocationPoleIds =
        (state as? PoleListUiState.Success)?.poles.orEmpty().filter { it.isMissingLocation }.map { it.poleId }
    if (methodSheetPoleId != null) {
        val success = state as? PoleListUiState.Success
        val poles = success?.poles.orEmpty()
        val progress = segmentProgressOf(poles, { it.identification }) { it.poleId == methodSheetPoleId }
        val routeLabel =
            poles.firstOrNull { it.poleId == methodSheetPoleId }?.identification?.segmentLabel
                ?.takeIf { success?.isMultiSegment == true }
        ReportMethodSheet(
            poleLabel = poleLabelOf(methodSheetPoleId),
            positionLabel =
                progress?.let { listOfNotNull("Cột ${it.index}/${it.total}", routeLabel).joinToString(" · ") },
            isMissingLocation = methodSheetPoleId in missingLocationPoleIds,
            onDismiss = { reportMethodSheetPoleId = null },
            onChoosePhoto = {
                lastCaptureMethod = "photo"
                reportMethodSheetPoleId = null
                onCapturePole(methodSheetPoleId, PolePhotoCaptureSource.CAMERA)
            },
            onChooseGallery = {
                reportMethodSheetPoleId = null
                onCapturePole(methodSheetPoleId, PolePhotoCaptureSource.GALLERY)
            },
            onChooseVideo = {
                lastCaptureMethod = "video"
                reportMethodSheetPoleId = null
                onCaptureVideo(methodSheetPoleId, PoleVideoCaptureSource.CAMERA)
            },
            onChooseVideoGallery = {
                reportMethodSheetPoleId = null
                onCaptureVideo(methodSheetPoleId, PoleVideoCaptureSource.GALLERY)
            },
            onChooseSkip = {
                reportMethodSheetPoleId = null
                skipReasonPoleId = methodSheetPoleId
            },
        )
    }

    listState?.poles?.firstOrNull { it.poleId == viewingPoleId }?.let { pole ->
        SurveyEvidenceDialog(
            row = pole,
            canRetake = !listState.isCompleted,
            onDismiss = { viewingPoleId = null },
            onRetake = {
                viewingPoleId = null
                reportMethodSheetPoleId = pole.poleId
            },
            onRequestAuthorizationHeader = onRequestAuthorizationHeader,
        )
    }

    val skipPoleId = skipReasonPoleId
    if (skipPoleId != null) {
        SkipReasonSheet(
            poleLabel = poleLabelOf(skipPoleId),
            isMissingLocation = skipPoleId in missingLocationPoleIds,
            onDismiss = { skipReasonPoleId = null },
            onPick = { reason ->
                skipReasonPoleId = null
                onSkipPole(skipPoleId, reason)
            },
        )
    }
}

private const val SAVED_NOTICE_MILLIS = 6_000L

private data class SavedPoleNotice(
    val label: String,
    val observation: Observation?,
)

@Composable
private fun SavedPoleNoticeCard(
    notice: SavedPoleNotice,
    onDismiss: () -> Unit,
) {
    val success = LuxTheme.colors.success
    Box(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
    ) {
        Surface(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .testTag("saved_pole_notice")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, success),
            shadowElevation = 4.dp,
        ) {
            Column(Modifier.padding(start = Spacing.md, top = Spacing.xs, end = Spacing.xs, bottom = Spacing.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = success,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        text = "Đã lưu ${notice.label}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    notice.observation?.let { observation ->
                        val colors = observation.condition.badgeColors()
                        Spacer(Modifier.width(Spacing.sm))
                        Surface(shape = MaterialTheme.shapes.extraSmall, color = colors.background) {
                            Text(
                                text = observation.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.text,
                                modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Đóng thông báo")
                    }
                }
            }
        }
    }
}

@Composable
private fun PoleListBottomBar(
    remaining: Int,
    nextPole: PoleListRowState?,
    showChangeMethod: Boolean,
    status: SurveySubmissionStatus,
    onReopen: () -> Unit,
    onCaptureNext: (PoleListRowState) -> Unit,
    onChangeMethod: (PoleListRowState) -> Unit,
    onTapComplete: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            when (status) {
                SurveySubmissionStatus.FAILED, SurveySubmissionStatus.CONFLICT ->
                    PrimaryButton(
                        text = if (status == SurveySubmissionStatus.CONFLICT) "Kiểm tra" else "Mở lại",
                        onClick = onReopen,
                        branded = true,
                        modifier = Modifier.fillMaxWidth().testTag("reopen_survey"),
                    )
                SurveySubmissionStatus.PENDING, SurveySubmissionStatus.SYNCED ->
                    PrimaryButton(
                        text = if (status == SurveySubmissionStatus.PENDING) "Đang chờ gửi" else "Đã gửi khảo sát",
                        onClick = {},
                        enabled = false,
                        branded = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                SurveySubmissionStatus.EDITING ->
                    if (nextPole != null) {
                        Text(
                            text = "Còn $remaining cột chưa khảo sát",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("remaining_poles_hint"),
                        )
                        PrimaryButton(
                            text = "Chụp cột tiếp theo ${nextPole.displayCode}",
                            onClick = { onCaptureNext(nextPole) },
                            trailingIcon = Icons.Rounded.PhotoCamera,
                            branded = true,
                            modifier = Modifier.fillMaxWidth().testTag("capture_next_pole"),
                        )
                        if (showChangeMethod) {
                            LuxTextButton(
                                text = "Đổi cách khảo sát",
                                onClick = { onChangeMethod(nextPole) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        PrimaryButton(
                            text = "Kiểm tra & gửi",
                            onClick = onTapComplete,
                            branded = true,
                            modifier = Modifier.fillMaxWidth().testTag("open_survey_summary"),
                        )
                    }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PoleRow(
    pole: PoleListRowState,
    isNext: Boolean,
    action: PoleRowAction,
    onClick: () -> Unit,
    onOpenMap: (String, Double?, Double?) -> Unit,
) {
    val click =
        when {
            pole.filePath != null ->
                Modifier.clickable(
                    onClickLabel = "Xem bằng chứng cột",
                    role = Role.Button,
                    onClick = onClick,
                )
            else ->
                when (action) {
                    is PoleRowAction.OpenAiResult ->
                        Modifier.clickable(onClickLabel = "Xem kết quả AI", role = Role.Button, onClick = onClick)
                    PoleRowAction.OpenReportSheet ->
                        Modifier.clickable(
                            onClickLabel = if (pole.syncStatus == null) "Chụp ảnh cột" else "Chụp lại cột",
                            role = Role.Button,
                            onClick = onClick,
                        )
                    PoleRowAction.None -> Modifier
                }
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.minTouchTarget)
                .then(click)
                .padding(start = Spacing.lg, top = Spacing.sm, bottom = Spacing.sm, end = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        PoleNumberAvatar(position = pole.position, isNext = isNext, hasSync = pole.syncStatus != null)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                text = pole.displayCode,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            PoleStatusLine(pole = pole, isNext = isNext)
            PoleRowMeta(pole = pole)
        }
        pole.identification?.let { item ->
            PoleIdentificationDetails(
                poleId = item.poleId,
                displayCode = item.displayCode,
                position = item.position,
                segmentId = item.segmentId,
                segmentLabel = item.segmentLabel,
                note = item.note,
                fixtureType = item.fixtureType,
                lampWatt = item.lampWatt,
                lampCount = item.lampCount,
                fixtureCount = item.fixtureCount,
                nearSensitivePoi = item.nearSensitivePoi,
                lat = item.lat,
                lng = item.lng,
                onOpenMap = { onOpenMap(item.poleId, item.lat, item.lng) },
                showSummary = false,
            )
        }
        if (pole.filePath != null || action != PoleRowAction.None) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("pole_chevron_${pole.poleId}"),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PoleStatusLine(
    pole: PoleListRowState,
    isNext: Boolean,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        val observation = pole.observation
        val verdict = pole.aiVerdict
        when {
            pole.skipReason != null ->
                StatusBadge(
                    text = "Bỏ qua: ${pole.skipReason}",
                    colors = AssetCondition.UNKNOWN.badgeColors(),
                    icon = Icons.Rounded.SkipNext,
                )
            observation != null -> {
                val (condition, label, icon) = observation.badge()
                StatusBadge(text = label, colors = condition.badgeColors(), icon = icon)
            }
            verdict != null -> {
                val (condition, label, icon) = verdict.badge()
                StatusBadge(text = label, colors = condition.badgeColors(), icon = icon)
            }
            pole.isMissingLocation ->
                StatusBadge(text = MISSING_LOCATION_REASON, colors = AssetCondition.UNKNOWN.badgeColors())
            isNext ->
                StatusBadge(
                    text = "Tiếp theo",
                    colors =
                        BadgeColors(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    icon = Icons.Rounded.PhotoCamera,
                )
            else ->
                Text(
                    text = "Chưa chụp",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
        }
        pole.disagreeingAiVerdict()?.let { verdict ->
            val (condition, label, icon) = verdict.badge()
            StatusBadge(
                text = "AI: $label",
                colors = condition.badgeColors(),
                icon = icon,
                modifier = Modifier.testTag("pole_ai_disagrees_${pole.poleId}"),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PoleRowMeta(pole: PoleListRowState) {
    val progress = poleProgressBadge(pole)?.takeIf { it.needsAttention }
    val lux = pole.lux
    if (progress == null && lux == null) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        if (progress != null) {
            val (colors, label, icon) = progress.badge()
            RowMetaItem(icon = icon, text = label, color = colors.text)
        }
        if (lux != null) {
            val value = "${formatLux(lux.luxValue)} lux"
            RowMetaItem(
                icon = Icons.Rounded.WbSunny,
                text =
                    when {
                        lux.waiverReason != null -> "Không gửi số đo · ${lux.waiverReason}"
                        lux.isSyncFailed -> "$value, chưa gửi được"
                        else -> value
                    },
                color =
                    if (lux.isSyncFailed) {
                        SyncStatus.FAILED.badgeColors().text
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier = Modifier.testTag("pole_lux_${pole.poleId}"),
            )
        }
    }
}

@Composable
private fun RowMetaItem(
    icon: ImageVector,
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

private fun Observation.badge(): Triple<AssetCondition, String, ImageVector> = Triple(condition, label, icon)

private fun PoleAiVerdict.badge(): Triple<AssetCondition, String, ImageVector> =
    when (this) {
        PoleAiVerdict.ON -> Triple(AssetCondition.NORMAL, "Đèn sáng", Icons.Rounded.WbIncandescent)
        PoleAiVerdict.OFF -> Triple(AssetCondition.OUT, "Đèn tắt", Icons.Rounded.Lightbulb)
        PoleAiVerdict.INCONCLUSIVE -> Triple(AssetCondition.UNKNOWN, "Không xác định", Icons.Rounded.Help)
    }

@Composable
private fun PoleProgress.badge(): Triple<BadgeColors, String, ImageVector> {
    @Composable
    fun sync(
        status: SyncStatus,
        label: String = status.label(),
    ) = Triple(status.badgeColors(), label, status.icon())
    return when (this) {
        PoleProgress.SYNC_FAILED -> sync(SyncStatus.FAILED, "Đồng bộ lỗi")
        PoleProgress.SYNC_CONFLICT -> sync(SyncStatus.CONFLICT, "Xung đột")
        PoleProgress.SYNCING -> sync(SyncStatus.SYNCING)
        PoleProgress.QUEUED_OFFLINE -> sync(SyncStatus.QUEUED_OFFLINE)
        PoleProgress.QUEUED_ONLINE -> sync(SyncStatus.QUEUED_ONLINE)
        PoleProgress.REVIEW_SAVED -> Triple(LuxTheme.status.kind, "Đã xác nhận", Icons.Rounded.EditNote)
        PoleProgress.AWAITING_DECISION -> Triple(LuxTheme.status.kind, "Chờ duyệt", Icons.Rounded.HourglassEmpty)
        PoleProgress.UPLOADED -> sync(SyncStatus.DONE, "Đã tải lên")
    }
}

@Composable
private fun PoleNumberAvatar(
    position: Int?,
    isNext: Boolean,
    hasSync: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val (background, textColor) =
        when {
            isNext -> colors.primary to colors.onPrimary
            hasSync -> colors.primaryContainer to colors.onPrimaryContainer
            else -> colors.surfaceContainerHigh to colors.onSurfaceVariant
        }
    Box(
        modifier = Modifier.size(40.dp).background(background, MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = position?.toString() ?: "–", style = MaterialTheme.typography.labelLarge, color = textColor)
    }
}

private val RouteSegment<PoleListRowState>.key: String get() = segmentId ?: OFF_ROUTE_LABEL

@Composable
private fun RouteChips(
    routes: List<RouteSegment<PoleListRowState>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().testTag("route_chips"),
        contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.lg, top = Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        items(routes, key = { it.key }) { route ->
            val done = route.items.count { it.isCovered }
            LuxFilterChip(
                label = "${route.label} $done/${route.items.size}",
                selected = route.key == selectedKey,
                onClick = { onSelect(route.key) },
                branded = true,
            )
        }
    }
}
