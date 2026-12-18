package com.luxmap.feature.notification.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luxmap.feature.notification.data.NotificationItem
import com.luxmap.feature.notification.data.NotificationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

sealed interface NotificationNavigationEvent {
    data class OpenWorkOrderDetail(val workOrderId: String) : NotificationNavigationEvent
}

@HiltViewModel
class NotificationListViewModel
    @Inject
    constructor(
        private val repository: NotificationRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<NotificationListUiState>(NotificationListUiState.Loading)
        val uiState: StateFlow<NotificationListUiState> = _uiState.asStateFlow()

        private val _isRefreshing = MutableStateFlow(false)
        val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

        private val _navigate = MutableSharedFlow<NotificationNavigationEvent>(extraBufferCapacity = 1)
        val navigate: SharedFlow<NotificationNavigationEvent> = _navigate.asSharedFlow()

        init {
            load()
        }

        fun onItemClick(row: NotificationListRowState) {
            onMarkRead(row.notificationId)
            val workOrderId = notificationNavigationTarget(row) ?: return
            _navigate.tryEmit(NotificationNavigationEvent.OpenWorkOrderDetail(workOrderId))
        }

        fun onRetry() {
            _uiState.value = NotificationListUiState.Loading
            load()
        }

        fun onRefresh() {
            _isRefreshing.value = true
            load(keepExistingOnError = true)
        }

        fun onMarkRead(notificationId: String) {
            flipRead { it.notificationId == notificationId }
            viewModelScope.launch { repository.markRead(notificationId) }
        }

        fun onMarkAllRead() {
            flipRead { true }
            viewModelScope.launch { repository.markAllRead() }
        }

        fun onFilterSelected(filter: NotificationFilter) {
            val current = _uiState.value
            if (current is NotificationListUiState.Success) {
                _uiState.value = current.copy(filter = filter)
            }
        }

        // Optimistic UI (CLAUDE.md offline-first spirit): flips the row(s) immediately instead of
        // waiting for the 204 - the mark-read calls above are fire-and-forget, matching the
        // idempotent, side-effect-only nature of those two endpoints.
        private fun flipRead(matches: (NotificationListRowState) -> Boolean) {
            val current = _uiState.value
            if (current is NotificationListUiState.Success) {
                val flipped = current.items.count { !it.isRead && matches(it) }
                val markAll = current.items.all(matches)
                _uiState.value =
                    current.copy(
                        items = current.items.map { if (matches(it)) it.copy(isRead = true) else it },
                        unreadCount = if (markAll) 0 else (current.unreadCount - flipped).coerceAtLeast(0),
                    )
            }
        }

        private fun load(keepExistingOnError: Boolean = false) {
            viewModelScope.launch {
                try {
                    val previousFilter =
                        (_uiState.value as? NotificationListUiState.Success)?.filter ?: NotificationFilter.ALL
                    repository.list().fold(
                        onSuccess = { page ->
                            _uiState.value =
                                if (page.items.isEmpty()) {
                                    NotificationListUiState.Empty
                                } else {
                                    NotificationListUiState.Success(
                                        page.items.map { it.toRowState() },
                                        total = page.total,
                                        unreadCount = page.unreadCount,
                                        filter = previousFilter,
                                    )
                                }
                        },
                        onFailure = { e ->
                            if (keepExistingOnError && _uiState.value is NotificationListUiState.Success) {
                                return@fold
                            }
                            _uiState.value =
                                NotificationListUiState.Error(
                                    message = e.message ?: "Không tải được danh sách thông báo",
                                    isNetworkError = e is IOException,
                                )
                        },
                    )
                } finally {
                    _isRefreshing.value = false
                }
            }
        }

        private fun NotificationItem.toRowState() =
            NotificationListRowState(
                notificationId,
                type,
                title,
                body,
                entityType,
                entityId,
                createdAt,
                isRead = readAt != null,
            )
    }
