package com.luxmap.feature.survey.ui.polephoto

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luxmap.core.security.TokenStore
import com.luxmap.core.theme.SyncStatus
import com.luxmap.feature.survey.data.LuxReadingRepository
import com.luxmap.feature.survey.data.PoleListRepository
import com.luxmap.feature.survey.data.PolePhotoRepository
import com.luxmap.feature.survey.data.entity.LocalPolePhotoEntity
import com.luxmap.feature.survey.data.latestForPhoto
import com.luxmap.feature.workorder.data.WorkOrderCompletionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PoleListViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val poleListRepository: PoleListRepository,
        private val polePhotoRepository: PolePhotoRepository,
        private val completionRepository: WorkOrderCompletionRepository,
        private val tokenStore: TokenStore,
        private val luxReadingRepository: LuxReadingRepository,
    ) : ViewModel() {
        private val workOrderId: String = checkNotNull(savedStateHandle[WORK_ORDER_ID_ARG])
        private val _uiState = MutableStateFlow<PoleListUiState>(PoleListUiState.Loading)
        val uiState: StateFlow<PoleListUiState> = _uiState.asStateFlow()

        private val _aiResultState = MutableStateFlow<PolePhotoResultUiState?>(null)
        val aiResultState: StateFlow<PolePhotoResultUiState?> = _aiResultState.asStateFlow()

        private val _surveyCompleteFailed = MutableSharedFlow<String>(extraBufferCapacity = 1)
        val surveyCompleteFailed: SharedFlow<String> = _surveyCompleteFailed.asSharedFlow()
        private val _surveyReopenFailed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val surveyReopenFailed: SharedFlow<Unit> = _surveyReopenFailed.asSharedFlow()
        private val _aiComparisonFailed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val aiComparisonFailed: SharedFlow<Unit> = _aiComparisonFailed.asSharedFlow()
        private var submissionAction: Job? = null

        init {
            load()
        }

        fun onRetry() {
            _uiState.value = PoleListUiState.Loading
            load()
        }

        fun onViewAiResult(serverPhotoId: String) {
            viewModelScope.launch {
                // Offline-first: show whatever is already cached in Room immediately (marked
                // stale), instead of a Loading spinner - only fall back to Loading when there is
                // nothing cached yet. A failed refresh then keeps the stale cache on screen
                // rather than replacing it with an error.
                val cachedPhoto = polePhotoRepository.cachedResult(serverPhotoId)
                val cached = cachedPhoto?.toResultUiState(isStale = true, luxValue = luxFor(cachedPhoto))
                _aiResultState.value = cached ?: PolePhotoResultUiState.Loading

                polePhotoRepository.fetchResult(workOrderId, serverPhotoId).fold(
                    onSuccess = { photo ->
                        val fresh = photo.toResultUiState(isStale = false, luxValue = luxFor(photo))
                        _aiResultState.value = fresh ?: PolePhotoResultUiState.Empty
                    },
                    onFailure = { e ->
                        _aiResultState.value =
                            cached ?: PolePhotoResultUiState.Error(
                                message = e.message ?: "Không tải được kết quả AI",
                                isNetworkError = e is IOException,
                            )
                    },
                )
            }
        }

        // null means no usable cached AI result yet (aiStatus itself is null - never fetched).
        // Both "available" and "unavailable" map to Success now - even when the AI model failed
        // entirely (cvState null), the Field Engineer must still be able to review it (business
        // rule D-2, ticket PHOTO-REVIEW) - there is no longer a separate "AI failed" dead end.
        private suspend fun luxFor(photo: LocalPolePhotoEntity): Double? =
            luxReadingRepository.observeReadings(workOrderId).first().latestForPhoto(photo.photoId)?.luxValue

        private fun LocalPolePhotoEntity.toResultUiState(
            isStale: Boolean,
            luxValue: Double?,
        ): PolePhotoResultUiState? =
            if (aiStatus == null) {
                null
            } else {
                PolePhotoResultUiState.Success(
                    filePath = filePath,
                    cvState = cvState,
                    confidence = confidence,
                    modelVersion = modelVersion,
                    analyzedAt = analyzedAt,
                    finalCvState = finalCvState,
                    reviewNote = reviewNote,
                    reviewedBy = reviewedBy,
                    reviewedAt = reviewedAt,
                    decision = decision,
                    decisionNote = decisionNote,
                    decidedBy = decidedBy,
                    decidedAt = decidedAt,
                    draftFinalCvState = draftFinalCvState,
                    draftReviewNote = draftReviewNote,
                    isStale = isStale,
                    mediaType = mediaType,
                    videoUrl = videoUrl,
                    luxValue = luxValue,
                )
            }

        suspend fun currentAuthorizationHeader(): String? =
            tokenStore.currentTokens()?.let { "Bearer ${it.accessToken}" }

        fun onDismissAiResult() {
            _aiResultState.value = null
        }

        suspend fun withdrawResult(serverPhotoId: String) {
            polePhotoRepository.withdrawResult(workOrderId, serverPhotoId)
            onDismissAiResult()
        }

        // Used to just navigate back right away (PoleListRoute's onDone), leaving the work order
        // stuck "in_progress" forever - there was no other call site for POST
        // /work-orders/{id}/complete for a survey work order.
        fun onComplete() {
            val state = _uiState.value as? PoleListUiState.Success ?: return
            if (!state.canComplete || submissionAction?.isActive == true) return
            submissionAction =
                viewModelScope.launch {
                    try {
                        polePhotoRepository.enqueuePendingReviews(workOrderId)
                        completionRepository.submitCompletion(
                            workOrderId = workOrderId,
                            taskKind = "survey",
                            reportNote = surveyReportNote(state.poles),
                            materialsUsed = null,
                            faultOutcomes = null,
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        _surveyCompleteFailed.tryEmit(e.message ?: "Không lưu được báo cáo.")
                    }
                }
        }

        fun onReopenSurvey() {
            val state = _uiState.value as? PoleListUiState.Success ?: return
            if (!state.submissionStatus.canRequestReopen || submissionAction?.isActive == true) return
            submissionAction =
                viewModelScope.launch {
                    try {
                        if (!completionRepository.reopenFailedSurvey(workOrderId)) _surveyReopenFailed.tryEmit(Unit)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        _surveyReopenFailed.tryEmit(Unit)
                    }
                }
        }

        fun onConfirmStatus(
            localMediaId: String,
            status: Observation,
            note: String? = null,
        ) {
            if (status == Observation.UNSURE) return
            editConfirmation(localMediaId) {
                polePhotoRepository.confirmStatus(workOrderId, localMediaId, status.wireValue, note)
            }
        }

        fun onChangeStatus(localMediaId: String) {
            editConfirmation(localMediaId) { polePhotoRepository.clearConfirmation(workOrderId, localMediaId) }
        }

        private fun editConfirmation(
            localMediaId: String,
            write: suspend () -> Unit,
        ) {
            val state = _uiState.value as? PoleListUiState.Success ?: return
            if (state.isCompleted || state.needsConfirmation.none { it.localMediaId == localMediaId }) return
            viewModelScope.launch {
                try {
                    write()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _aiComparisonFailed.tryEmit(Unit)
                }
            }
        }

        fun onWaiveLux(
            localMediaId: String,
            reason: String,
        ) {
            if (reason.trim().length !in 10..500) return
            val state = _uiState.value as? PoleListUiState.Success ?: return
            if (state.poles.none { it.localMediaId == localMediaId && it.lux?.isSyncFailed == true }) return
            viewModelScope.launch {
                try {
                    if (state.submissionStatus.canRequestReopen &&
                        !completionRepository.reopenFailedSurvey(workOrderId)
                    ) {
                        return@launch
                    }
                    luxReadingRepository.waive(localMediaId, reason)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _aiComparisonFailed.tryEmit(Unit)
                }
            }
        }

        fun onSkipPole(
            poleId: String,
            reason: String,
        ) {
            viewModelScope.launch { polePhotoRepository.skipPole(workOrderId, poleId, reason) }
        }

        // Saves the Field Engineer's correction locally only - sent later, in bulk, by
        // enqueuePendingReviews when "Hoan tat" is tapped (ticket batch-submit-review, 2026-11-10).
        fun onSubmitReview(
            serverPhotoId: String,
            finalCvState: String,
            reviewNote: String?,
        ) {
            val current = _aiResultState.value as? PolePhotoResultUiState.Success ?: return
            viewModelScope.launch {
                polePhotoRepository.saveDraftReview(serverPhotoId, finalCvState, reviewNote)
                _aiResultState.value = current.copy(draftFinalCvState = finalCvState, draftReviewNote = reviewNote)
            }
        }

        private data class PoleSyncInfo(
            val photoId: String,
            val serverPhotoId: String?,
            val status: String?,
            val hasPendingReview: Boolean,
            val hasPendingDecision: Boolean,
            val aiVerdict: PoleAiVerdict?,
            val isConfirmed: Boolean,
            val observation: Observation?,
            val filePath: String,
            val aiStatus: String?,
            val cvState: String?,
            val confidence: Double?,
            val mediaType: String,
            val fileCapturedAt: Instant?,
            val locationFromDevice: Boolean,
            val observedAfterAi: Boolean,
            val aiComparisonAcknowledged: Boolean,
            val chosenStatus: Observation?,
            val videoUrl: String?,
        )

        private fun load() {
            viewModelScope.launch {
                completionRepository.releaseReturnedCompletions(listOf(workOrderId))
                poleListRepository.poles(workOrderId).fold(
                    onSuccess = { result ->
                        val poles = result.poles
                        if (poles.isEmpty()) {
                            _uiState.value = PoleListUiState.Empty
                            return@launch
                        }
                        val infoByPoleFlow =
                            polePhotoRepository
                                .observePhotos(workOrderId)
                                .flatMapLatest { photos ->
                                    val latestByPole = photos.groupBy { it.poleId }.mapValues { it.value.first() }
                                    polePhotoRepository
                                        .observeUploadStatuses(latestByPole.values.map { it.photoId })
                                        .map { statuses ->
                                            latestByPole.mapValues { (_, photo) ->
                                                PoleSyncInfo(
                                                    photoId = photo.photoId,
                                                    serverPhotoId = photo.serverPhotoId,
                                                    status = statuses[photo.photoId],
                                                    hasPendingReview = photo.draftFinalCvState != null,
                                                    isConfirmed =
                                                        isConclusive(photo.draftFinalCvState ?: photo.finalCvState),
                                                    hasPendingDecision =
                                                        photo.reviewedBy != null && photo.decision == null,
                                                    // A labelled photo keeps the AI out of
                                                    // sight until the end-of-route check.
                                                    aiVerdict =
                                                        if (photo.engineerObservation != null) {
                                                            null
                                                        } else {
                                                            poleAiVerdict(
                                                                photo.aiStatus,
                                                                photo.cvState,
                                                                photo.finalCvState,
                                                                photo.draftFinalCvState,
                                                            )
                                                        },
                                                    observation = Observation.fromWire(photo.engineerObservation),
                                                    filePath = photo.filePath,
                                                    aiStatus = photo.aiStatus,
                                                    cvState = photo.cvState,
                                                    confidence = photo.confidence,
                                                    mediaType = photo.mediaType,
                                                    fileCapturedAt = photo.fileCapturedAt,
                                                    locationFromDevice = photo.locationFromDevice,
                                                    observedAfterAi = photo.observedAfterAi,
                                                    aiComparisonAcknowledged = photo.aiComparisonAcknowledged,
                                                    chosenStatus =
                                                        Observation.fromWire(
                                                            photo.draftFinalCvState ?: photo.finalCvState,
                                                        ),
                                                    videoUrl = photo.videoUrl,
                                                )
                                            }
                                        }
                                }
                        combine(
                            infoByPoleFlow,
                            completionRepository.observeCompletion(workOrderId),
                            luxReadingRepository.observeReadings(workOrderId),
                            polePhotoRepository.observeSkips(workOrderId),
                        ) { infoByPole, completion, luxReadings, skips ->
                            val skipReasonByPole = skips.associate { it.poleId to it.reason }
                            PoleListUiState.Success(
                                poles =
                                    poles.map { pole ->
                                        val info = infoByPole[pole.poleId]
                                        val syncStatus = info?.effectiveSyncStatus()
                                        PoleListRowState(
                                            poleId = pole.poleId,
                                            position = pole.position,
                                            identification = pole,
                                            fixtureStatus = pole.fixtureStatus,
                                            serverPhotoId = info?.serverPhotoId,
                                            syncStatus = syncStatus,
                                            hasPendingReview = info?.hasPendingReview ?: false,
                                            hasPendingDecision = info?.hasPendingDecision ?: false,
                                            aiVerdict = info?.aiVerdict,
                                            isConfirmed = info?.isConfirmed == true && syncStatus == SyncStatus.DONE,
                                            lux =
                                                info?.let { luxReadings.latestForPhoto(it.photoId) }?.let { reading ->
                                                    PoleLuxInfo(
                                                        reading.luxValue,
                                                        reading.syncStatus == null ||
                                                            reading.syncStatus in setOf("failed", "conflict"),
                                                        waiverReason = reading.waiverReason,
                                                    )
                                                },
                                            observation = info?.observation,
                                            skipReason = skipReasonByPole[pole.poleId],
                                            filePath = info?.filePath,
                                            aiStatus = info?.aiStatus,
                                            cvState = info?.cvState,
                                            confidence = info?.confidence,
                                            mediaType = info?.mediaType ?: "photo",
                                            fileCapturedAt = info?.fileCapturedAt,
                                            locationFromDevice = info?.locationFromDevice ?: false,
                                            observedAfterAi = info?.observedAfterAi ?: false,
                                            localMediaId = info?.photoId,
                                            isAiComparisonAcknowledged = info?.aiComparisonAcknowledged == true,
                                            chosenStatus = info?.chosenStatus,
                                            videoUrl = info?.videoUrl,
                                            remoteFrameUrl =
                                                info?.serverPhotoId?.let {
                                                    "/api/v1/work-orders/$workOrderId/pole-photos/$it/thumbnail"
                                                        .toAbsoluteMediaUrl()
                                                },
                                        )
                                    },
                                isStale = result.isStale,
                                submissionStatus = SurveySubmissionStatus.fromStorage(completion?.submitStatus),
                            )
                        }
                            .catch { e -> _uiState.value = PoleListUiState.Error(e.message ?: "Lỗi", e is IOException) }
                            .collect { _uiState.value = it }
                    },
                    onFailure = { e ->
                        _uiState.value =
                            PoleListUiState.Error(
                                message = e.message ?: "Không tải được danh sách cột",
                                isNetworkError = e is IOException,
                            )
                    },
                )
            }
        }

        private fun PoleSyncInfo.effectiveSyncStatus(): SyncStatus =
            when (status) {
                null, "done" -> if (serverPhotoId == null) SyncStatus.FAILED else SyncStatus.DONE
                "syncing" -> SyncStatus.SYNCING
                "failed" -> SyncStatus.FAILED
                "conflict" -> SyncStatus.CONFLICT
                else -> SyncStatus.QUEUED_ONLINE
            }

        companion object {
            const val WORK_ORDER_ID_ARG = "workOrderId"
        }
    }
