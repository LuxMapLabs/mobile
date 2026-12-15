package com.luxmap.feature.home.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LightStatusBarIcons
import com.luxmap.core.ui.components.LuxEmptyState
import com.luxmap.core.ui.components.LuxErrorKind
import com.luxmap.core.ui.components.LuxErrorState
import com.luxmap.core.ui.components.LuxLoadingRegion
import com.luxmap.core.ui.components.LuxSkeleton
import com.luxmap.core.ui.components.LuxSnackbarHost
import com.luxmap.core.ui.components.NotificationAction
import com.luxmap.feature.home.ui.schedule.Schedule
import com.luxmap.feature.home.ui.schedule.ScheduleAgenda
import com.luxmap.feature.home.ui.schedule.ScheduleCalendar
import com.luxmap.feature.home.ui.schedule.ScheduleDayInfo
import com.luxmap.feature.home.ui.schedule.dayInfo
import com.luxmap.feature.home.ui.schedule.mondayOf
import com.luxmap.feature.home.ui.schedule.scheduleFilterKinds
import java.time.LocalDate

internal const val SCHEDULE_PULL_REFRESH_TAG = "schedule_pull_refresh"

private val NO_ORDERS = ScheduleDayInfo(count = 0, hasOverdue = false)

private fun errorMessage(isNetworkError: Boolean) =
    if (isNetworkError) "Kiểm tra kết nối rồi thử lại." else "Vui lòng thử lại sau ít phút."

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    uiState: HomeUiState,
    onOpenWorkOrder: (workOrderId: String) -> Unit,
    onRetry: () -> Unit,
    unreadNotificationCount: Int,
    onOpenNotifications: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    isRefreshing: Boolean = false,
    onPullRefresh: () -> Unit = {},
    today: LocalDate = remember { LocalDate.now() },
) {
    var selectedIso by rememberSaveable { mutableStateOf(today.toString()) }
    var shownTodayIso by rememberSaveable { mutableStateOf(today.toString()) }
    LaunchedEffect(today) {
        if (selectedIso == shownTodayIso) selectedIso = today.toString()
        shownTodayIso = today.toString()
    }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var scrollRequest by remember { mutableIntStateOf(0) }
    val selected = LocalDate.parse(selectedIso)
    val select = { day: LocalDate, scroll: Boolean ->
        selectedIso = day.toString()
        if (scroll) scrollRequest++
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            ScheduleTopBar(
                showToday = uiState !is HomeUiState.Error,
                unreadNotificationCount = unreadNotificationCount,
                onToday = { select(today, true) },
                onOpenNotifications = onOpenNotifications,
            )
        },
        snackbarHost = { LuxSnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { contentPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
            when (uiState) {
                is HomeUiState.Error ->
                    LuxErrorState(
                        onRetry = onRetry,
                        kind = if (uiState.isNetworkError) LuxErrorKind.NETWORK else LuxErrorKind.GENERIC,
                        title = "Không tải được lịch",
                        message = errorMessage(uiState.isNetworkError),
                    )
                else -> {
                    val schedule = (uiState as? HomeUiState.Success)?.schedule
                    val kinds = schedule?.let { scheduleFilterKinds(it.kinds) }.orEmpty()
                    val activeFilter = filter?.takeIf { it in kinds }
                    Column(modifier = Modifier.fillMaxSize()) {
                        ScheduleCalendar(
                            selected = selected,
                            today = today,
                            kinds = kinds,
                            filter = activeFilter,
                            dayInfo = { day -> schedule?.dayInfo(day, activeFilter) ?: NO_ORDERS },
                            onSelect = { day ->
                                val sameWeek = mondayOf(day) == mondayOf(selected)
                                select(day, sameWeek)
                            },
                            onFilterChange = { filter = it },
                        )
                        ScheduleBody(
                            uiState = uiState,
                            schedule = schedule,
                            selected = selected,
                            today = today,
                            filter = activeFilter,
                            scrollRequest = scrollRequest,
                            isRefreshing = isRefreshing,
                            onPullRefresh = onPullRefresh,
                            onRetry = onRetry,
                            onOpenWorkOrder = onOpenWorkOrder,
                            onJumpTo = { day -> select(day, true) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleBody(
    uiState: HomeUiState,
    schedule: Schedule?,
    selected: LocalDate,
    today: LocalDate,
    filter: String?,
    scrollRequest: Int,
    isRefreshing: Boolean,
    onPullRefresh: () -> Unit,
    onRetry: () -> Unit,
    onOpenWorkOrder: (String) -> Unit,
    onJumpTo: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        uiState is HomeUiState.Success && schedule != null ->
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onPullRefresh,
                modifier = modifier.fillMaxWidth().testTag(SCHEDULE_PULL_REFRESH_TAG),
            ) {
                ScheduleAgenda(
                    schedule = schedule,
                    weekStart = mondayOf(selected),
                    today = today,
                    filter = filter,
                    selected = selected,
                    scrollRequest = scrollRequest,
                    syncStates = uiState.completionSyncStates,
                    savedAt = uiState.lastSyncedAt.takeIf { uiState.isStale },
                    onOpenOrder = onOpenWorkOrder,
                    onJumpTo = onJumpTo,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        uiState is HomeUiState.Empty ->
            LuxEmptyState(
                title = "Chưa có lệnh nào được giao",
                message = "Lệnh sẽ xuất hiện vào ngày làm việc khi được giao.",
                icon = Icons.Rounded.EventAvailable,
                actionLabel = "Làm mới",
                onAction = onRetry,
                modifier = modifier,
            )
        else -> ScheduleLoading(modifier)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleTopBar(
    showToday: Boolean,
    unreadNotificationCount: Int,
    onToday: () -> Unit,
    onOpenNotifications: () -> Unit,
) {
    LightStatusBarIcons()
    val brand = LuxTheme.brand
    TopAppBar(
        title = {
            Text(
                text = "Lịch làm việc",
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                modifier = Modifier.semantics { heading() },
            )
        },
        actions = {
            if (showToday) {
                TextButton(onClick = onToday) {
                    Text(text = "Hôm nay", style = MaterialTheme.typography.labelLarge, color = brand.onHero)
                }
            }
            NotificationAction(unreadCount = unreadNotificationCount, onClick = onOpenNotifications)
        },
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = brand.hero,
                scrolledContainerColor = brand.hero,
                titleContentColor = brand.onHero,
                actionIconContentColor = brand.onHero,
            ),
    )
}

@Composable
private fun ScheduleLoading(modifier: Modifier = Modifier) {
    LuxLoadingRegion(description = "Đang tải lịch làm việc", modifier = modifier.padding(Spacing.md)) {
        repeat(7) {
            Row {
                LuxSkeleton(modifier = Modifier.width(56.dp).height(40.dp))
                LuxSkeleton(
                    modifier = Modifier.padding(start = Spacing.md).fillMaxWidth().height(40.dp),
                    shape = MaterialTheme.shapes.medium,
                )
            }
        }
    }
}
