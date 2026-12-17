package com.luxmap.feature.home.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.LocalDate

// Nav-graph entry point (F02/FM-16) — nối HomeViewModel, đưa HomeScreen thành stateless để dễ
// lái bằng dữ liệu cố định.
@Composable
fun HomeRoute(
    onOpenWorkOrder: (workOrderId: String, taskKind: String) -> Unit,
    unreadNotificationCount: Int,
    latestNotificationId: String?,
    onOpenNotifications: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var today by remember { mutableStateOf(LocalDate.now()) }

    // Home's own ViewModel survives navigating into another screen (work order detail, survey...)
    // and back - its data would otherwise go stale after an action there changes a work order's
    // status (e.g. the engineer submits, or a manager verifies/returns it from the web). Refetch
    // every time this screen's back stack entry becomes the visible one again, not just on first
    // load - but skip the very first ON_RESUME, since init{} already covers that one and retrying
    // too would just flash the loading state right after it.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    today = LocalDate.now()
                    viewModel.onResume()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var previousNotificationId by remember { mutableStateOf(latestNotificationId) }
    LaunchedEffect(latestNotificationId) {
        if (latestNotificationId != null && latestNotificationId != previousNotificationId) {
            viewModel.onNotificationsChanged()
        }
        previousNotificationId = latestNotificationId
    }
    ScheduleScreen(
        uiState = uiState,
        onOpenWorkOrder = onOpenWorkOrder,
        onRetry = viewModel::retry,
        unreadNotificationCount = unreadNotificationCount,
        onOpenNotifications = onOpenNotifications,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
        isRefreshing = isRefreshing,
        onPullRefresh = viewModel::onPullRefresh,
        today = today,
    )
}
