package com.luxmap.feature.map.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luxmap.core.network.ConnectivityObserver
import com.luxmap.core.theme.AssetCondition
import com.luxmap.feature.map.data.GisMapDataset
import com.luxmap.feature.map.data.MapRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class MapViewModel
    @Inject
    constructor(
        private val repository: MapRepository,
        connectivityObserver: ConnectivityObserver,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<MapUiState>(MapUiState.Loading)
        val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

        private var loadJob: Job? = null

        // Offline basemap banner (F12/FM-38) — starts true (assume online) so the banner doesn't
        // flash on screen before the first connectivity callback fires. Pole/route data comes
        // from `repository` above regardless of this, so it keeps rendering while offline.
        val isOnline: StateFlow<Boolean> =
            connectivityObserver.isOnline.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), true)

        // Status filter (FM-36: "Hiển thị trạng thái cột") — the set of statuses currently shown
        // on the map. Defaults to all 4 so every status chip starts selected and every pole is
        // visible; unchecking a chip removes that status from the set and hides its markers. Read
        // by the "Hiển thị trên bản đồ" bottom sheet and by the KPI "cần xử lý" chip.
        private val _statusFilter = MutableStateFlow(AssetCondition.entries.toSet())
        val statusFilter: StateFlow<Set<AssetCondition>> = _statusFilter.asStateFlow()

        init {
            load()
        }

        fun retry() {
            load()
        }

        private fun load() {
            loadJob?.cancel()
            _uiState.value = MapUiState.Loading
            loadJob =
                viewModelScope.launch {
                    repository
                        .observeGisMapDataset()
                        .combine(_statusFilter) { dataset, filter -> dataset to filter }
                        .catch { e ->
                            _uiState.value =
                                MapUiState.Error(
                                    message = e.message ?: "Không tải được dữ liệu bản đồ",
                                    isNetworkError = e is IOException,
                                )
                        }.collect { (dataset, filter) ->
                            refreshSelectedCabinet(dataset)
                            _uiState.value =
                                if (dataset.poles.isEmpty() &&
                                    dataset.segments.isEmpty() &&
                                    dataset.cabinets.isEmpty() &&
                                    dataset.communes.isEmpty()
                                ) {
                                    MapUiState.Empty
                                } else {
                                    MapUiState.Success(
                                        dataset = dataset,
                                        filteredDataset = dataset.filterByStatus(filter),
                                    )
                                }
                        }
                }
        }

        fun setStatusFilter(filter: Set<AssetCondition>) {
            _statusFilter.value = filter
        }

        // Search (FM-36) — matches against the full dataset (see MapSearchResults) so a hidden,
        // filtered-out pole/route can still be found and jumped to.
        private val _searchQuery = MutableStateFlow("")
        val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

        val searchResults: StateFlow<MapSearchResults> =
            combine(uiState, _searchQuery) { state, query ->
                val dataset = (state as? MapUiState.Success)?.dataset
                if (dataset == null || query.isBlank()) {
                    MapSearchResults()
                } else {
                    dataset.matching(query)
                }
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                MapSearchResults(),
            )

        fun setSearchQuery(query: String) {
            _searchQuery.value = query
        }

        private val _cabinetSelection = MutableStateFlow<CabinetSelection?>(null)
        val cabinetSelection: StateFlow<CabinetSelection?> = _cabinetSelection.asStateFlow()

        private var topologyJob: Job? = null

        fun selectCabinet(cabinetId: String) {
            val cabinet =
                (_uiState.value as? MapUiState.Success)?.dataset?.cabinets?.firstOrNull { it.cabinetId == cabinetId }
                    ?: return
            topologyJob?.cancel()
            _cabinetSelection.value = CabinetSelection(cabinet, TopologyState.Loading)
            topologyJob =
                viewModelScope.launch {
                    val topology =
                        try {
                            TopologyState.Loaded(repository.cabinetTopology(cabinetId))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            TopologyState.Error(e.topologyErrorText())
                        }
                    val current = _cabinetSelection.value?.cabinet?.takeIf { it.cabinetId == cabinet.cabinetId }
                    _cabinetSelection.value = CabinetSelection(current ?: cabinet, topology)
                }
        }

        private fun refreshSelectedCabinet(dataset: GisMapDataset) {
            val selection = _cabinetSelection.value ?: return
            val latest = dataset.cabinets.firstOrNull { it.cabinetId == selection.cabinet.cabinetId } ?: return
            if (latest != selection.cabinet) _cabinetSelection.value = selection.copy(cabinet = latest)
        }

        fun clearCabinet() {
            topologyJob?.cancel()
            _cabinetSelection.value = null
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }

// One search box covers both pole and route (FM-36 — dropped the old per-type tab): always
// compute both matches, poles and segments are not mutually exclusive results. Display order
// (poles before segments) is handled by MapSearchResultsList, not here.
private fun GisMapDataset.matching(query: String): MapSearchResults =
    MapSearchResults(
        poles = poles.filter { it.displayCode.contains(query, ignoreCase = true) },
        segments =
            segments.filter {
                it.name.contains(query, ignoreCase = true) || it.displayCode.contains(query, ignoreCase = true)
            },
        cabinets =
            cabinets.filter {
                it.name.contains(query, ignoreCase = true) || it.displayCode.contains(query, ignoreCase = true)
            },
    )

// No "empty means show all" special case needed: the caller always starts from the full status
// set (see _statusFilter above), so an empty filter here legitimately means every status chip got
// unchecked and every marker should hide.
private fun GisMapDataset.filterByStatus(filter: Set<AssetCondition>): GisMapDataset =
    copy(poles = poles.filter { it.fixtureStatus in filter })
