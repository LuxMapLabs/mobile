package com.luxmap.feature.workorder.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luxmap.core.network.ConnectivityObserver
import com.luxmap.feature.survey.data.PoleListItem
import com.luxmap.feature.survey.data.PoleListRepository
import com.luxmap.feature.workorder.data.ELECTRICAL_IOT_DIAGNOSES
import com.luxmap.feature.workorder.data.EvidenceReconciliation
import com.luxmap.feature.workorder.data.WorkOrderCompletionRepository
import com.luxmap.feature.workorder.data.WorkOrderDetail
import com.luxmap.feature.workorder.data.WorkOrderDetailRepository
import com.luxmap.feature.workorder.data.WorkOrderDraft
import com.luxmap.feature.workorder.data.WorkOrderDraftRepository
import com.luxmap.feature.workorder.data.WorkOrderEvidenceRepository
import com.luxmap.feature.workorder.data.dto.EvidenceItemDto
import com.luxmap.feature.workorder.data.sync.FaultOutcome
import com.luxmap.feature.workorder.data.sync.forCurrentContract
import com.luxmap.feature.workorder.polegps.data.PoleGpsRepository
import com.luxmap.feature.workorder.polegps.data.observationPoleIds
import com.luxmap.feature.workorder.repairfixture.data.FixtureDeclaration
import com.luxmap.feature.workorder.repairfixture.data.RepairFixtureRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.lastOrNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class WorkOrderDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val detailRepository: WorkOrderDetailRepository,
        private val completionRepository: WorkOrderCompletionRepository,
        private val poleGpsRepository: PoleGpsRepository,
        private val poleListRepository: PoleListRepository,
        private val connectivityObserver: ConnectivityObserver,
        private val draftRepository: WorkOrderDraftRepository,
        private val evidenceRepository: WorkOrderEvidenceRepository,
        private val repairFixtureRepository: RepairFixtureRepository,
    ) : ViewModel() {
        private val workOrderId: String = checkNotNull(savedStateHandle[WORK_ORDER_ID_ARG])

        private val _uiState = MutableStateFlow<WorkOrderDetailUiState>(WorkOrderDetailUiState.Loading)
        val uiState: StateFlow<WorkOrderDetailUiState> = _uiState.asStateFlow()

        private val _isRefreshing = MutableStateFlow(false)
        val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

        private val serverAfterEvidenceCount = MutableStateFlow(0)
        private val serverObservationPoleIds = MutableStateFlow<Set<String>?>(null)
        private val detailState = MutableStateFlow<WorkOrderDetail?>(null)
        private var submittedDetail: WorkOrderDetail? = null
        private val poleReferencesState =
            MutableStateFlow<List<com.luxmap.feature.workorder.polegps.data.PoleReference>>(emptyList())
        private val poleLabelsState = MutableStateFlow(OrderPoleLabels())
        private val orderPolesState = MutableStateFlow<List<PoleListItem>>(emptyList())
        private val serverLabelPoleIds = MutableStateFlow<Set<String>>(emptySet())
        private val serverAfterPoleIds = MutableStateFlow<Set<String>>(emptySet())

        private val _startedSurveyWorkOrderId = MutableSharedFlow<String>(extraBufferCapacity = 1)
        val startedSurveyWorkOrderId: SharedFlow<String> = _startedSurveyWorkOrderId.asSharedFlow()

        private val submitEventChannel = Channel<ReportSubmitEvent>(Channel.BUFFERED)
        val submitEvents = submitEventChannel.receiveAsFlow()

        private var loadJob: Job? = null
        private val draftMutex = Mutex()
        private var draftJob: Job? = null
        private var draftRevision = 0L
        private var draftDirty = false
        private var draftLoaded = false
        private var draftOwner: String? = null
        private var fixtureSeedKey: String? = null
        private var lastSubmitStatus: String? = null

        init {
            load()
            // Back in coverage after a failed load: try again without waiting for a tap.
            viewModelScope.launch {
                connectivityObserver.isOnline.distinctUntilChanged().drop(1).filter { it }.collect { retry() }
            }
        }

        fun retry() {
            val current = _uiState.value
            if (current !is WorkOrderDetailUiState.Error && current !is WorkOrderDetailUiState.Empty) return
            detailState.value = null
            _uiState.value = WorkOrderDetailUiState.Loading
            load()
        }

        fun onPullRefresh() {
            viewModelScope.launch { completionRepository.syncNow() }
            if (_uiState.value !is WorkOrderDetailUiState.Success) return retry()
            if (_isRefreshing.value) return
            _isRefreshing.value = true
            viewModelScope.launch {
                try {
                    detailRepository.observeWorkOrderDetail(workOrderId).lastOrNull()?.let { detail ->
                        detailState.value = detail
                        refreshServerEvidence(detail)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                } finally {
                    _isRefreshing.value = false
                }
            }
        }

        private fun load() {
            loadJob?.cancel()
            loadJob =
                viewModelScope.launch {
                    collectDetail()
                }
        }

        private suspend fun reloadDetailAfterConflict() {
            try {
                var latest: WorkOrderDetail? = null
                detailRepository.observeWorkOrderDetail(workOrderId).collect { latest = it }
                latest?.let { detailState.value = it }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }

        private suspend fun refreshServerEvidence(detail: WorkOrderDetail) {
            if (detail.taskKind == "pole_gps_update") {
                refreshGpsEvidence()
                return
            }
            if (detail.taskKind != "repair") return
            try {
                val cached = evidenceRepository.cached(workOrderId)
                serverAfterEvidenceCount.value = cached.count { it.kind == "after" }
                serverLabelPoleIds.value = cached.labelPoleIds()
                serverAfterPoleIds.value = cached.afterPoleIds()
                val fresh = evidenceRepository.refresh(workOrderId)
                serverAfterEvidenceCount.value = fresh.count { it.kind == "after" }
                serverLabelPoleIds.value = fresh.labelPoleIds()
                serverAfterPoleIds.value = fresh.afterPoleIds()
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpException) {
                if (e.code() == 403 || e.code() == 404) serverAfterEvidenceCount.value = 0
            } catch (_: Exception) {
                // Keep the last complete snapshot while the network is unavailable.
            }
        }

        private suspend fun refreshGpsEvidence() {
            try {
                val poleIds = evidenceRepository.refreshFromServer(workOrderId).observationPoleIds()
                poleGpsRepository.confirmRetainedPhotos(workOrderId, poleIds)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The persisted snapshot observer keeps the last complete cache when offline.
            }
        }

        private suspend fun refreshPoleLabels(detail: WorkOrderDetail) {
            val hasPoles =
                detail.taskKind == "survey" || detail.taskKind == "pole_gps_update" ||
                    detail.segmentId != null || detail.faults.any { it.poleId != null }
            if (!hasPoles) return
            try {
                val cached = poleListRepository.cachedPoles(workOrderId)
                if (cached.isNotEmpty()) {
                    poleLabelsState.value = orderPoleLabels(detail, cached)
                    orderPolesState.value = cached
                }
                poleListRepository.poles(workOrderId).onSuccess {
                    poleLabelsState.value = orderPoleLabels(detail, it.poles)
                    orderPolesState.value = it.poles
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }

        private suspend fun collectDetail() =
            coroutineScope {
                launch {
                    var latest: WorkOrderDetail? = null
                    try {
                        detailRepository.observeWorkOrderDetail(workOrderId).collect { emitted ->
                            latest = emitted
                            if (emitted != null) detailState.value = emitted
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (detailState.value == null) {
                            _uiState.value =
                                WorkOrderDetailUiState.Error(
                                    message = e.message ?: "Không tải được dữ liệu lệnh",
                                    isNetworkError = e is IOException,
                                )
                        }
                        return@launch
                    }
                    val detail = latest
                    if (detail == null) {
                        detailState.value = null
                        _uiState.value = WorkOrderDetailUiState.Empty
                    } else {
                        if (detail.taskKind == "pole_gps_update") {
                            poleGpsRepository.refreshRoute(workOrderId)
                            refreshPoleLabels(detail)
                            poleReferencesState.value = poleGpsRepository.poleReferences(workOrderId)
                        }
                        if (detail.taskKind == "pole_gps_update") {
                            launch {
                                evidenceRepository.observeCachedSnapshot(workOrderId).collect {
                                    serverObservationPoleIds.value = it?.observationPoleIds()
                                }
                            }
                        }
                        launch { refreshServerEvidence(detail) }
                        // Started without signal: reload once the start reaches the server, so the
                        // "Đã bắt đầu khi không có mạng" notice goes away on its own.
                        if (detail.startPendingSync) {
                            launch {
                                detailRepository.awaitStartSent(workOrderId)
                                load()
                            }
                        }
                        // Saves the route's poles on the device while there is signal, so the
                        // survey can still be walked if it drops later.
                        if (detail.taskKind != "pole_gps_update") launch { refreshPoleLabels(detail) }
                    }
                }
                combine(
                    detailState,
                    completionRepository.observeEvidenceList(workOrderId),
                    completionRepository.observeCompletion(workOrderId),
                    connectivityObserver.isOnline,
                ) { latestDetail, evidence, completion, isOnline -> Quad(latestDetail, evidence, completion, isOnline) }
                    .combine(
                        poleGpsRepository.observeMeasurements(workOrderId),
                    ) { quad, measurements -> quad to measurements }
                    .combine(poleGpsRepository.observeAttachments(workOrderId)) { (quad, measurements), attachments ->
                        Triple(quad, measurements, attachments)
                    }
                    .combine(
                        combine(poleReferencesState, poleLabelsState) { references, labels -> references to labels },
                    ) {
                            (quad, measurements, attachments), (references, labels) ->
                        Quint(
                            quad.first,
                            quad.second,
                            quad.third,
                            quad.fourth,
                            PoleGpsData(measurements, attachments, references, labels),
                        )
                    }
                    .combine(serverAfterEvidenceCount) { data, count -> data to count }
                    .combine(serverObservationPoleIds) { data, poleIds -> data to poleIds }
                    .combine(
                        combine(
                            repairFixtureRepository.observe(workOrderId),
                            orderPolesState,
                            serverLabelPoleIds,
                            serverAfterPoleIds,
                            completionRepository.observeSubmissionError(workOrderId),
                        ) { declarations, poles, labels, afters, error ->
                            FixtureData(declarations, poles, labels, afters, error)
                        },
                    ) { data, fixtures -> data to fixtures }
                    .combine(
                        completionRepository.observeIsSyncing(workOrderId).onStart { emit(false) },
                    ) { pair, isSyncing ->
                        Triple(pair.first, pair.second, isSyncing)
                    }
                    .collect { (withObservations, fixtures, isSyncing) ->
                        val (serverData, observationPoleIds) = withObservations
                        val (data, serverCount) = serverData
                        val (latestDetail, evidence, completion, isOnline, poleGpsData) = data
                        if (latestDetail != null) {
                            val current = _uiState.value as? WorkOrderDetailUiState.Success
                            val confirmsReturn =
                                current?.copy(
                                    detail = submittedDetail ?: current.detail,
                                    localCompletion = completion,
                                )?.confirmsNewReturn(latestDetail) == true
                            val next =
                                current?.copy(
                                    detail = latestDetail,
                                    justSubmitted = current.justSubmitted && !confirmsReturn,
                                    localEvidence = evidence,
                                    serverAfterEvidenceCount = serverCount,
                                    serverObservationPoleIds = observationPoleIds,
                                    localCompletion = completion,
                                    isOnline = isOnline,
                                    poleMeasurements = poleGpsData.measurements,
                                    poleAttachments = poleGpsData.attachments,
                                    poleReferences = poleGpsData.references,
                                    poleLabels = poleGpsData.labels,
                                    fixtureDeclarations = fixtures.declarations,
                                    orderPoles = fixtures.poles,
                                    serverLabelPoleIds = fixtures.labelPoleIds,
                                    serverAfterPoleIds = fixtures.afterPoleIds,
                                    submissionError = fixtures.submissionError,
                                    isSyncing = isSyncing,
                                    today = serverToday(),
                                ) ?: WorkOrderDetailUiState.Success(
                                    detail = latestDetail,
                                    localEvidence = evidence,
                                    serverAfterEvidenceCount = serverCount,
                                    serverObservationPoleIds = observationPoleIds,
                                    localCompletion = completion,
                                    isOnline = isOnline,
                                    poleMeasurements = poleGpsData.measurements,
                                    poleAttachments = poleGpsData.attachments,
                                    poleReferences = poleGpsData.references,
                                    poleLabels = poleGpsData.labels,
                                    fixtureDeclarations = fixtures.declarations,
                                    orderPoles = fixtures.poles,
                                    serverLabelPoleIds = fixtures.labelPoleIds,
                                    serverAfterPoleIds = fixtures.afterPoleIds,
                                    submissionError = fixtures.submissionError,
                                    isSyncing = isSyncing,
                                    today = serverToday(),
                                )
                            val submitStatus = completion?.submitStatus
                            val turnedIntoConflict =
                                submitStatus == "conflict" && lastSubmitStatus != null && lastSubmitStatus != "conflict"
                            val turnedIntoSynced =
                                submitStatus == "synced" && lastSubmitStatus != "synced" &&
                                    (lastSubmitStatus != null || current?.justSubmitted == true)
                            if (turnedIntoConflict || turnedIntoSynced) {
                                viewModelScope.launch { reloadDetailAfterConflict() }
                            }
                            lastSubmitStatus = submitStatus
                            val restoredDraft =
                                completion?.takeIf {
                                    it.submitStatus == "draft" && current?.localCompletion?.submitStatus != "draft"
                                }
                            _uiState.value =
                                if (restoredDraft == null) {
                                    next
                                } else {
                                    val outcomes =
                                        restoredDraft.faultOutcomesJson?.let {
                                            Json.decodeFromString<List<FaultOutcome>>(it)
                                        }.orEmpty().map { it.forCurrentContract() }
                                    next.copy(
                                        reportNote = restoredDraft.reportNote,
                                        materialsUsed = restoredDraft.materialsUsed.orEmpty(),
                                        faultOutcomes = outcomes.associate { it.faultId to it.outcome },
                                        faultDiagnoses =
                                            outcomes.mapNotNull { outcome ->
                                                outcome.diagnosis?.let { outcome.faultId to it }
                                            }.toMap(),
                                        faultDiagnosisNotes =
                                            outcomes.mapNotNull { outcome ->
                                                outcome.diagnosisNote?.let { outcome.faultId to it }
                                            }.toMap(),
                                        justSubmitted = false,
                                    )
                                }
                            seedFixturesFromServer(next)
                            if (!draftLoaded) {
                                draftLoaded = true
                                restoreDraft()
                            }
                        }
                    }
            }

        fun retryAttachment(attachmentId: String) {
            viewModelScope.launch { poleGpsRepository.retryAttachment(workOrderId, attachmentId) }
        }

        fun start() {
            val current = _uiState.value
            if (current !is WorkOrderDetailUiState.Success || current.isStarting) return
            _uiState.value = current.copy(isStarting = true, startError = null)
            viewModelScope.launch {
                detailRepository.start(workOrderId).fold(
                    onSuccess = { detail ->
                        updateSuccess { it.copy(detail = detail, isStarting = false, startError = null) }
                        detailState.value = detail
                        if (detail.startPendingSync) {
                            viewModelScope.launch {
                                detailRepository.awaitStartSent(workOrderId)
                                load()
                            }
                        }
                        if (detail.taskKind == "survey") {
                            _startedSurveyWorkOrderId.tryEmit(workOrderId)
                        }
                    },
                    onFailure = { e ->
                        updateSuccess { it.copy(isStarting = false, startError = startErrorMessage(e)) }
                    },
                )
            }
        }

        fun onReportNoteChanged(value: String) {
            if ((_uiState.value as? WorkOrderDetailUiState.Success)?.isSubmitting == true) return
            updateSuccess { it.copy(reportNote = value) }
            draftDirty = true
            draftRevision++
            scheduleDraftSave()
        }

        fun onFaultOutcomeSelected(
            faultId: String,
            outcome: String,
        ) {
            if ((_uiState.value as? WorkOrderDetailUiState.Success)?.isSubmitting == true) return
            updateSuccess { it.copy(faultOutcomes = it.faultOutcomes + (faultId to outcome)) }
            draftDirty = true
            draftRevision++
            scheduleDraftSave()
        }

        fun onFaultDiagnosisSelected(
            faultId: String,
            diagnosis: String,
        ) {
            if ((_uiState.value as? WorkOrderDetailUiState.Success)?.isSubmitting == true) return
            if (diagnosis !in ELECTRICAL_IOT_DIAGNOSES) return
            updateSuccess { it.copy(faultDiagnoses = it.faultDiagnoses + (faultId to diagnosis)) }
            draftDirty = true
            draftRevision++
            scheduleDraftSave()
        }

        fun onFaultDiagnosisNoteChanged(
            faultId: String,
            value: String,
        ) {
            if ((_uiState.value as? WorkOrderDetailUiState.Success)?.isSubmitting == true) return
            updateSuccess { it.copy(faultDiagnosisNotes = it.faultDiagnosisNotes + (faultId to value)) }
            draftDirty = true
            draftRevision++
            scheduleDraftSave()
        }

        fun submit() {
            val current = _uiState.value
            if (current !is WorkOrderDetailUiState.Success || !current.canSubmitNow(current.today) ||
                current.justSubmitted
            ) {
                return
            }
            _uiState.value = current.copy(isSubmitting = true, submitError = null)
            viewModelScope.launch {
                try {
                    draftJob?.cancelAndJoin()
                    prepareReworkIfNeeded(current)
                    if (current.detail.taskKind == "repair") {
                        current.staleFixturePoleIds().forEach { repairFixtureRepository.remove(workOrderId, it) }
                    }
                    val faultOutcomes =
                        if (current.detail.taskKind == "inspection" && current.detail.faults.isNotEmpty()) {
                            current.detail.faults.map { fault ->
                                val outcome = current.faultOutcomes.getValue(fault.faultId)
                                val diagnosis = current.electricalDiagnosisFor(fault)
                                val diagnosisNote =
                                    if (diagnosis != null) {
                                        current.faultDiagnosisNotes[fault.faultId].orEmpty().trim()
                                    } else {
                                        null
                                    }
                                FaultOutcome(
                                    faultId = fault.faultId,
                                    outcome = outcome,
                                    diagnosis = diagnosis,
                                    diagnosisNote = diagnosisNote,
                                )
                            }
                        } else {
                            null
                        }
                    completionRepository.submitCompletion(
                        workOrderId = workOrderId,
                        taskKind = current.detail.taskKind,
                        reportNote = current.reportNote,
                        materialsUsed = null,
                        faultOutcomes = faultOutcomes,
                    )
                    submittedDetail = current.detail
                    updateSuccess { it.copy(justSubmitted = true) }
                    // Submission already succeeded locally. A cleanup failure must not turn it into
                    // a failed submit or invite a duplicate submission.
                    try {
                        draftMutex.withLock {
                            draftOwner?.let { draftRepository.delete(it, workOrderId) }
                            draftDirty = false
                        }
                        updateSuccess { it.copy(hasDraft = false, draftError = null) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        updateSuccess { it.copy(draftError = "Báo cáo đã lưu; chưa xoá được bản nháp") }
                    }
                    submitEventChannel.send(ReportSubmitEvent.SavedLocally)
                    val afterSubmit = _uiState.value
                    if (afterSubmit is WorkOrderDetailUiState.Success) {
                        _uiState.value = afterSubmit.copy(isSubmitting = false, justSubmitted = true)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    updateSuccess {
                        it.copy(
                            submitError = e.message ?: "Không lưu được báo cáo.",
                            justSubmitted = false,
                        )
                    }
                    submitEventChannel.send(ReportSubmitEvent.Failed(e.message ?: "Không lưu được báo cáo."))
                } finally {
                    updateSuccess { it.copy(isSubmitting = false) }
                    if ((_uiState.value as? WorkOrderDetailUiState.Success)?.justSubmitted != true) {
                        scheduleDraftSave()
                    }
                }
            }
        }

        fun requestCancellation(reason: String) {
            val current = _uiState.value
            if (current !is WorkOrderDetailUiState.Success || current.isRequestingCancellation) return
            _uiState.value = current.copy(isRequestingCancellation = true, cancellationError = null)
            viewModelScope.launch {
                detailRepository.requestCancellation(workOrderId, reason).fold(
                    onSuccess = { detail ->
                        updateSuccess { it.copy(detail = detail, isRequestingCancellation = false) }
                        detailState.value = detail
                    },
                    onFailure = { e ->
                        updateSuccess {
                            it.copy(
                                isRequestingCancellation = false,
                                cancellationError = cancellationErrorMessage(e),
                            )
                        }
                    },
                )
            }
        }

        fun removeEvidence(clientOpId: String) {
            viewModelScope.launch {
                completionRepository.removeDraftEvidence(workOrderId, clientOpId)
            }
        }

        fun recoverEvidenceSubmission(replace: Boolean) {
            val current = _uiState.value as? WorkOrderDetailUiState.Success ?: return
            val requiresReconciliation =
                current.detail.taskKind in setOf("inspection", "repair", "pole_gps_update", "maintenance") &&
                    (
                        current.localCompletion?.submitStatus == "conflict" ||
                            current.localEvidence.any { it.uploadStatus == "conflict" }
                    )
            if (requiresReconciliation) {
                reconcileEvidenceSubmission(current, replace)
                return
            }
            if (current.isSubmitting || current.localCompletion?.submitStatus != "failed") return
            updateSuccess { it.copy(isSubmitting = true, submitError = null) }
            viewModelScope.launch {
                val changed =
                    try {
                        if (replace) {
                            completionRepository.reopenEvidenceSubmission(workOrderId)
                        } else {
                            completionRepository.retryEvidenceSubmission(workOrderId)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        false
                    }
                if (changed) refreshServerEvidence(current.detail)
                updateSuccess {
                    it.copy(
                        isSubmitting = false,
                        submitError = if (changed) null else "Không cập nhật được bản nộp. Vui lòng thử lại.",
                    )
                }
            }
        }

        private fun reconcileEvidenceSubmission(
            current: WorkOrderDetailUiState.Success,
            reopen: Boolean,
        ) {
            if (current.isSubmitting) return
            updateSuccess { it.copy(isSubmitting = true, submitError = null) }
            viewModelScope.launch {
                try {
                    if (reopen) {
                        val checkedId =
                            when (val checked = current.evidenceReconciliation) {
                                is EvidenceReconciliation.CanReopen -> checked.clientOpId
                                is EvidenceReconciliation.NeedsPhotoReplacement -> checked.clientOpId
                                else -> null
                            }
                        val changed =
                            checkedId != null &&
                                completionRepository.reopenConflictedEvidenceSubmission(workOrderId, checkedId)
                        updateSuccess {
                            it.copy(
                                justSubmitted = if (changed) false else it.justSubmitted,
                                evidenceReconciliation = null,
                                submitError = if (changed) null else "Lệnh đã thay đổi. Hãy tải lại và đối chiếu.",
                            )
                        }
                        if (changed) {
                            refreshServerEvidence(current.detail)
                            onPullRefresh()
                        }
                    } else {
                        val result = completionRepository.reconcileEvidenceSubmission(workOrderId)
                        updateSuccess { it.copy(evidenceReconciliation = result) }
                        if (result == EvidenceReconciliation.Accepted) onPullRefresh()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    updateSuccess { it.copy(evidenceReconciliation = EvidenceReconciliation.Unavailable) }
                } finally {
                    updateSuccess { it.copy(isSubmitting = false) }
                }
            }
        }

        private fun seedFixturesFromServer(state: WorkOrderDetailUiState.Success) {
            val detail = state.detail
            if (detail.taskKind != "repair" || "complete" !in detail.allowedActions) return
            if (state.localCompletion?.submitStatus in setOf("pending", "failed", "conflict")) return
            val key = detail.updatedAt ?: detail.workOrderId
            if (key == fixtureSeedKey) return
            fixtureSeedKey = key
            viewModelScope.launch { repairFixtureRepository.seedFromServer(workOrderId, detail.fixtureChanges) }
        }

        fun saveFixtureDeclaration(declaration: FixtureDeclaration) {
            viewModelScope.launch { repairFixtureRepository.save(workOrderId, declaration) }
        }

        fun captureFixturePhoto(
            declaration: FixtureDeclaration,
            onReady: () -> Unit,
        ) {
            val current = _uiState.value as? WorkOrderDetailUiState.Success ?: return
            viewModelScope.launch {
                repairFixtureRepository.save(workOrderId, declaration)
                flushDraft()
                prepareReworkIfNeeded(current)
                onReady()
            }
        }

        fun prepareEvidenceCapture(onReady: () -> Unit) {
            val current = _uiState.value as? WorkOrderDetailUiState.Success ?: return
            viewModelScope.launch {
                flushDraft()
                prepareReworkIfNeeded(current)
                onReady()
            }
        }

        private fun WorkOrderDetailUiState.Success.isDraftEditable(): Boolean =
            "complete" in detail.allowedActions && !hasActiveLocalCompletion() && !justSubmitted

        private suspend fun restoreDraft() {
            try {
                draftOwner = draftRepository.ownerUserId()
                val owner = draftOwner ?: return
                val current = _uiState.value as? WorkOrderDetailUiState.Success ?: return
                if (!current.isDraftEditable()) return
                val draft = draftRepository.load(owner, workOrderId) ?: return
                val latest = _uiState.value as? WorkOrderDetailUiState.Success ?: return
                if (draftDirty || !latest.isDraftEditable() || latest.isSubmitting) return
                updateSuccess {
                    it.copy(
                        reportNote = draft.reportNote,
                        materialsUsed = draft.materialsUsed,
                        faultOutcomes = draft.faultOutcomes,
                        faultDiagnoses = draft.faultDiagnoses,
                        faultDiagnosisNotes = draft.faultDiagnosisNotes,
                        hasDraft = true,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                updateSuccess { it.copy(draftError = "Không đọc được bản nháp trên máy") }
            }
        }

        private fun scheduleDraftSave() {
            draftJob?.cancel()
            if (!draftDirty) return
            draftJob =
                viewModelScope.launch {
                    delay(500)
                    saveDraft()
                }
        }

        suspend fun flushDraft() {
            draftJob?.cancelAndJoin()
            saveDraft()
        }

        private suspend fun saveDraft() =
            draftMutex.withLock {
                val current = _uiState.value as? WorkOrderDetailUiState.Success ?: return@withLock
                if (!draftDirty || !current.isDraftEditable() || current.isSubmitting) return@withLock
                val revision = draftRevision
                try {
                    val owner =
                        draftOwner ?: draftRepository.ownerUserId()?.also { draftOwner = it }
                            ?: error("Chưa xác định được người dùng để lưu nháp")
                    draftRepository.save(
                        owner,
                        workOrderId,
                        WorkOrderDraft(
                            current.reportNote,
                            current.materialsUsed,
                            current.faultOutcomes,
                            current.faultDiagnosisNotes,
                            current.faultDiagnoses,
                        ),
                    )
                    if (revision == draftRevision) draftDirty = false
                    updateSuccess { it.copy(hasDraft = true, draftError = null) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    updateSuccess { it.copy(draftError = "Chưa lưu được bản nháp trên máy") }
                }
            }

        private suspend fun prepareReworkIfNeeded(state: WorkOrderDetailUiState.Success) {
            val previous = state.localCompletion ?: return
            if (state.detail.taskKind !in listOf("repair", "inspection", "pole_gps_update", "maintenance")) return
            if (previous.submitStatus == "synced" && isReturnedForRework(state)) {
                completionRepository.prepareEvidenceRework(workOrderId, previous.clientOpId)
            }
        }

        private fun updateSuccess(transform: (WorkOrderDetailUiState.Success) -> WorkOrderDetailUiState.Success) {
            val current = _uiState.value
            if (current is WorkOrderDetailUiState.Success) {
                _uiState.value = transform(current)
            }
        }

        private fun startErrorMessage(e: Throwable): String =
            if (e is IOException) "Mất kết nối. Vui lòng thử lại." else "Không bắt đầu được lệnh này"

        private fun cancellationErrorMessage(e: Throwable): String =
            if (e is IOException) "Mất kết nối. Vui lòng thử lại." else "Không gửi được yêu cầu hủy"

        private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

        private data class Quint<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)

        private data class PoleGpsData(
            val measurements: List<com.luxmap.feature.workorder.polegps.data.PoleMeasurement>,
            val attachments: List<com.luxmap.feature.workorder.polegps.data.PoleGpsAttachment>,
            val references: List<com.luxmap.feature.workorder.polegps.data.PoleReference>,
            val labels: OrderPoleLabels,
        )

        companion object {
            const val WORK_ORDER_ID_ARG = "workOrderId"
        }
    }

private data class FixtureData(
    val declarations: List<FixtureDeclaration>,
    val poles: List<PoleListItem>,
    val labelPoleIds: Set<String>,
    val afterPoleIds: Set<String>,
    val submissionError: String?,
)

private fun List<EvidenceItemDto>.labelPoleIds(): Set<String> =
    filter { it.kind == "fixture_label" }.mapNotNull { it.poleId }.toSet()

private fun List<EvidenceItemDto>.afterPoleIds(): Set<String> =
    filter { it.kind == "after" }.mapNotNull { it.poleId }.toSet()
