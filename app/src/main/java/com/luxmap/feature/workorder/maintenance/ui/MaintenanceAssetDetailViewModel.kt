package com.luxmap.feature.workorder.maintenance.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAsset
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAssetRepository
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAssetsResult
import com.luxmap.feature.workorder.maintenance.data.MaintenanceHistoryResult
import com.luxmap.feature.workorder.maintenance.data.MaintenanceRecord
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

sealed interface MaintenanceAssetInfoUiState {
    data object Loading : MaintenanceAssetInfoUiState

    data class Success(
        val asset: MaintenanceAsset,
        val isStale: Boolean = false,
        val fetchedAt: Instant? = null,
    ) : MaintenanceAssetInfoUiState

    data object Empty : MaintenanceAssetInfoUiState

    data class Error(val isNetworkError: Boolean) : MaintenanceAssetInfoUiState
}

sealed interface MaintenanceHistoryUiState {
    data object Loading : MaintenanceHistoryUiState

    data class Success(
        val records: List<MaintenanceRecord>,
        val isStale: Boolean = false,
        val fetchedAt: Instant? = null,
    ) : MaintenanceHistoryUiState

    data object Empty : MaintenanceHistoryUiState

    data class Error(val isNetworkError: Boolean) : MaintenanceHistoryUiState
}

@HiltViewModel
class MaintenanceAssetDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: MaintenanceAssetRepository,
    ) : ViewModel() {
        private val workOrderId: String = checkNotNull(savedStateHandle[WORK_ORDER_ID_ARG])
        val assetKind: String = checkNotNull(savedStateHandle[ASSET_KIND_ARG])
        val assetId: String = checkNotNull(savedStateHandle[ASSET_ID_ARG])

        private val _info = MutableStateFlow<MaintenanceAssetInfoUiState>(MaintenanceAssetInfoUiState.Loading)
        val info: StateFlow<MaintenanceAssetInfoUiState> = _info.asStateFlow()

        private val _history = MutableStateFlow<MaintenanceHistoryUiState>(MaintenanceHistoryUiState.Loading)
        val history: StateFlow<MaintenanceHistoryUiState> = _history.asStateFlow()

        private var infoJob: Job? = null
        private var historyJob: Job? = null

        init {
            retryInfo()
            retryHistory()
        }

        fun retryInfo() {
            if (infoJob?.isActive == true) return
            _info.value = MaintenanceAssetInfoUiState.Loading
            infoJob =
                viewModelScope.launch {
                    _info.value =
                        when (val result = repository.load(workOrderId)) {
                            is MaintenanceAssetsResult.Loaded ->
                                result.assets.firstOrNull { it.assetId == assetId }
                                    ?.let { MaintenanceAssetInfoUiState.Success(it, result.isStale, result.fetchedAt) }
                                    ?: MaintenanceAssetInfoUiState.Empty
                            is MaintenanceAssetsResult.Unavailable ->
                                MaintenanceAssetInfoUiState.Error(result.isNetworkError)
                        }
                }
        }

        fun retryHistory() {
            if (historyJob?.isActive == true) return
            _history.value = MaintenanceHistoryUiState.Loading
            historyJob =
                viewModelScope.launch {
                    _history.value =
                        when (val result = repository.history(assetKind, assetId)) {
                            is MaintenanceHistoryResult.Loaded ->
                                if (result.records.isEmpty()) {
                                    MaintenanceHistoryUiState.Empty
                                } else {
                                    MaintenanceHistoryUiState.Success(result.records, result.isStale, result.fetchedAt)
                                }
                            is MaintenanceHistoryResult.Unavailable ->
                                MaintenanceHistoryUiState.Error(result.isNetworkError)
                        }
                }
        }

        companion object {
            const val WORK_ORDER_ID_ARG = "workOrderId"
            const val ASSET_KIND_ARG = "assetKind"
            const val ASSET_ID_ARG = "assetId"
        }
    }
