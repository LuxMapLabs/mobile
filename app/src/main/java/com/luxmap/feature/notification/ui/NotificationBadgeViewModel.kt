package com.luxmap.feature.notification.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luxmap.feature.notification.data.NotificationBadge
import com.luxmap.feature.notification.data.NotificationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

// Hoisted once in NavGraph.kt (same ViewModelStoreOwner trick as SessionViewModel) so the badge
// count survives tab switches. Does not own a polling loop itself - NavGraph.kt's own
// LaunchedEffect calls refresh() on a timer gated by the Activity's own Lifecycle, keeping this
// class free of any Android Lifecycle/Compose dependency and easy to unit test.
@HiltViewModel
class NotificationBadgeViewModel
    @Inject
    constructor(
        private val repository: NotificationRepository,
    ) : ViewModel() {
        private val _badge = MutableStateFlow(NotificationBadge())
        val badge: StateFlow<NotificationBadge> = _badge.asStateFlow()

        private var refreshJob: Job? = null

        fun refresh(includeLatest: Boolean = false) {
            refreshJob?.cancel()
            refreshJob =
                viewModelScope.launch {
                    repository.badge(includeLatest).onSuccess { result ->
                        _badge.value =
                            if (includeLatest) result else _badge.value.copy(unreadCount = result.unreadCount)
                    }
                }
        }

        // Called when the session ends (NavGraph.kt) - this ViewModel is Activity-scoped and
        // survives login/logout, so without this a signed-out-then-back-in-as-someone-else user
        // would see the PREVIOUS account's unread count until the next poll tick.
        fun reset() {
            refreshJob?.cancel()
            _badge.value = NotificationBadge()
        }
    }
