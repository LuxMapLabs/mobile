package com.luxmap.feature.home.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.luxmap.core.common.DateFormatUtils
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.WorkOrderTaskKind
import com.luxmap.core.theme.icon
import com.luxmap.core.theme.label
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxEmptyState
import com.luxmap.core.ui.components.LuxErrorKind
import com.luxmap.core.ui.components.LuxErrorState
import com.luxmap.core.ui.components.LuxLoadingRegion
import com.luxmap.core.ui.components.LuxSegment
import com.luxmap.core.ui.components.LuxSegmented
import com.luxmap.core.ui.components.LuxSkeleton
import com.luxmap.core.ui.components.LuxSnackbarHost
import com.luxmap.core.ui.components.LuxStatTile
import com.luxmap.core.ui.components.LuxTabHero
import com.luxmap.feature.home.data.HomeData
import com.luxmap.feature.workorder.data.CompletionSyncState
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// Nav-graph entry point (F02/FM-16) — nối HomeViewModel, đưa HomeScreen thành stateless để dễ
// lái bằng dữ liệu cố định.
@Composable
fun HomeRoute(
    onOpenWorkOrder: (workOrderId: String) -> Unit,
    unreadNotificationCount: Int,
    onOpenNotifications: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val username by viewModel.username.collectAsState()
    val fullName by viewModel.fullName.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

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
                    viewModel.onResume()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    HomeScreen(
        uiState = uiState,
        username = username,
        fullName = fullName,
        onOpenWorkOrder = onOpenWorkOrder,
        onRetry = viewModel::retry,
        unreadNotificationCount = unreadNotificationCount,
        onOpenNotifications = onOpenNotifications,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
        isRefreshing = isRefreshing,
        onPullRefresh = viewModel::onPullRefresh,
    )
}

internal const val HOME_PULL_REFRESH_TAG = "home_pull_refresh"

private val VI = Locale.forLanguageTag("vi")

internal fun homeGreeting(
    username: String?,
    today: LocalDate,
    fullName: String? = null,
): String {
    val date = today.format(DateTimeFormatter.ofPattern("EEEE, dd/MM/yyyy", VI)).replaceFirstChar { it.titlecase(VI) }
    val name = fullName?.takeIf { it.isNotBlank() } ?: username?.takeIf { it.isNotBlank() }
    return if (name != null) "Xin chào, $name\n$date" else "Xin chào\n$date"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    username: String?,
    onOpenWorkOrder: (workOrderId: String) -> Unit,
    onRetry: () -> Unit,
    unreadNotificationCount: Int,
    onOpenNotifications: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    fullName: String? = null,
    isRefreshing: Boolean = false,
    onPullRefresh: () -> Unit = {},
) {
    val today = remember { LocalDate.now() }
    var selectedTab by rememberSaveable { mutableStateOf<HomeTaskTab?>(null) }
    val resolvedTab = initialHomeTab(uiState, selectedTab)
    val summary =
        remember(uiState, today) {
            (uiState as? HomeUiState.Success)?.data?.visibleTasks()?.homeSummary(today)
        }
    LaunchedEffect(resolvedTab) {
        if (selectedTab == null) selectedTab = resolvedTab
    }
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LuxTabHero(
                title = "Việc hôm nay",
                subtitle = homeGreeting(username, today, fullName),
                unreadNotificationCount = unreadNotificationCount,
                onNotificationsClick = onOpenNotifications,
            ) {
                if (summary != null) HomeSummaryTiles(summary = summary)
            }
        },
        snackbarHost = { LuxSnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { contentPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
            when (uiState) {
                is HomeUiState.Loading -> HomeLoading()
                is HomeUiState.Success ->
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = onPullRefresh,
                        modifier = Modifier.fillMaxSize().testTag(HOME_PULL_REFRESH_TAG),
                    ) {
                        HomeContent(
                            data = uiState.data,
                            selectedTab = resolvedTab ?: HomeTaskTab.REPAIR,
                            onSelectTab = { selectedTab = it },
                            isStale = uiState.isStale,
                            lastSyncedAt = uiState.lastSyncedAt,
                            completionSyncStates = uiState.completionSyncStates,
                            onOpenWorkOrder = onOpenWorkOrder,
                        )
                    }
                is HomeUiState.Empty -> HomeEmpty(onRetry = onRetry)
                is HomeUiState.Error -> HomeError(isNetworkError = uiState.isNetworkError, onRetry = onRetry)
            }
        }
    }
}

@Composable
private fun HomeContent(
    data: HomeData,
    selectedTab: HomeTaskTab,
    onSelectTab: (HomeTaskTab) -> Unit,
    isStale: Boolean,
    lastSyncedAt: Instant?,
    completionSyncStates: Map<String, CompletionSyncState>,
    onOpenWorkOrder: (workOrderId: String) -> Unit,
) {
    val today = remember { LocalDate.now() }
    val tasks = remember(data) { data.visibleTasks() }
    val tabs = remember(tasks) { tasks.availableTabs() }
    val currentTab = selectedTab.takeIf { it in tabs } ?: HomeTaskTab.REPAIR
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            LuxSegmented(
                segments = tabs.map { LuxSegment(it, "${it.label} (${tasks.countFor(it)})") },
                selected = currentTab,
                onSelect = onSelectTab,
                branded = true,
            )
        }
        val visibleItems = remember(tasks, currentTab, today) { tasks.sortedFor(currentTab, today) }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Spacing.lg, top = Spacing.xs, end = Spacing.lg, bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (isStale) {
                item {
                    LuxBanner(
                        message = "Đang xem dữ liệu đã lưu, cập nhật lúc ${DateFormatUtils.formatInstant(
                            lastSyncedAt,
                        )}",
                        tone = LuxBannerTone.INFO,
                    )
                }
            }
            if (visibleItems.isEmpty()) {
                item { TabEmptyState(tab = currentTab) }
            } else {
                items(visibleItems, key = { it.workOrderId }) { item ->
                    HomeTaskCard(
                        item = item,
                        syncState = completionSyncStates[item.workOrderId],
                        today = today,
                        onClick = { onOpenWorkOrder(item.workOrderId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeSummaryTiles(summary: HomeSummary) {
    val overdueColor =
        if (summary.overdue > 0) LuxTheme.colors.dueOverdue else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        LuxStatTile(label = "Tổng", value = summary.total, modifier = Modifier.weight(1f).fillMaxHeight())
        LuxStatTile(
            label = "Quá hạn",
            value = summary.overdue,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            valueColor = overdueColor,
        )
        LuxStatTile(label = "Đang làm", value = summary.inProgress, modifier = Modifier.weight(1f).fillMaxHeight())
    }
}

@Composable
private fun TabEmptyState(tab: HomeTaskTab) {
    when (tab) {
        HomeTaskTab.INSPECTION ->
            LuxEmptyState(
                title = "Không có nhiệm vụ kiểm tra",
                message = "Lệnh kiểm tra cột đèn và thiết bị được giao sẽ hiện ở đây.",
                icon = WorkOrderTaskKind.INSPECTION.icon(),
            )
        HomeTaskTab.REPAIR ->
            LuxEmptyState(
                title = "Không có nhiệm vụ sửa chữa",
                message = "Lệnh sửa chữa được giao sẽ hiện ở đây.",
                icon = WorkOrderTaskKind.REPAIR.icon(),
            )
        HomeTaskTab.SURVEY ->
            LuxEmptyState(
                title = "Không có nhiệm vụ khảo sát",
                message = "Lệnh khảo sát cột đèn được giao sẽ hiện ở đây.",
                icon = WorkOrderTaskKind.SURVEY.icon(),
            )
        HomeTaskTab.POLE_GPS_UPDATE ->
            LuxEmptyState(
                title = "Không có nhiệm vụ cập nhật GPS cột",
                message = "Lệnh đo lại vị trí cột đèn được giao sẽ hiện ở đây.",
                icon = WorkOrderTaskKind.POLE_GPS_UPDATE.icon(),
            )
        HomeTaskTab.MAINTENANCE ->
            LuxEmptyState(
                title = "Không có nhiệm vụ bảo dưỡng",
                message = "Lệnh bảo dưỡng tủ điện và IoT node được giao sẽ hiện ở đây.",
                icon = WorkOrderTaskKind.MAINTENANCE.icon(),
            )
    }
}

@Composable
private fun HomeLoading() {
    LuxLoadingRegion(description = "Đang tải việc được giao", modifier = Modifier.padding(Spacing.lg)) {
        LuxSkeleton(modifier = Modifier.fillMaxWidth().height(24.dp))
        LuxSkeleton(modifier = Modifier.fillMaxWidth().height(48.dp), shape = MaterialTheme.shapes.small)
        repeat(3) {
            LuxSkeleton(modifier = Modifier.fillMaxWidth().height(120.dp), shape = MaterialTheme.shapes.medium)
        }
    }
}

@Composable
private fun HomeEmpty(onRetry: () -> Unit) {
    LuxEmptyState(
        title = "Chưa có việc được giao",
        message = "Khi Quản lý giao lệnh sửa chữa, kiểm tra hoặc khảo sát, lệnh sẽ hiện ở đây.",
        icon = Icons.Rounded.EventAvailable,
        actionLabel = "Làm mới",
        onAction = onRetry,
    )
}

@Composable
private fun HomeError(
    isNetworkError: Boolean,
    onRetry: () -> Unit,
) {
    LuxErrorState(
        onRetry = onRetry,
        kind = if (isNetworkError) LuxErrorKind.NETWORK else LuxErrorKind.GENERIC,
        title = "Không tải được danh sách lệnh",
        message = if (isNetworkError) "Kiểm tra kết nối rồi thử lại." else "Vui lòng thử lại sau ít phút.",
    )
}
