package com.luxmap.feature.home.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luxmap.core.network.ConnectivityObserver
import com.luxmap.feature.auth.data.AuthRepository
import com.luxmap.feature.history.data.HistoryRepository
import com.luxmap.feature.history.data.HistoryResult
import com.luxmap.feature.home.data.HomeData
import com.luxmap.feature.home.data.HomeRepository
import com.luxmap.feature.home.ui.schedule.buildSchedule
import com.luxmap.feature.home.ui.schedule.toScheduleItem
import com.luxmap.feature.notification.data.NotificationHead
import com.luxmap.feature.workorder.data.CompletionSyncState
import com.luxmap.feature.workorder.data.WorkOrderCompletionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        private val repository: HomeRepository,
        private val historyRepository: HistoryRepository,
        private val completionRepository: WorkOrderCompletionRepository,
        authRepository: AuthRepository,
        connectivityObserver: ConnectivityObserver,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
        val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

        // Reuse the profile returned by Home's existing /auth/me request, even when tasks are empty.
        private val _fullName = MutableStateFlow<String?>(null)
        val fullName: StateFlow<String?> = _fullName.asStateFlow()
        val username: StateFlow<String?> =
            authRepository.observeUsername().stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                null,
            )

        private val refresh = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        private val _isRefreshing = MutableStateFlow(false)
        val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

        private var loadJob: Job? = null
        private var lastHistory: HistoryResult? = null
        private var hasResumed = false
        private var notificationHead: NotificationHead? = null

        init {
            load()
            // Coming back into coverage reloads a failed or offline Home on its own, instead of
            // waiting for the engineer to find the "Thử lại" button.
            viewModelScope.launch {
                connectivityObserver.isOnline.distinctUntilChanged().drop(1).filter { it }.collect {
                    val state = _uiState.value
                    if (state is HomeUiState.Error || (state is HomeUiState.Success && state.isStale)) load()
                }
            }
            // A report that leaves the waiting list has reached the server, so the order is no longer to do.
            viewModelScope.launch {
                var waiting = emptySet<String>()
                completionRepository.observeCompletionSyncStates().collect { states ->
                    if ((waiting - states.keys).isNotEmpty()) refresh.tryEmit(Unit)
                    waiting = states.keys
                }
            }
        }

        fun retry() {
            load()
        }

        fun onPullRefresh() {
            viewModelScope.launch { completionRepository.syncNow() }
            if (_uiState.value !is HomeUiState.Success) return load()
            if (_isRefreshing.value) return
            _isRefreshing.value = true
            refresh.tryEmit(Unit)
        }

        fun onResume() {
            if (hasResumed) load()
            hasResumed = true
        }

        fun onNotificationHead(latest: NotificationHead) {
            val previous = notificationHead
            notificationHead = latest
            if (previous != null && latest.id != null && latest != previous) {
                refresh.tryEmit(Unit)
            }
        }

        private fun load() {
            loadJob?.cancel()
            if (_uiState.value !is HomeUiState.Success) _uiState.value = HomeUiState.Loading
            loadJob =
                viewModelScope.launch {
                    combine(
                        sources(),
                        completionRepository.observeCompletionSyncStates(),
                    ) { (data, closed), syncStates -> Triple(data, closed, syncStates) }
                        .catch { e ->
                            if (_uiState.value is HomeUiState.Success) return@catch
                            _uiState.value =
                                HomeUiState.Error(
                                    message = e.message ?: "Không tải được dữ liệu",
                                    isNetworkError = e is IOException,
                                )
                        }.collect { (data, closed, syncStates) ->
                            _fullName.value = data.fullName
                            val history =
                                when (closed) {
                                    ClosedOrders.Pending -> lastHistory
                                    is ClosedOrders.Loaded -> closed.result.also { lastHistory = it }
                                }
                            successOrEmpty(data, history, closed == ClosedOrders.Pending, syncStates)
                                ?.let { _uiState.value = it }
                        }
                }
        }

        private fun successOrEmpty(
            data: HomeData,
            history: HistoryResult?,
            historyPending: Boolean,
            syncStates: Map<String, CompletionSyncState>,
        ): HomeUiState? {
            val schedule =
                buildSchedule(
                    open = data.clusters.flatMap { it.items }.map { it.toScheduleItem() },
                    closed = history?.items.orEmpty().map { it.toScheduleItem() },
                    today = LocalDate.now(),
                )
            if (schedule.isEmpty) return if (historyPending) null else HomeUiState.Empty
            val historyIsStale = history?.isStale == true
            return HomeUiState.Success(
                data = data,
                schedule = schedule,
                isStale = data.cachedAt != null || historyIsStale,
                lastSyncedAt =
                    listOfNotNull(data.cachedAt, history?.syncedAt?.takeIf { historyIsStale }).minOrNull()
                        ?: Instant.now(),
                completionSyncStates = syncStates,
            )
        }

        private fun sources(): Flow<Pair<HomeData, ClosedOrders>> =
            refresh.map { true }.onStart { emit(false) }.flatMapLatest { isRefresh ->
                val both = combine(repository.observeHomeData(), closedOrders()) { data, closed -> data to closed }
                if (isRefresh) {
                    both.catch { if (it !is Exception) throw it }.onCompletion { _isRefreshing.value = false }
                } else {
                    both
                }
            }

        private fun closedOrders(): Flow<ClosedOrders> =
            channelFlow {
                val grace =
                    launch {
                        delay(HISTORY_GRACE_MS)
                        send(ClosedOrders.Pending)
                    }
                historyRepository
                    .observeHistory()
                    .map<HistoryResult, ClosedOrders> { ClosedOrders.Loaded(it) }
                    .catch { e ->
                        if (e is CancellationException) throw e
                        emit(ClosedOrders.Loaded(null))
                    }.collect {
                        grace.cancel()
                        send(it)
                    }
            }

        private sealed interface ClosedOrders {
            data object Pending : ClosedOrders

            data class Loaded(val result: HistoryResult?) : ClosedOrders
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val HISTORY_GRACE_MS = 300L
        }
    }
