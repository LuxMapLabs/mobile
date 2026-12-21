package com.luxmap.feature.workorder.ui.detail

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.luxmap.core.common.DateFormatUtils
import com.luxmap.core.common.openInMaps
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.Dimens
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.SyncStatus
import com.luxmap.core.theme.WorkOrderStatus
import com.luxmap.core.theme.WorkOrderTaskKind
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.theme.icon
import com.luxmap.core.theme.label
import com.luxmap.core.theme.workOrderStatusFromWire
import com.luxmap.core.theme.workOrderTaskKindFromWire
import com.luxmap.core.ui.components.BottomActionBar
import com.luxmap.core.ui.components.CancelRequestSheet
import com.luxmap.core.ui.components.LOADING_PLACEHOLDER_DELAY_MS
import com.luxmap.core.ui.components.LuxActionPair
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxBottomSheet
import com.luxmap.core.ui.components.LuxChildTopBar
import com.luxmap.core.ui.components.LuxCollapsibleSection
import com.luxmap.core.ui.components.LuxConfirmDialog
import com.luxmap.core.ui.components.LuxEmptyState
import com.luxmap.core.ui.components.LuxErrorKind
import com.luxmap.core.ui.components.LuxErrorState
import com.luxmap.core.ui.components.LuxKeyValue
import com.luxmap.core.ui.components.LuxKeyValueGrid
import com.luxmap.core.ui.components.LuxLoadingRegion
import com.luxmap.core.ui.components.LuxSecondaryButton
import com.luxmap.core.ui.components.LuxSkeleton
import com.luxmap.core.ui.components.LuxSnackbarHost
import com.luxmap.core.ui.components.LuxSubmittedDialog
import com.luxmap.core.ui.components.LuxSummaryCard
import com.luxmap.core.ui.components.LuxTextButton
import com.luxmap.core.ui.components.PrimaryButton
import com.luxmap.core.ui.components.RequirementList
import com.luxmap.core.ui.components.StatusBadge
import com.luxmap.core.ui.icons.LuxIcons
import com.luxmap.core.ui.icons.luxIcon
import com.luxmap.feature.survey.ui.polephoto.SurveyProgress
import com.luxmap.feature.workorder.data.DIAGNOSIS_CIRCUIT_FAULT
import com.luxmap.feature.workorder.data.DIAGNOSIS_IOT_MEASUREMENT_FAULT
import com.luxmap.feature.workorder.data.EvidenceKind
import com.luxmap.feature.workorder.data.EvidenceReconciliation
import com.luxmap.feature.workorder.data.WorkOrderDetail
import com.luxmap.feature.workorder.data.WorkOrderFaultDetail
import com.luxmap.feature.workorder.data.isElectricalIot
import com.luxmap.feature.workorder.data.sync.FaultOutcome
import com.luxmap.feature.workorder.maintenance.ui.MaintenanceAssetsSection
import com.luxmap.feature.workorder.maintenance.ui.MaintenanceAssetsViewModel
import com.luxmap.feature.workorder.maintenance.ui.MaintenanceCompletionSection
import com.luxmap.feature.workorder.polegps.ui.farFromRouteTitle
import com.luxmap.feature.workorder.polegps.ui.measure.POLE_GPS_SOURCE_CAMERA
import com.luxmap.feature.workorder.polegps.ui.measure.POLE_GPS_SOURCE_GALLERY
import com.luxmap.feature.workorder.polegps.ui.measure.PoleGpsSourceSheet
import com.luxmap.feature.workorder.ui.completion.EvidenceCaptureHost
import com.luxmap.feature.workorder.ui.completion.EvidenceRequest
import com.luxmap.feature.workorder.ui.detail.sections.FaultFooter
import com.luxmap.feature.workorder.ui.detail.sections.FaultListCard
import com.luxmap.feature.workorder.ui.detail.sections.FeederRepairSection
import com.luxmap.feature.workorder.ui.detail.sections.InspectionOutcomeBadge
import com.luxmap.feature.workorder.ui.detail.sections.InspectionSection
import com.luxmap.feature.workorder.ui.detail.sections.PoleFocusRequest
import com.luxmap.feature.workorder.ui.detail.sections.PoleGpsOutsideList
import com.luxmap.feature.workorder.ui.detail.sections.PoleGpsSection
import com.luxmap.feature.workorder.ui.detail.sections.RepairCompletionSection
import com.luxmap.feature.workorder.ui.detail.sections.SurveySection
import com.luxmap.feature.workorder.ui.detail.sections.absentPolesNotice
import com.luxmap.feature.workorder.ui.detail.sections.poleCountLabel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.time.LocalDate

@Composable
fun WorkOrderDetailRoute(
    onBack: () -> Unit,
    onStartSurvey: (workOrderId: String) -> Unit,
    onOpenPdf: (attachmentId: String) -> Unit = {},
    onMeasurePole: (poleId: String, source: String) -> Unit = { _, _ -> },
    onOpenMap: (poleId: String, lat: Double?, lng: Double?, isProposed: Boolean) -> Unit = { _, _, _, _ -> },
    onOpenMaintenanceAsset: (assetKind: String, assetId: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    initialTaskKind: String? = null,
    viewModel: WorkOrderDetailViewModel = hiltViewModel(),
    feederRepairViewModel: FeederRepairViewModel = hiltViewModel(),
    surveyProgressViewModel: SurveyProgressViewModel = hiltViewModel(),
    maintenanceAssetsViewModel: MaintenanceAssetsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    var measureSheetPoleId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingFixturePoleId by rememberSaveable { mutableStateOf<String?>(null) }
    val maintenanceAssetsState by maintenanceAssetsViewModel.uiState.collectAsState()
    val isMaintenance = (uiState as? WorkOrderDetailUiState.Success)?.detail?.taskKind == "maintenance"
    LaunchedEffect(isMaintenance) {
        if (isMaintenance) maintenanceAssetsViewModel.start()
    }
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val feederRepairState by feederRepairViewModel.uiState.collectAsState()
    val surveyProgress by surveyProgressViewModel.progress.collectAsState()
    val feederAvailability =
        (uiState as? WorkOrderDetailUiState.Success)?.feederRepairAvailability() ?: FeederRepairAvailability.HIDDEN
    val feederRepairClosed = (uiState as? WorkOrderDetailUiState.Success)?.feederRepairClosed() == true
    LaunchedEffect(feederRepairClosed) {
        if (feederRepairClosed) feederRepairViewModel.onOrderNoLongerRepairable()
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    measureSheetPoleId?.let { poleId ->
        val poleLabel = (uiState as? WorkOrderDetailUiState.Success)?.poleLabels?.poleCodes?.get(poleId) ?: poleId
        val choose: (String) -> Unit = { source ->
            measureSheetPoleId = null
            scope.launch {
                viewModel.flushDraft()
                onMeasurePole(poleId, source)
            }
        }
        PoleGpsSourceSheet(
            poleLabel = poleLabel,
            onDismiss = { measureSheetPoleId = null },
            onCamera = { choose(POLE_GPS_SOURCE_CAMERA) },
            onGallery = { choose(POLE_GPS_SOURCE_GALLERY) },
        )
    }
    var evidenceRequest by remember { mutableStateOf<EvidenceRequest?>(null) }
    EvidenceCaptureHost(request = evidenceRequest, onRequestHandled = { evidenceRequest = null })
    val lifecycleOwner = LocalLifecycleOwner.current
    val leave: () -> Unit = {
        scope.launch {
            viewModel.flushDraft()
            onBack()
        }
    }
    BackHandler(onBack = leave)
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) scope.launch { viewModel.flushDraft() }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.startedSurveyWorkOrderId.collect { workOrderId -> onStartSurvey(workOrderId) }
    }

    Box(modifier = modifier.fillMaxSize()) {
        WorkOrderDetailScreen(
            initialTaskKind = initialTaskKind,
            uiState = uiState,
            onBack = leave,
            onStart = viewModel::start,
            onNavigateFault = { lat, lng ->
                scope.launch {
                    viewModel.flushDraft()
                    openInMaps(context, lat, lng)
                }
            },
            onOpenMap = { poleId, lat, lng, proposed ->
                scope.launch {
                    viewModel.flushDraft()
                    onOpenMap(poleId, lat, lng, proposed)
                }
            },
            onReportNoteChanged = viewModel::onReportNoteChanged,
            onFaultOutcomeSelected = viewModel::onFaultOutcomeSelected,
            onFaultDiagnosisSelected = viewModel::onFaultDiagnosisSelected,
            onFaultDiagnosisNoteChanged = viewModel::onFaultDiagnosisNoteChanged,
            onSubmit = viewModel::submit,
            submitEvents = viewModel.submitEvents,
            onRequestCancellation = viewModel::requestCancellation,
            onCaptureEvidence = {
                val state = uiState as? WorkOrderDetailUiState.Success
                when (state?.detail?.taskKind) {
                    "inspection" ->
                        viewModel.prepareEvidenceCapture { evidenceRequest = EvidenceRequest(EvidenceKind.OBSERVATION) }
                    "repair" ->
                        viewModel.prepareEvidenceCapture { evidenceRequest = EvidenceRequest(EvidenceKind.AFTER) }
                    else -> Unit
                }
            },
            onCaptureBeforeEvidence = {
                viewModel.prepareEvidenceCapture { evidenceRequest = EvidenceRequest(EvidenceKind.BEFORE) }
            },
            onCaptureEvidenceForPole = { poleId ->
                viewModel.prepareEvidenceCapture { evidenceRequest = EvidenceRequest(EvidenceKind.OBSERVATION, poleId) }
            },
            onRemoveEvidence = viewModel::removeEvidence,
            onRecoverEvidence = viewModel::recoverEvidenceSubmission,
            onOpenPdf = { attachmentId ->
                scope.launch {
                    viewModel.flushDraft()
                    onOpenPdf(attachmentId)
                }
            },
            onMeasurePole = { poleId -> measureSheetPoleId = poleId },
            onRetryAttachment = viewModel::retryAttachment,
            onRetry = viewModel::retry,
            onOpenSurvey = onStartSurvey,
            surveyProgress = surveyProgress,
            onOpenFixturePole = { editingFixturePoleId = it },
            repairFixtures = {
                (uiState as? WorkOrderDetailUiState.Success)?.let { state ->
                    RepairFixtureBlock(state = state, onEdit = { editingFixturePoleId = it })
                }
            },
            feederRepair = {
                FeederRepairSection(
                    state = feederRepairState,
                    availability = feederAvailability,
                    onStart = feederRepairViewModel::start,
                    onStartAnother = feederRepairViewModel::startAnother,
                    onFeederChosen = feederRepairViewModel::onFeederChosen,
                    onDismissChoice = feederRepairViewModel::dismissChoice,
                )
            },
            maintenanceAssets = {
                MaintenanceAssetsSection(
                    state = maintenanceAssetsState,
                    targets = (uiState as? WorkOrderDetailUiState.Success)?.detail?.assetTargets.orEmpty(),
                    onNavigate = { lat, lng ->
                        scope.launch {
                            viewModel.flushDraft()
                            openInMaps(context, lat, lng)
                        }
                    },
                    onOpenMap = { lat, lng ->
                        scope.launch {
                            viewModel.flushDraft()
                            onOpenMap("", lat, lng, false)
                        }
                    },
                    onRetry = maintenanceAssetsViewModel::refresh,
                    onOpenAsset = { assetKind, assetId ->
                        scope.launch {
                            viewModel.flushDraft()
                            onOpenMaintenanceAsset(assetKind, assetId)
                        }
                    },
                    photosOf = { assetId ->
                        (uiState as? WorkOrderDetailUiState.Success)?.localEvidence.orEmpty().filter {
                            it.kind == "observation" && it.assetId == assetId
                        }
                    },
                    photosEditable =
                        (uiState as? WorkOrderDetailUiState.Success)?.let {
                            "complete" in it.detail.allowedActions && !it.hasActiveLocalCompletion() && !it.isSubmitting
                        } == true,
                    onCapturePhoto = { assetKind, assetId ->
                        viewModel.prepareEvidenceCapture {
                            evidenceRequest =
                                EvidenceRequest(EvidenceKind.OBSERVATION, assetKind = assetKind, assetId = assetId)
                        }
                    },
                    onRemovePhoto = viewModel::removeEvidence,
                )
            },
            isRefreshing = isRefreshing,
            onPullRefresh = {
                viewModel.onPullRefresh()
                maintenanceAssetsViewModel.refresh()
            },
        )
        val editingState = uiState as? WorkOrderDetailUiState.Success
        val editingPoleId = editingFixturePoleId
        if (editingState != null && editingPoleId != null) {
            RepairFixtureEditor(
                state = editingState,
                poleId = editingPoleId,
                onSave = viewModel::saveFixtureDeclaration,
                onCapture = { kind, poleId, declaration ->
                    viewModel.captureFixturePhoto(declaration) {
                        evidenceRequest = EvidenceRequest(kind, poleId)
                    }
                },
                onRemovePhoto = viewModel::removeEvidence,
                onClose = { editingFixturePoleId = null },
            )
        }
    }
}

internal const val WORK_ORDER_DETAIL_PULL_REFRESH_TAG = "work_order_detail_pull_refresh"

internal const val SUBMIT_SHEET_TAG = "work_order_submit_sheet"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun WorkOrderDetailScreen(
    uiState: WorkOrderDetailUiState,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onNavigateFault: (lat: Double, lng: Double) -> Unit,
    onReportNoteChanged: (String) -> Unit,
    onFaultOutcomeSelected: (String, String) -> Unit,
    onSubmit: () -> Unit,
    onFaultDiagnosisSelected: (String, String) -> Unit = { _, _ -> },
    onFaultDiagnosisNoteChanged: (String, String) -> Unit = { _, _ -> },
    submitEvents: Flow<ReportSubmitEvent> = emptyFlow(),
    onRequestCancellation: (reason: String) -> Unit = {},
    onCaptureEvidence: () -> Unit,
    onCaptureBeforeEvidence: () -> Unit = {},
    onCaptureEvidenceForPole: (String) -> Unit = {},
    onRemoveEvidence: (String) -> Unit,
    onRecoverEvidence: (Boolean) -> Unit = {},
    onOpenPdf: (String) -> Unit = {},
    onMeasurePole: (String) -> Unit = {},
    onRetryAttachment: (String) -> Unit = {},
    onRetry: () -> Unit = {},
    onOpenSurvey: (String) -> Unit = {},
    surveyProgress: SurveyProgress? = null,
    onOpenMap: (poleId: String, lat: Double?, lng: Double?, isProposed: Boolean) -> Unit = { _, _, _, _ -> },
    feederRepair: @Composable () -> Unit = {},
    repairFixtures: @Composable () -> Unit = {},
    onOpenFixturePole: (String) -> Unit = {},
    maintenanceAssets: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
    isRefreshing: Boolean = false,
    onPullRefresh: () -> Unit = {},
    initialTaskKind: String? = null,
) {
    var showSubmitConfirm by rememberSaveable { mutableStateOf(false) }
    var showCancelSheet by rememberSaveable { mutableStateOf(false) }
    var showSubmitted by rememberSaveable { mutableStateOf(false) }
    var poleFocus by remember { mutableStateOf<PoleFocusRequest?>(null) }
    val showPole: (String) -> Unit = { poleId -> poleFocus = PoleFocusRequest(poleId, (poleFocus?.serial ?: 0) + 1) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(submitEvents) {
        submitEvents.collect { event ->
            when (event) {
                ReportSubmitEvent.SavedLocally -> showSubmitted = true
                is ReportSubmitEvent.Failed ->
                    snackbarHostState.showSnackbar("Không lưu được báo cáo: ${event.reason}")
            }
        }
    }

    if (showSubmitted) {
        LuxSubmittedDialog(
            onDismiss = { showSubmitted = false },
            title = "Đã lưu báo cáo",
            message = "Ứng dụng sẽ tự gửi cho Quản lý, kể cả khi đang mất mạng.",
        )
    }

    val repairEvidenceRequester = remember { BringIntoViewRequester() }
    val repairNoteRequester = remember { BringIntoViewRequester() }
    val repairFixtureRequester = remember { BringIntoViewRequester() }
    var showOverflowMenu by remember { mutableStateOf(false) }
    val jumpToRequirement: (RequirementTarget) -> Unit = { target ->
        val success = uiState as? WorkOrderDetailUiState.Success
        scope.launch {
            when (target) {
                RequirementTarget.REPAIR_AFTER_PHOTO -> onCaptureEvidence()
                RequirementTarget.REPAIR_NOTE -> repairNoteRequester.bringIntoView()
                RequirementTarget.REPAIR_FIXTURE ->
                    success?.firstIncompleteFixturePole()?.let(onOpenFixturePole)
                        ?: repairFixtureRequester.bringIntoView()
            }
        }
    }

    Scaffold(
        snackbarHost = { LuxSnackbarHost(snackbarHostState) },
        modifier = modifier,
        topBar = {
            val success = uiState as? WorkOrderDetailUiState.Success
            val taskKind = success?.detail?.taskKind ?: initialTaskKind
            val title = taskKind?.let { workOrderHeaderTitle(workOrderTaskKindFromWire(it)) } ?: "Chi tiết lệnh"
            val showCancelMenu =
                success != null &&
                    "request_cancellation" in success.detail.allowedActions &&
                    workOrderScheduleWindow(success.detail.scheduledDate, today = success.today).canActOnSchedule &&
                    !success.hasActiveLocalCompletion()
            LuxChildTopBar(
                title = title,
                onBack = onBack,
                titleMaxLines = 1,
                actions = {
                    if (showCancelMenu) {
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(
                                    imageVector = LuxIcons.Ellipsis,
                                    contentDescription = "Tùy chọn lệnh",
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Yêu cầu hủy") },
                                    onClick = {
                                        showOverflowMenu = false
                                        showCancelSheet = true
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (uiState is WorkOrderDetailUiState.Success) {
                val cta =
                    workOrderCtaState(
                        state = uiState,
                        onStart = onStart,
                        onSubmit = onSubmit,
                        today = uiState.today,
                    )
                if (cta != null) {
                    val onCtaClick = { if (cta.requiresConfirmation) showSubmitConfirm = true else cta.onClick() }
                    val actionError = uiState.startError ?: uiState.submitError
                    BottomActionBar(
                        ctaText = cta.text,
                        onCtaClick = onCtaClick,
                        ctaEnabled = cta.enabled,
                        isLoading = cta.isLoading,
                        loadingText = cta.loadingText,
                        ctaLeadingIcon = cta.leadingIcon,
                        hint = actionError ?: cta.hint,
                        hintColor = if (actionError != null) MaterialTheme.colorScheme.error else cta.hintColor,
                        showHintIcon = actionError != null || cta.hint != null,
                        progressText = cta.progressText,
                        progressSegments = cta.progressSegments,
                    )
                }
            }
        },
    ) { contentPadding ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .consumeWindowInsets(contentPadding)
                    .imePadding(),
        ) {
            when (uiState) {
                is WorkOrderDetailUiState.Loading -> WorkOrderDetailLoading()
                is WorkOrderDetailUiState.Success ->
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = onPullRefresh,
                        modifier = Modifier.fillMaxSize().testTag(WORK_ORDER_DETAIL_PULL_REFRESH_TAG),
                    ) {
                        WorkOrderDetailContent(
                            state = uiState,
                            onOpenSurvey = onOpenSurvey,
                            surveyProgress = surveyProgress,
                            onNavigateFault = onNavigateFault,
                            onReportNoteChanged = onReportNoteChanged,
                            onFaultOutcomeSelected = onFaultOutcomeSelected,
                            onFaultDiagnosisSelected = onFaultDiagnosisSelected,
                            onFaultDiagnosisNoteChanged = onFaultDiagnosisNoteChanged,
                            onCaptureEvidence = onCaptureEvidence,
                            onCaptureBeforeEvidence = onCaptureBeforeEvidence,
                            onCaptureEvidenceForPole = onCaptureEvidenceForPole,
                            onRemoveEvidence = onRemoveEvidence,
                            onRecoverEvidence = onRecoverEvidence,
                            onOpenPdf = onOpenPdf,
                            onMeasurePole = onMeasurePole,
                            onRetryAttachment = onRetryAttachment,
                            onAttachmentFeedback = { message ->
                                scope.launch { snackbarHostState.showSnackbar(message) }
                            },
                            onOpenMap = onOpenMap,
                            feederRepair = feederRepair,
                            repairFixtures = repairFixtures,
                            maintenanceAssets = maintenanceAssets,
                            poleFocus = poleFocus,
                            onShowPole = showPole,
                            onJumpToRequirement = jumpToRequirement,
                            repairEvidenceRequester = repairEvidenceRequester,
                            repairNoteRequester = repairNoteRequester,
                            repairFixtureRequester = repairFixtureRequester,
                        )
                    }
                is WorkOrderDetailUiState.Empty ->
                    LuxEmptyState(
                        title = "Không tìm thấy lệnh này",
                        message = "Lệnh có thể đã bị hủy hoặc không còn thuộc địa bàn của bạn.",
                        actionLabel = "Quay lại",
                        onAction = onBack,
                        modifier = Modifier.align(Alignment.Center),
                    )
                is WorkOrderDetailUiState.Error ->
                    LuxErrorState(
                        onRetry = onRetry,
                        kind = if (uiState.isNetworkError) LuxErrorKind.NETWORK else LuxErrorKind.GENERIC,
                        secondaryActionLabel = "Quay lại",
                        onSecondaryAction = onBack,
                        modifier = Modifier.align(Alignment.Center),
                    )
            }
        }
    }

    if (showSubmitConfirm && uiState is WorkOrderDetailUiState.Success) {
        SubmitConfirmationSheet(
            state = uiState,
            onDismiss = { showSubmitConfirm = false },
            onConfirm = {
                showSubmitConfirm = false
                onSubmit()
            },
            onShowPole = { poleId ->
                showSubmitConfirm = false
                showPole(poleId)
            },
        )
    }

    if (showCancelSheet && uiState is WorkOrderDetailUiState.Success) {
        CancelRequestSheet(
            isSubmitting = uiState.isRequestingCancellation,
            errorMessage = uiState.cancellationError,
            onDismiss = { showCancelSheet = false },
            onSend = onRequestCancellation,
        )
    }

    LaunchedEffect(uiState) {
        val success = uiState as? WorkOrderDetailUiState.Success
        if (showCancelSheet && success?.detail?.cancellationRequestStatus == "pending") {
            showCancelSheet = false
            scope.launch {
                snackbarHostState.showSnackbar("Đã gửi yêu cầu hủy. Chờ Quản lý duyệt")
            }
        }
    }
}

private data class SubmitSummaryRow(val icon: ImageVector, val iconColor: Color, val label: String, val value: String)

@Composable
private fun submitSummaryRows(
    kind: WorkOrderTaskKind,
    state: WorkOrderDetailUiState.Success,
): List<SubmitSummaryRow> {
    val primary = MaterialTheme.colorScheme.primary
    return if (kind == WorkOrderTaskKind.INSPECTION) {
        val isElectricalIotOnly = state.detail.faults.isNotEmpty() && state.detail.faults.all { it.isElectricalIot() }
        val outcomes = state.faultOutcomes.values
        val electricalDiagnoses = state.detail.faults.mapNotNull { state.electricalDiagnosisFor(it) }
        val circuitCount = electricalDiagnoses.count { it == DIAGNOSIS_CIRCUIT_FAULT }
        val measurementCount = electricalDiagnoses.count { it == DIAGNOSIS_IOT_MEASUREMENT_FAULT }
        listOfNotNull(
            SubmitSummaryRow(
                LuxIcons.CircleAlert,
                AssetCondition.OUT.badgeColors().text,
                "Có sự cố",
                outcomes.count { it == "fault_present" }.toString(),
            ),
            SubmitSummaryRow(
                LuxIcons.CircleCheck,
                AssetCondition.NORMAL.badgeColors().text,
                "Không có sự cố",
                outcomes.count { it == "fault_absent" }.toString(),
            ),
            SubmitSummaryRow(
                LuxIcons.TriangleAlert,
                AssetCondition.OUT.badgeColors().text,
                "Lỗi mạch thực tế",
                circuitCount.toString(),
            ).takeIf { circuitCount > 0 },
            SubmitSummaryRow(
                LuxIcons.Info,
                AssetCondition.DIM.badgeColors().text,
                "IoT đo sai",
                measurementCount.toString(),
            ).takeIf { measurementCount > 0 },
            SubmitSummaryRow(
                LuxIcons.Camera,
                primary,
                "Ảnh hiện trường",
                "${state.localEvidence.count { it.kind == "observation" }} ảnh",
            ).takeUnless { isElectricalIotOnly },
        )
    } else if (kind == WorkOrderTaskKind.MAINTENANCE) {
        listOf(
            SubmitSummaryRow(
                LuxIcons.Info,
                MaterialTheme.colorScheme.onSurfaceVariant,
                "Tài sản bảo dưỡng",
                state.detail.assetTargets.size.toString(),
            ),
            SubmitSummaryRow(
                LuxIcons.Camera,
                primary,
                "Ảnh hiện trường",
                "${state.localEvidence.count { it.kind == "observation" }} ảnh",
            ),
            SubmitSummaryRow(LuxIcons.Pencil, primary, "Kết quả", state.reportNote.trim().ifEmpty { "—" }),
        )
    } else if (kind == WorkOrderTaskKind.POLE_GPS_UPDATE) {
        val summary = state.poleGpsReportSummary()
        val outside = summary.outsideCorridor.size
        listOfNotNull(
            SubmitSummaryRow(
                LuxIcons.Camera,
                primary,
                "Cập nhật vị trí",
                poleCountLabel(summary.movedPoleIds.size),
            ),
            SubmitSummaryRow(
                LuxIcons.MapPin,
                primary,
                "Giữ vị trí cũ",
                poleCountLabel(summary.keptPositionPoleIds.size),
            ),
            SubmitSummaryRow(
                LuxIcons.CircleCheck,
                primary,
                "Giữ từ lần trước",
                poleCountLabel(summary.retainedPoleIds.size),
            ).takeIf { summary.retainedPoleIds.isNotEmpty() },
            SubmitSummaryRow(
                LuxIcons.Navigation,
                MaterialTheme.colorScheme.onSurfaceVariant,
                "Chưa đưa vào báo cáo",
                poleCountLabel(summary.notIncludedPoleIds.size),
            ),
            SubmitSummaryRow(
                LuxIcons.TriangleAlert,
                if (outside > 0) MaterialTheme.colorScheme.error else primary,
                farFromRouteTitle(),
                poleCountLabel(outside),
            ),
            SubmitSummaryRow(LuxIcons.Save, primary, "Tệp PDF", state.poleAttachments.size.toString()),
            SubmitSummaryRow(LuxIcons.Pencil, primary, "Ghi chú", state.reportNote.trim().ifEmpty { "—" }),
        )
    } else if (state.fixturePoleIds().isNotEmpty()) {
        val counts = state.fixtureOutcomeCounts()
        listOf(
            SubmitSummaryRow(
                LuxIcons.CircleCheck,
                AssetCondition.NORMAL.badgeColors().text,
                "Cột đã sửa/thay",
                poleCountLabel(counts.fixed),
            ),
            SubmitSummaryRow(
                LuxIcons.TriangleAlert,
                if (counts.notFixed > 0) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                "Cột chưa sửa được",
                poleCountLabel(counts.notFixed),
            ),
            SubmitSummaryRow(
                LuxIcons.Camera,
                primary,
                "Ảnh trước sửa chữa",
                "${state.localEvidence.count { it.kind == "before" }} ảnh",
            ),
            SubmitSummaryRow(
                LuxIcons.Camera,
                primary,
                "Ảnh nghiệm thu",
                "${state.localEvidence.count { it.kind == "after" }} ảnh",
            ),
            SubmitSummaryRow(LuxIcons.Pencil, primary, "Kết quả", state.reportNote.trim().ifEmpty { "—" }),
        )
    } else {
        listOf(
            SubmitSummaryRow(
                LuxIcons.TriangleAlert,
                MaterialTheme.colorScheme.onSurfaceVariant,
                "Sự cố đã sửa",
                state.detail.faults.size.toString(),
            ),
            SubmitSummaryRow(
                LuxIcons.Camera,
                primary,
                "Ảnh trước sửa chữa",
                "${state.localEvidence.count { it.kind == "before" }} ảnh",
            ),
            SubmitSummaryRow(
                LuxIcons.Camera,
                primary,
                "Ảnh nghiệm thu",
                "${state.localEvidence.count { it.kind == "after" }} ảnh",
            ),
            SubmitSummaryRow(LuxIcons.Pencil, primary, "Kết quả", state.reportNote.trim().ifEmpty { "—" }),
        )
    }
}

@Composable
private fun SubmitConfirmationSheet(
    state: WorkOrderDetailUiState.Success,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    onShowPole: (String) -> Unit = {},
) {
    val detail = state.detail
    val kind = workOrderTaskKindFromWire(detail.taskKind)
    val rows = submitSummaryRows(kind, state)
    LuxBottomSheet(
        title = "Nộp báo cáo?",
        onDismiss = onDismiss,
        contentModifier = Modifier.testTag(SUBMIT_SHEET_TAG),
    ) {
        Text(
            text = "${kind.label()} ${detail.workOrderId}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium)
                    .padding(horizontal = Spacing.md),
        ) {
            rows.forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = Dimens.minTouchTarget)
                            .padding(vertical = Spacing.xs)
                            .semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    Icon(
                        imageVector = row.icon,
                        contentDescription = null,
                        tint = row.iconColor,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = row.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = row.value,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (kind == WorkOrderTaskKind.POLE_GPS_UPDATE) {
            val summary = state.poleGpsReportSummary()
            if (summary.notIncludedPoleIds.isNotEmpty()) {
                Text(
                    text = absentPolesNotice(summary.notIncludedPoleIds.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            PoleGpsOutsideList(
                outside = summary.outsideCorridor,
                codes = state.poleReferences.associate { it.poleId to it.displayCode },
                onShowPole = onShowPole,
            )
            if (!state.isOnline) {
                Text(
                    text = "Đang ngoại tuyến. Báo cáo được lưu trên máy và tự gửi khi có mạng.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text =
                "Báo cáo sẽ chuyển cho Quản lý duyệt. " +
                    "Bạn không chỉnh sửa được cho đến khi có kết quả duyệt.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LuxActionPair(
            secondary = { actionModifier ->
                LuxSecondaryButton(
                    text = "Kiểm tra lại",
                    onClick = onDismiss,
                    modifier = actionModifier,
                )
            },
            primary = { actionModifier ->
                PrimaryButton(
                    text = "Nộp báo cáo",
                    onClick = onConfirm,
                    modifier = actionModifier,
                )
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WorkOrderDetailContent(
    state: WorkOrderDetailUiState.Success,
    onOpenSurvey: (String) -> Unit,
    surveyProgress: SurveyProgress?,
    onNavigateFault: (lat: Double, lng: Double) -> Unit,
    onReportNoteChanged: (String) -> Unit,
    onFaultOutcomeSelected: (String, String) -> Unit,
    onFaultDiagnosisSelected: (String, String) -> Unit = { _, _ -> },
    onFaultDiagnosisNoteChanged: (String, String) -> Unit = { _, _ -> },
    onCaptureEvidence: () -> Unit,
    onCaptureBeforeEvidence: () -> Unit = {},
    onCaptureEvidenceForPole: (String) -> Unit = {},
    onRemoveEvidence: (String) -> Unit,
    onRecoverEvidence: (Boolean) -> Unit,
    onOpenPdf: (String) -> Unit,
    onMeasurePole: (String) -> Unit,
    onRetryAttachment: (String) -> Unit,
    onAttachmentFeedback: (String) -> Unit,
    onOpenMap: (poleId: String, lat: Double?, lng: Double?, isProposed: Boolean) -> Unit,
    feederRepair: @Composable () -> Unit,
    repairFixtures: @Composable () -> Unit = {},
    maintenanceAssets: @Composable () -> Unit = {},
    poleFocus: PoleFocusRequest? = null,
    onShowPole: (String) -> Unit = {},
    onJumpToRequirement: (RequirementTarget) -> Unit = {},
    repairEvidenceRequester: BringIntoViewRequester = remember { BringIntoViewRequester() },
    repairNoteRequester: BringIntoViewRequester = remember { BringIntoViewRequester() },
    repairFixtureRequester: BringIntoViewRequester = remember { BringIntoViewRequester() },
) {
    val detail = state.detail
    val kind = workOrderTaskKindFromWire(detail.taskKind)
    val status = workOrderStatusFromWire(detail.woStatus)
    val hasActiveLocalCompletion = state.hasActiveLocalCompletion()
    val canComplete = "complete" in detail.allowedActions && !hasActiveLocalCompletion
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        WorkOrderSummaryCard(
            detail = detail,
            segmentLabels = state.poleLabels.segmentLabels,
            showSubmittedBadge =
                hasActiveLocalCompletion && state.syncStatus() == SyncStatus.DONE,
            syncStatus = state.syncStatus(),
            today = state.today,
        )
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = Spacing.lg, top = Spacing.lg, end = Spacing.lg, bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            val messages =
                workOrderMessages(
                    detail = detail,
                    hasActiveLocalCompletion = hasActiveLocalCompletion,
                    syncStatus = state.syncStatus(),
                    isOnline = state.isOnline,
                    today = state.today,
                    unsentReportNote =
                        state.localCompletion
                            ?.takeIf { it.submitStatus in setOf("pending", "failed", "conflict") }
                            ?.reportNote,
                    submissionError = state.submissionError,
                )
            if (state.hasDraft && !hasActiveLocalCompletion && !state.justSubmitted) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Icon(
                        imageVector = LuxIcons.Save,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Đã lưu nháp trên máy",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            state.draftError?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            if (messages.showOffline) {
                LuxBanner(
                    title = "Đang ngoại tuyến",
                    message = "Thao tác sẽ được lưu trên thiết bị và đồng bộ khi có mạng.",
                    tone = LuxBannerTone.NEUTRAL,
                )
            }
            messages.prominent?.let { message ->
                LuxBanner(
                    title = message.title,
                    message = message.body.orEmpty(),
                    tone = message.tone.toBannerTone(),
                )
            }
            if (
                !detail.isClosed() &&
                state.localCompletion?.submitStatus in setOf("failed", "conflict") &&
                (
                    detail.taskKind in setOf("inspection", "repair", "maintenance") ||
                        (
                            kind == WorkOrderTaskKind.POLE_GPS_UPDATE &&
                                state.localCompletion?.submitStatus == "conflict"
                        ) ||
                        "complete" in detail.allowedActions || detail.startFailed
                )
            ) {
                EvidenceRecoveryActions(
                    state = state,
                    onRecover = onRecoverEvidence,
                )
            }
            val requirements = state.submissionRequirements().orEmpty()
            if (canComplete && requirements.isNotEmpty()) {
                RequirementList(
                    items =
                        requirements.map { req ->
                            req.toRequirement(
                                onClick = req.target?.let { target -> { onJumpToRequirement(target) } },
                            )
                        },
                    notes = if (state.canSubmitNow(state.today)) state.submissionNotes() else emptyList(),
                    modifier = Modifier.fillMaxWidth().testTag("submit_checklist"),
                )
            }
            if (messages.notes.isNotEmpty()) {
                WorkOrderNotesCard(notes = messages.notes)
            }
            if (kind == WorkOrderTaskKind.UNKNOWN) {
                LuxBanner(
                    title = "Ứng dụng chưa hỗ trợ loại lệnh này",
                    message = "Cập nhật ứng dụng lên bản mới nhất để xử lý lệnh này.",
                    tone = LuxBannerTone.NEUTRAL,
                )
            } else if (kind == WorkOrderTaskKind.MAINTENANCE) {
                maintenanceAssets()
                if (status == WorkOrderStatus.ASSIGNED) {
                    PreStartRequirementsPreview(kind = kind)
                }
                val photos = state.localEvidence.filter { it.kind == "observation" && it.assetId == null }
                val saved = state.localCompletion?.takeIf { hasActiveLocalCompletion }
                val savedNote = saved?.reportNote ?: detail.reportNote
                if (canComplete || photos.isNotEmpty() || !savedNote.isNullOrBlank()) {
                    MaintenanceCompletionSection(
                        photos = photos,
                        reportNote = if (canComplete) state.reportNote else savedNote.orEmpty(),
                        locked = !canComplete || state.isSubmitting,
                        onReportNoteChanged = onReportNoteChanged,
                        onRemoveEvidence = onRemoveEvidence,
                    )
                }
            } else if (kind == WorkOrderTaskKind.SURVEY) {
                SurveySection(
                    started = status == WorkOrderStatus.IN_PROGRESS,
                    canStart = "start" in detail.allowedActions,
                    progress = surveyProgress,
                    routeCount = state.poleLabels.segmentLabels.size,
                    onOpenSurvey = { onOpenSurvey(detail.workOrderId) },
                )
            } else if (kind == WorkOrderTaskKind.POLE_GPS_UPDATE) {
                if (canComplete) {
                    state.poleMeasurements.filter {
                        it.photoReplacementRequired && it.poleId in detail.poleIds
                    }.forEach { measurement ->
                        val code = state.poleLabels.poleCodes[measurement.poleId] ?: measurement.poleId
                        LuxSecondaryButton(
                            text = "Đo lại và thay ảnh cột $code",
                            enabled = !state.isSubmitting,
                            onClick = { onMeasurePole(measurement.poleId) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                PoleGpsSection(
                    attachments = state.poleAttachments,
                    references = state.poleReferences,
                    measurements = state.poleMeasurements,
                    summary = state.poleGpsReportSummary(),
                    canCapture = canComplete,
                    showReport = canComplete,
                    reportNote = state.reportNote,
                    locked = state.isSubmitting,
                    onOpenPdf = onOpenPdf,
                    onMeasurePole = onMeasurePole,
                    onRetryAttachment = onRetryAttachment,
                    onReportNoteChanged = onReportNoteChanged,
                    onAttachmentFeedback = onAttachmentFeedback,
                    onOpenMap = onOpenMap,
                    focusRequest = poleFocus,
                    onShowPole = onShowPole,
                )
            } else if (kind == WorkOrderTaskKind.INSPECTION) {
                val isElectricalIotOnly = detail.faults.isNotEmpty() && detail.faults.all { it.isElectricalIot() }
                val photos = state.localEvidence.filter { it.kind == "observation" && it.poleId == null }
                val orderPhotos =
                    detail.faults.isEmpty() || detail.faults.any { it.poleId == null && !it.isElectricalIot() }
                InspectionSection(
                    faults = detail.faults,
                    selectedOutcomes = state.faultOutcomes,
                    diagnoses = state.faultDiagnoses,
                    diagnosisNotes = state.faultDiagnosisNotes,
                    inspectionReports = detail.inspectionReports,
                    reportNote =
                        if (canComplete) {
                            state.reportNote
                        } else if (hasActiveLocalCompletion) {
                            state.localCompletion?.reportNote ?: state.reportNote
                        } else {
                            detail.reportNote.orEmpty()
                        },
                    editable = canComplete,
                    locked = state.isSubmitting,
                    onNavigateFault = onNavigateFault,
                    onFaultOutcomeSelected = onFaultOutcomeSelected,
                    onFaultDiagnosisSelected = onFaultDiagnosisSelected,
                    onFaultDiagnosisNoteChanged = onFaultDiagnosisNoteChanged,
                    onReportNoteChanged = onReportNoteChanged,
                    onOpenPoleOnMap = { poleId, lat, lng ->
                        onOpenMap(poleId, lat.takeIf { it != 0.0 }, lng.takeIf { it != 0.0 }, false)
                    },
                    poleCodes = state.poleLabels.poleCodes,
                    photosOf = { poleId ->
                        state.localEvidence.filter { it.kind == "observation" && it.poleId == poleId }
                    },
                    photosEditable = canComplete && !state.isSubmitting,
                    onCapturePolePhoto = onCaptureEvidenceForPole,
                    onRemovePhoto = onRemoveEvidence,
                    orderPhotos = photos,
                    showOrderPhotos = !isElectricalIotOnly && ((canComplete && orderPhotos) || photos.isNotEmpty()),
                    canAddOrderPhotos = !isElectricalIotOnly && orderPhotos,
                    orderPhotosTitle = if (orderPhotos) "Ảnh hiện trường" else "Ảnh chưa gắn cột",
                    onCaptureOrderEvidence = onCaptureEvidence,
                    onRemoveOrderEvidence = onRemoveEvidence,
                )
                if (status == WorkOrderStatus.ASSIGNED) {
                    PreStartRequirementsPreview(kind = kind, isElectricalIotOnly = isElectricalIotOnly)
                }
            } else {
                FaultListCard(
                    title = "Sự cố cần sửa",
                    faults = detail.faults,
                    onNavigateFault = onNavigateFault,
                    onOpenPoleOnMap = { poleId, lat, lng ->
                        onOpenMap(poleId, lat.takeIf { it != 0.0 }, lng.takeIf { it != 0.0 }, false)
                    },
                    showLocation = false,
                    poleCodes = state.poleLabels.poleCodes,
                    footer = { fault ->
                        fault.inspectionOutcome?.let { outcome ->
                            FaultFooter { InspectionOutcomeBadge(outcome) }
                        }
                    },
                )
                if (status == WorkOrderStatus.ASSIGNED) {
                    PreStartRequirementsPreview(kind = kind)
                }
                feederRepair()
                Box(modifier = Modifier.bringIntoViewRequester(repairFixtureRequester)) {
                    repairFixtures()
                }
                val photos = state.localEvidence.filter { it.kind == "after" && it.poleId == null }
                val beforePhotos = state.localEvidence.filter { it.kind == "before" && it.poleId == null }
                if (canComplete || photos.isNotEmpty() || beforePhotos.isNotEmpty()) {
                    RepairCompletionSection(
                        beforePhotos = beforePhotos,
                        photos = photos,
                        photosPerPole = state.repairPhotosPerPole(),
                        reportNote = state.reportNote,
                        locked = !canComplete || state.isSubmitting,
                        onReportNoteChanged = onReportNoteChanged,
                        onCaptureEvidence = onCaptureEvidence,
                        onCaptureBeforeEvidence = onCaptureBeforeEvidence,
                        onRemoveEvidence = onRemoveEvidence,
                        evidenceModifier = Modifier.bringIntoViewRequester(repairEvidenceRequester),
                        noteModifier = Modifier.bringIntoViewRequester(repairNoteRequester),
                    )
                }
            }
        }
    }
}

@Composable
private fun EvidenceRecoveryActions(
    state: WorkOrderDetailUiState.Success,
    onRecover: (Boolean) -> Unit,
) {
    val actions =
        completionRecoveryActions(
            taskKind = state.detail.taskKind,
            photoStatuses = state.localEvidence.map { it.uploadStatus },
            photoMissingOnServer =
                state.poleMeasurements.any { it.photoMissingOnServer } || state.resendBlocked(),
            submissionStatus = state.localCompletion?.submitStatus,
        )
    if (CompletionRecovery.RECONCILE in actions) {
        EvidenceReconciliationActions(state, onRecover)
        return
    }
    val edit = actions.firstOrNull { it != CompletionRecovery.RESEND }
    var confirmEdit by rememberSaveable { mutableStateOf(false) }
    if (CompletionRecovery.RESEND in actions) {
        LuxSecondaryButton(text = "Gửi lại báo cáo", enabled = !state.isSubmitting, onClick = {
            onRecover(false)
        }, modifier = Modifier.fillMaxWidth())
    }
    if (edit != null) {
        val (label, message, confirmLabel) = edit.texts()
        LuxSecondaryButton(text = label, enabled = !state.isSubmitting, onClick = {
            confirmEdit = true
        }, modifier = Modifier.fillMaxWidth())
        if (confirmEdit) {
            LuxConfirmDialog(
                title = "Mở lại bản nộp?",
                message = message,
                confirmLabel = confirmLabel,
                dismissLabel = "Quay lại",
                onConfirm = {
                    confirmEdit = false
                    onRecover(true)
                },
                onDismiss = { confirmEdit = false },
            )
        }
    }
}

@Composable
private fun EvidenceReconciliationActions(
    state: WorkOrderDetailUiState.Success,
    onRecover: (Boolean) -> Unit,
) {
    var confirmReopen by rememberSaveable { mutableStateOf(false) }
    LuxSecondaryButton(text = "Tải lại và đối chiếu", enabled = !state.isSubmitting, onClick = {
        onRecover(false)
    }, modifier = Modifier.fillMaxWidth())
    val result = state.evidenceReconciliation
    when (result) {
        EvidenceReconciliation.Unavailable -> Text("Cần có kết nối để đối chiếu. Bản báo cáo vẫn được lưu trên máy.")
        is EvidenceReconciliation.Blocked -> {
            Text(result.message)
            state.localCompletion?.let { report ->
                Text("Bản lưu trên máy")
                Text(report.reportNote)
                report.materialsUsed?.let { Text(it) }
                val outcomes =
                    remember(report.faultOutcomesJson) {
                        runCatching {
                            report.faultOutcomesJson?.let { Json.decodeFromString<List<FaultOutcome>>(it) }.orEmpty()
                        }.getOrDefault(emptyList())
                    }
                outcomes.forEach { outcome ->
                    val summary =
                        buildString {
                            append("${outcome.faultId}: ${inspectionOutcomeLabel(outcome.outcome)}")
                            outcome.diagnosis?.let { append(", ${inspectionDiagnosisLabel(it)}") }
                            outcome.diagnosisNote?.takeIf { it.isNotBlank() }?.let { append(" — $it") }
                        }
                    Text(summary)
                }
            }
            result.remote?.let { remote ->
                Text("Báo cáo trên máy chủ")
                Text(remote.reportNote.orEmpty())
                remote.materialsUsed?.let { Text(it) }
                val activeByFault =
                    remote.inspectionReports
                        .filter { it.status != "superseded" }
                        .associateBy { it.faultId }
                remote.faults.forEach { fault ->
                    fault.inspectionOutcome?.let { outcome ->
                        val report = activeByFault[fault.faultId]
                        val summary =
                            buildString {
                                append("${fault.faultId}: ${inspectionOutcomeLabel(outcome)}")
                                report?.let {
                                    append(", ${inspectionDiagnosisLabel(it.diagnosis)} — ${it.diagnosisNote}")
                                }
                            }
                        Text(summary)
                    }
                }
            }
        }
        else -> Unit
    }
    if (result is EvidenceReconciliation.NeedsPhotoReplacement && result.poleIds.isNotEmpty()) {
        val poles = result.poleIds.joinToString { state.poleLabels.poleCodes[it] ?: it }
        Text("Mở lại báo cáo và đo lại để thay ảnh cho cột $poles.")
    }
    if (result is EvidenceReconciliation.CanReopen || result is EvidenceReconciliation.NeedsPhotoReplacement) {
        LuxSecondaryButton(text = "Mở lại báo cáo", enabled = !state.isSubmitting, onClick = {
            confirmReopen = true
        }, modifier = Modifier.fillMaxWidth())
        if (confirmReopen) {
            LuxConfirmDialog(
                title = "Mở lại bản nộp?",
                message =
                    if (result is EvidenceReconciliation.NeedsPhotoReplacement) {
                        "Giữ lại nội dung và ảnh cũ để đối chiếu. Ảnh xung đột sẽ được loại khỏi lần nộp mới, " +
                            "hãy thêm ảnh thay thế trước khi nộp."
                    } else {
                        "Giữ lại nội dung và ảnh để bạn sửa rồi nộp lại."
                    },
                confirmLabel = "Mở lại báo cáo",
                dismissLabel = "Quay lại",
                onConfirm = {
                    confirmReopen = false
                    onRecover(true)
                },
                onDismiss = { confirmReopen = false },
            )
        }
    }
}

private fun CompletionRecovery.texts(): Triple<String, String, String> =
    when (this) {
        CompletionRecovery.REOPEN_GPS ->
            Triple(
                "Mở lại báo cáo GPS",
                "App giữ lại ảnh, tọa độ và ghi chú. Hãy kiểm tra các cột, " +
                    "chụp và đo lại cột thiếu dữ liệu trước khi nộp.",
                "Mở lại báo cáo",
            )
        CompletionRecovery.REPLACE_PHOTOS ->
            Triple(
                "Thay ảnh lỗi",
                "App sẽ bỏ các ảnh hỏng hoặc bị từ chối và giữ lại nội dung báo cáo cùng các ảnh còn lại.",
                "Mở lại để thay ảnh",
            )
        CompletionRecovery.RESEND, CompletionRecovery.EDIT_REPORT, CompletionRecovery.RECONCILE ->
            Triple("Sửa báo cáo", "App giữ lại nội dung và ảnh để bạn sửa rồi nộp lại.", "Mở lại báo cáo")
    }

private fun WorkOrderMessageTone.toBannerTone(): LuxBannerTone =
    when (this) {
        WorkOrderMessageTone.ERROR -> LuxBannerTone.ERROR
        WorkOrderMessageTone.WARNING -> LuxBannerTone.WARNING
        WorkOrderMessageTone.NEUTRAL -> LuxBannerTone.NEUTRAL
        WorkOrderMessageTone.INFO -> LuxBannerTone.INFO
    }

@Composable
private fun WorkOrderSummaryCard(
    detail: WorkOrderDetail,
    segmentLabels: List<String>,
    showSubmittedBadge: Boolean,
    syncStatus: SyncStatus?,
    today: LocalDate = LocalDate.now(),
) {
    val status = workOrderStatusFromWire(detail.woStatus)
    val kind = workOrderTaskKindFromWire(detail.taskKind)
    val isClosed = detail.isClosed()
    val due =
        dueSummary(detail.dueDate, today).let {
            if (isClosed) it.copy(statusText = null, isOverdue = false, isToday = false) else it
        }
    val isScheduleOverdue =
        !isClosed && workOrderScheduleWindow(detail.scheduledDate, today).isPastSchedule
    val dueColor =
        when (dueTone(due, isScheduleOverdue)) {
            DueTone.ALERT -> LuxTheme.colors.dueOverdue
            DueTone.WARNING -> LuxTheme.colors.dueToday
            DueTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    val items =
        listOfNotNull(
            LuxKeyValue("Tuyến", segmentLabelsText(segmentLabels), wide = true).takeIf { segmentLabels.isNotEmpty() },
            LuxKeyValue("Hạn xử lý", due.dateText, due.statusText, dueColor),
            LuxKeyValue(
                label = workOrderScheduleLabel(kind),
                value = detail.scheduledDate?.let { DateFormatUtils.formatPlainDate(it) } ?: "Chưa có lịch",
                note = "Đã qua lịch".takeIf { isScheduleOverdue && status != WorkOrderStatus.ASSIGNED },
                noteColor = LuxTheme.colors.dueOverdue,
            ),
        )
    LuxSummaryCard(
        title = detail.title,
        overline = kind.label(),
        overlineEnd = detail.workOrderId,
        overlapsTopBar = true,
        modifier = Modifier.testTag("work_order_summary"),
        badges = {
            if (showSubmittedBadge) {
                StatusBadge(
                    text = "Đã đồng bộ",
                    colors = SyncStatus.DONE.badgeColors(),
                    icon = LuxIcons.CloudCheck,
                )
            } else {
                StatusBadge(text = status.label(), colors = status.badgeColors(), icon = status.icon())
                syncStatus?.let { sync ->
                    StatusBadge(text = sync.label(), colors = sync.badgeColors(), icon = sync.luxIcon())
                }
            }
        },
    ) {
        LuxKeyValueGrid(items = items)
    }
}

private const val NOTE_CLAMP_THRESHOLD = 110
private const val NOTE_CLAMP_LINES = 3

@Composable
private fun WorkOrderNotesCard(notes: List<WorkOrderNote>) {
    LuxCollapsibleSection(
        title = "Ghi chú & lịch sử",
        summary = notes.joinToString(", ") { it.label },
        expandOn = notes.filter { it.important }.map { it.label }.toSet().takeIf { it.isNotEmpty() },
        modifier = Modifier.fillMaxWidth().testTag("work_order_notes"),
    ) {
        notes.forEachIndexed { index, note ->
            if (index > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = Spacing.xs),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }
            WorkOrderNoteRow(note = note)
        }
    }
}

@Composable
private fun WorkOrderNoteRow(note: WorkOrderNote) {
    var expanded by rememberSaveable(note.label) { mutableStateOf(false) }
    val canToggle = note.text.length > NOTE_CLAMP_THRESHOLD
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            text = note.label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (note.text.isNotBlank()) {
            Text(
                text = note.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (canToggle && !expanded) NOTE_CLAMP_LINES else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (canToggle) {
            LuxTextButton(text = if (expanded) "Thu gọn" else "Xem thêm", onClick = { expanded = !expanded })
        }
    }
}

private data class PreStartItem(
    val icon: ImageVector,
    val title: String,
    val hint: String,
    val required: Boolean,
)

@Composable
private fun preStartItems(
    kind: WorkOrderTaskKind,
    isElectricalIotOnly: Boolean = false,
): List<PreStartItem> =
    when (kind) {
        WorkOrderTaskKind.REPAIR ->
            listOf(
                PreStartItem(LuxIcons.Camera, "Ảnh sau sửa chữa", "Chụp rõ chóa đèn sau khi sửa", true),
                PreStartItem(LuxIcons.Pencil, "Kết quả sửa chữa", "Tối thiểu 10 ký tự", true),
            )
        WorkOrderTaskKind.INSPECTION ->
            listOfNotNull(
                PreStartItem(
                    LuxIcons.CircleCheck,
                    "Kết quả từng sự cố",
                    "Có sự cố / Không có cho từng sự cố",
                    true,
                ),
                PreStartItem(LuxIcons.Camera, "Ảnh hiện trường", "Thêm ảnh nếu cần minh họa", false)
                    .takeUnless { isElectricalIotOnly },
                PreStartItem(LuxIcons.Pencil, "Ghi chú kiểm tra", "Tối thiểu 10 ký tự", true),
            )
        WorkOrderTaskKind.MAINTENANCE ->
            listOf(
                PreStartItem(LuxIcons.Pencil, "Kết quả bảo dưỡng", "Tối thiểu 10 ký tự", true),
                PreStartItem(LuxIcons.Camera, "Ảnh hiện trường", "Thêm ảnh nếu cần minh họa", false),
            )
        else -> emptyList()
    }

@Composable
private fun PreStartRequirementsPreview(
    kind: WorkOrderTaskKind,
    isElectricalIotOnly: Boolean = false,
) {
    val items = preStartItems(kind, isElectricalIotOnly)
    if (items.isEmpty()) return
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.large)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large),
    ) {
        Column(modifier = Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Cần chuẩn bị để nghiệm thu",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Theo cấu hình của Quản lý. Nhập sau khi bắt đầu.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items.forEach { item ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth().padding(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = item.hint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusBadge(
                    text = if (item.required) "Bắt buộc" else "Không bắt buộc",
                    colors =
                        if (item.required) {
                            AssetCondition.OUT.badgeColors()
                        } else {
                            WorkOrderStatus.OPEN.badgeColors()
                        },
                )
            }
        }
    }
}

@Composable
private fun WorkOrderDetailLoading() {
    LuxLoadingRegion(
        description = "Đang tải chi tiết lệnh",
        appearAfterMillis = LOADING_PLACEHOLDER_DELAY_MS,
        modifier = Modifier.fillMaxWidth().padding(Spacing.lg).testTag("work_order_detail_loading"),
    ) {
        LuxSkeleton(modifier = Modifier.fillMaxWidth().height(140.dp), shape = MaterialTheme.shapes.medium)
        LuxSkeleton(modifier = Modifier.width(160.dp).height(20.dp))
        repeat(3) {
            LuxSkeleton(modifier = Modifier.fillMaxWidth().height(72.dp), shape = MaterialTheme.shapes.medium)
        }
    }
}

private fun sampleRepairWithFaults() =
    WorkOrderDetail(
        workOrderId = "WO-1042",
        title = "Sửa đèn tuyến A",
        woStatus = "assigned",
        taskKind = "repair",
        dueDate = "2026-10-10",
        scheduledDate = "2026-10-09",
        note = "Ưu tiên xử lý trước khi mưa lớn",
        allowedActions = listOf("start"),
        faults =
            listOf(
                WorkOrderFaultDetail(
                    faultId = "FAULT-1",
                    poleId = "POLE-0047",
                    lat = 10.97,
                    lng = 106.49,
                    faultType = "lamp_out",
                    faultStatus = "confirmed",
                    severity = "high",
                    inspectionOutcome = "fault_present",
                ),
            ),
    )

private fun sampleRepairNoFaults() = sampleRepairWithFaults().copy(workOrderId = "WO-1099", faults = emptyList())

private fun sampleSurvey() =
    sampleRepairWithFaults().copy(workOrderId = "WO-2001", taskKind = "survey", faults = emptyList())

@Preview(name = "Success - Repair with faults", showBackground = true, heightDp = 900)
@Composable
private fun WorkOrderDetailScreenRepairPreview() {
    WorkOrderDetailScreen(
        uiState = WorkOrderDetailUiState.Success(detail = sampleRepairWithFaults()),
        onBack = {},
        onStart = {},
        onNavigateFault = { _, _ -> },
        onReportNoteChanged = {},
        onFaultOutcomeSelected = { _, _ -> },
        onSubmit = {},
        onCaptureEvidence = {},
        onRemoveEvidence = {},
    )
}

@Preview(name = "Success - Repair, no faults", showBackground = true)
@Composable
private fun WorkOrderDetailScreenNoFaultsPreview() {
    WorkOrderDetailScreen(
        uiState = WorkOrderDetailUiState.Success(detail = sampleRepairNoFaults()),
        onBack = {},
        onStart = {},
        onNavigateFault = { _, _ -> },
        onReportNoteChanged = {},
        onFaultOutcomeSelected = { _, _ -> },
        onSubmit = {},
        onCaptureEvidence = {},
        onRemoveEvidence = {},
    )
}

@Preview(name = "Success - Survey", showBackground = true)
@Composable
private fun WorkOrderDetailScreenSurveyPreview() {
    WorkOrderDetailScreen(
        uiState = WorkOrderDetailUiState.Success(detail = sampleSurvey()),
        onBack = {},
        onStart = {},
        onNavigateFault = { _, _ -> },
        onReportNoteChanged = {},
        onFaultOutcomeSelected = { _, _ -> },
        onSubmit = {},
        onCaptureEvidence = {},
        onRemoveEvidence = {},
    )
}

@Preview(showBackground = true)
@Composable
private fun WorkOrderDetailScreenLoadingPreview() {
    WorkOrderDetailScreen(
        uiState = WorkOrderDetailUiState.Loading,
        onBack = {},
        onStart = {},
        onNavigateFault = { _, _ -> },
        onReportNoteChanged = {},
        onFaultOutcomeSelected = { _, _ -> },
        onSubmit = {},
        onCaptureEvidence = {},
        onRemoveEvidence = {},
    )
}

@Preview(showBackground = true)
@Composable
private fun WorkOrderDetailScreenEmptyPreview() {
    WorkOrderDetailScreen(
        uiState = WorkOrderDetailUiState.Empty,
        onBack = {},
        onStart = {},
        onNavigateFault = { _, _ -> },
        onReportNoteChanged = {},
        onFaultOutcomeSelected = { _, _ -> },
        onSubmit = {},
        onCaptureEvidence = {},
        onRemoveEvidence = {},
    )
}

@Preview(showBackground = true)
@Composable
private fun WorkOrderDetailScreenErrorPreview() {
    WorkOrderDetailScreen(
        uiState = WorkOrderDetailUiState.Error(message = "Không tải được dữ liệu"),
        onBack = {},
        onStart = {},
        onNavigateFault = { _, _ -> },
        onReportNoteChanged = {},
        onFaultOutcomeSelected = { _, _ -> },
        onSubmit = {},
        onCaptureEvidence = {},
        onRemoveEvidence = {},
    )
}

@Preview(name = "IoT - Inspection", showBackground = true, heightDp = 1000)
@Preview(name = "IoT - Inspection large text", showBackground = true, fontScale = 2f, widthDp = 360)
@Preview(name = "IoT - Inspection night", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WorkOrderDetailScreenIotInspectionPreview() {
    com.luxmap.core.theme.LuxMapTheme {
        WorkOrderDetailScreen(
            uiState = WorkOrderDetailUiState.Success(detail = sampleIotWorkOrder("inspection")),
            onBack = {},
            onStart = {},
            onNavigateFault = { _, _ -> },
            onReportNoteChanged = {},
            onFaultOutcomeSelected = { _, _ -> },
            onSubmit = {},
            onCaptureEvidence = {},
            onRemoveEvidence = {},
        )
    }
}

@Preview(name = "IoT - Repair", showBackground = true, heightDp = 1000)
@Preview(name = "IoT - Repair large text", showBackground = true, fontScale = 2f, widthDp = 360)
@Preview(name = "IoT - Repair night", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WorkOrderDetailScreenIotRepairPreview() {
    com.luxmap.core.theme.LuxMapTheme {
        WorkOrderDetailScreen(
            uiState = WorkOrderDetailUiState.Success(detail = sampleIotWorkOrder("repair")),
            onBack = {},
            onStart = {},
            onNavigateFault = { _, _ -> },
            onReportNoteChanged = {},
            onFaultOutcomeSelected = { _, _ -> },
            onSubmit = {},
            onCaptureEvidence = {},
            onRemoveEvidence = {},
        )
    }
}

private fun sampleIotWorkOrder(kind: String): WorkOrderDetail =
    sampleRepairWithFaults().let { detail ->
        detail.copy(
            taskKind = kind,
            woStatus = "in_progress",
            allowedActions = listOf("complete"),
            faults =
                listOf(
                    detail.faults.single().copy(
                        poleId = null,
                        faultType = "voltage_anomaly",
                        cabinetId = "CAB-001",
                        originNodeId = "NODE-004-LONG-DEVICE-IDENTIFIER",
                        feederId = "FDR-001",
                        iotAnomalyCode = "voltage_loss",
                    ),
                    detail.faults.single().copy(
                        faultId = "FAULT-2",
                        poleId = null,
                        faultType = "iot_hardware_fault",
                        originNodeId = "NODE-005",
                    ),
                ),
        )
    }
