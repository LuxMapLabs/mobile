package com.luxmap.feature.workorder.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luxmap.feature.workorder.data.FeederRepair
import com.luxmap.feature.workorder.data.FeederRepairOutcome
import com.luxmap.feature.workorder.data.FeederRepairRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class FeederRepairAction { START, FINISH }

data class FeederChoice(
    val action: FeederRepairAction,
    val feederIds: List<String>,
)

data class FeederRepairUiState(
    val repairs: List<FeederRepair> = emptyList(),
    val options: List<String> = emptyList(),
    val isSending: Boolean = false,
    val choice: FeederChoice? = null,
    val error: String? = null,
) {
    val otherFeeders: List<String>
        get() = options - repairs.map { it.feederId }.toSet()
}

@HiltViewModel
class FeederRepairViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val repository: FeederRepairRepository,
    ) : ViewModel() {
        private val workOrderId: String =
            checkNotNull(savedStateHandle[WorkOrderDetailViewModel.WORK_ORDER_ID_ARG])

        private val _uiState = MutableStateFlow(FeederRepairUiState())
        val uiState: StateFlow<FeederRepairUiState> = _uiState.asStateFlow()

        init {
            viewModelScope.launch { refresh() }
        }

        fun start(feederId: String? = null) = send(FeederRepairAction.START, feederId)

        fun finish(feederId: String) = send(FeederRepairAction.FINISH, feederId)

        fun startAnother() {
            val others = _uiState.value.otherFeeders
            if (_uiState.value.isSending || others.isEmpty()) return
            _uiState.update { it.copy(choice = FeederChoice(FeederRepairAction.START, others), error = null) }
        }

        fun onFeederChosen(feederId: String) {
            val choice = _uiState.value.choice ?: return
            if (feederId in choice.feederIds) send(choice.action, feederId)
        }

        fun dismissChoice() = _uiState.update { it.copy(choice = null) }

        fun onOrderNoLongerRepairable() {
            viewModelScope.launch {
                repository.forgetOpen(workOrderId)
                refresh()
            }
        }

        private fun send(
            action: FeederRepairAction,
            feederId: String?,
        ) {
            if (_uiState.value.isSending) return
            _uiState.update { it.copy(isSending = true, choice = null, error = null) }
            viewModelScope.launch {
                val outcome =
                    when (action) {
                        FeederRepairAction.START -> repository.start(workOrderId, feederId)
                        FeederRepairAction.FINISH -> repository.finish(workOrderId, feederId)
                    }
                refresh()
                _uiState.update {
                    it.copy(
                        isSending = false,
                        choice =
                            (outcome as? FeederRepairOutcome.SelectFeeder)
                                ?.let { select -> FeederChoice(action, select.feederIds) },
                        error = (outcome as? FeederRepairOutcome.Failed)?.error?.message(),
                    )
                }
            }
        }

        private suspend fun refresh() {
            val repairs = repository.known(workOrderId)
            val options = repository.options(workOrderId)
            _uiState.update { it.copy(repairs = repairs, options = options) }
        }
    }
