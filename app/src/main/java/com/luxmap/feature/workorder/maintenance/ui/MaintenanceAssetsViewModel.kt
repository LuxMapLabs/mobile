package com.luxmap.feature.workorder.maintenance.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAsset
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAssetRepository
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAssetsResult
import com.luxmap.feature.workorder.ui.detail.WorkOrderDetailViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

sealed interface MaintenanceAssetsUiState {
    data object Loading : MaintenanceAssetsUiState

    data class Success(
        val assets: List<MaintenanceAsset>,
        val isStale: Boolean = false,
        val fetchedAt: Instant? = null,
    ) : MaintenanceAssetsUiState

    data object Empty : MaintenanceAssetsUiState

    data class Error(val isNetworkError: Boolean) : MaintenanceAssetsUiState
}

@HiltViewModel
class MaintenanceAssetsViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: MaintenanceAssetRepository,
    ) : ViewModel() {
        private val workOrderId: String =
            checkNotNull(savedStateHandle[WorkOrderDetailViewModel.WORK_ORDER_ID_ARG])

        private val _uiState = MutableStateFlow<MaintenanceAssetsUiState>(MaintenanceAssetsUiState.Loading)
        val uiState: StateFlow<MaintenanceAssetsUiState> = _uiState.asStateFlow()

        private var loadJob: Job? = null
        private var started = false

        fun start() {
            if (started) return
            started = true
            refresh()
        }

        fun refresh() {
            if (!started || loadJob?.isActive == true) return
            if (_uiState.value !is MaintenanceAssetsUiState.Success) {
                _uiState.value = MaintenanceAssetsUiState.Loading
            }
            loadJob =
                viewModelScope.launch {
                    _uiState.value =
                        when (val result = repository.load(workOrderId)) {
                            is MaintenanceAssetsResult.Loaded ->
                                if (result.assets.isEmpty()) {
                                    MaintenanceAssetsUiState.Empty
                                } else {
                                    MaintenanceAssetsUiState.Success(result.assets, result.isStale, result.fetchedAt)
                                }
                            is MaintenanceAssetsResult.Unavailable ->
                                MaintenanceAssetsUiState.Error(result.isNetworkError)
                        }
                }
        }
    }
