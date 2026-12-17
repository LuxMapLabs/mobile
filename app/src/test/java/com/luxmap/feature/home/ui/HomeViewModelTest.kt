package com.luxmap.feature.home.ui

import app.cash.turbine.test
import com.luxmap.core.network.ConnectivityObserver
import com.luxmap.feature.auth.data.AuthRepository
import com.luxmap.feature.history.data.HistoryItem
import com.luxmap.feature.history.data.HistoryRepository
import com.luxmap.feature.history.data.HistoryResult
import com.luxmap.feature.home.data.HomeData
import com.luxmap.feature.home.data.HomeMetrics
import com.luxmap.feature.home.data.HomeRepository
import com.luxmap.feature.home.data.WorkOrderCluster
import com.luxmap.feature.home.data.WorkOrderSummaryItem
import com.luxmap.feature.notification.data.NotificationHead
import com.luxmap.feature.workorder.data.CompletionSyncState
import com.luxmap.feature.workorder.data.WorkOrderCompletionRepository
import io.mockk.coJustRun
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.time.LocalDate

private fun fakeCompletionRepository(
    states: Flow<Map<String, CompletionSyncState>> = flowOf(emptyMap()),
): WorkOrderCompletionRepository {
    val repository = mockk<WorkOrderCompletionRepository>()
    every { repository.observeCompletionSyncStates() } returns states
    return repository
}

private fun fakeAuthRepository(username: String? = "kysu1"): AuthRepository {
    val repository = mockk<AuthRepository>()
    every { repository.observeUsername() } returns flowOf(username)
    return repository
}

private fun fakeHistoryRepository(
    vararg results: Flow<HistoryResult> = arrayOf(flowOf(HistoryResult(emptyList(), isStale = false))),
): HistoryRepository {
    val repository = mockk<HistoryRepository>()
    every { repository.observeHistory() } returnsMany results.toList()
    return repository
}

private fun historyItem(
    id: String,
    scheduled: String?,
) = HistoryItem(
    workOrderId = id,
    title = "Lệnh $id",
    taskKind = "repair",
    woStatus = "verified",
    communeId = "COM-001",
    updatedAt = "2026-12-10T02:00:00Z",
    scheduledDate = scheduled,
)

private fun summaryItem(
    id: String,
    kind: String,
    scheduled: String? = LocalDate.now().toString(),
) = WorkOrderSummaryItem(
    workOrderId = id,
    woStatus = "assigned",
    dueDate = null,
    priorityScore = null,
    taskKind = kind,
    communeId = "COM-001",
    title = "Lệnh $id",
    scheduledDate = scheduled,
    faultCount = 0,
)

private fun homeData(vararg items: WorkOrderSummaryItem) =
    HomeData(
        metrics =
            HomeMetrics(
                assignedCount = items.size,
                inProgressCount = 0,
                overdueCount = 0,
                plannedSweepCount = null,
            ),
        clusters = listOf(WorkOrderCluster(clusterLabel = "COM-001", items = items.toList())),
    )

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val network = MutableStateFlow(true)
    private val online = mockk<ConnectivityObserver> { every { isOnline } returns network }

    @Test
    fun `retains the existing profile full name when tasks are empty and while refreshing`() =
        runTest {
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returns flowOf(homeData().copy(fullName = "Nguyễn Văn Bình"))
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(),
                    fakeCompletionRepository(),
                    fakeAuthRepository(),
                    online,
                )
            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                assertEquals(HomeUiState.Empty, awaitItem())
                assertEquals("Nguyễn Văn Bình", viewModel.fullName.value)
                viewModel.retry()
                assertEquals(HomeUiState.Loading, awaitItem())
                assertEquals("Nguyễn Văn Bình", viewModel.fullName.value)
                assertEquals(HomeUiState.Empty, awaitItem())
            }
        }

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `emits Empty when there are no work orders at all`() =
        runTest {
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returns flowOf(homeData())
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(),
                    fakeCompletionRepository(),
                    fakeAuthRepository(),
                    online,
                )

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                assertEquals(HomeUiState.Empty, awaitItem())
            }
        }

    @Test
    fun `returning to Home fetches a repair started from a notification`() =
        runTest {
            val repair = summaryItem("R1", "repair").copy(woStatus = "in_progress")
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returnsMany listOf(flowOf(homeData()), flowOf(homeData(repair)))
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(),
                    fakeCompletionRepository(),
                    fakeAuthRepository(),
                    online,
                )

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                assertEquals(HomeUiState.Empty, awaitItem())
                viewModel.onResume()
                expectNoEvents()

                viewModel.onResume()
                assertEquals(HomeUiState.Loading, awaitItem())
                val refreshed = awaitItem() as HomeUiState.Success
                assertEquals(listOf("R1"), refreshed.schedule.entriesOn(LocalDate.now()).map { it.item.workOrderId })
            }
        }

    @Test
    fun `returning to Home with a schedule shown refreshes it without showing Loading again`() =
        runTest {
            val first = summaryItem("R1", "repair").copy(woStatus = "in_progress")
            val second = summaryItem("R2", "repair").copy(woStatus = "in_progress")
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returnsMany listOf(flowOf(homeData(first)), flowOf(homeData(second)))
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(),
                    fakeCompletionRepository(),
                    fakeAuthRepository(),
                    online,
                )

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                awaitItem() as HomeUiState.Success
                viewModel.onResume()
                viewModel.onResume()
                val refreshed = awaitItem() as HomeUiState.Success
                assertEquals(listOf("R2"), refreshed.schedule.entriesOn(LocalDate.now()).map { it.item.workOrderId })
            }
        }

    @Test
    fun `a notification refreshes an open calendar with the published survey`() =
        runTest {
            val survey = summaryItem("S1", "survey")
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returnsMany listOf(flowOf(homeData()), flowOf(homeData(survey)))
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(),
                    fakeCompletionRepository(),
                    fakeAuthRepository(),
                    online,
                )

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                assertEquals(HomeUiState.Empty, awaitItem())
                viewModel.onNotificationHead(NotificationHead(null))
                advanceUntilIdle()
                verify(exactly = 1) { repository.observeHomeData() }
                viewModel.onNotificationHead(NotificationHead("NTF-0001"))
                val refreshed = awaitItem() as HomeUiState.Success
                assertEquals(listOf("S1"), refreshed.schedule.entriesOn(LocalDate.now()).map { it.item.workOrderId })
            }
        }

    @Test
    fun `the first existing notification sets a baseline and a failed refresh keeps Home empty`() =
        runTest {
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returnsMany
                listOf(flowOf(homeData()), flow { throw IOException("offline") })
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(),
                    fakeCompletionRepository(),
                    fakeAuthRepository(),
                    online,
                )

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                assertEquals(HomeUiState.Empty, awaitItem())
                viewModel.onNotificationHead(NotificationHead("NTF-0001"))
                advanceUntilIdle()
                verify(exactly = 1) { repository.observeHomeData() }
                viewModel.onNotificationHead(NotificationHead("NTF-0001"))
                advanceUntilIdle()
                verify(exactly = 1) { repository.observeHomeData() }
                viewModel.onNotificationHead(NotificationHead("NTF-0002"))
                advanceUntilIdle()
                verify(exactly = 2) { repository.observeHomeData() }
                expectNoEvents()
                assertEquals(HomeUiState.Empty, viewModel.uiState.value)
            }
        }

    @Test
    fun `a failed refresh on return keeps the schedule already shown`() =
        runTest {
            val repair = summaryItem("R1", "repair").copy(woStatus = "in_progress")
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returnsMany
                listOf(flowOf(homeData(repair)), flow { throw IOException("offline") })
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(),
                    fakeCompletionRepository(),
                    fakeAuthRepository(),
                    online,
                )

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                awaitItem() as HomeUiState.Success
                viewModel.onResume()
                viewModel.onResume()
                expectNoEvents()
                assertTrue(viewModel.uiState.value is HomeUiState.Success)
            }
        }

    @Test
    fun `emits Success when the API only returns survey and pole gps work orders`() =
        runTest {
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returns
                flowOf(homeData(summaryItem("S1", "survey"), summaryItem("G1", "pole_gps_update")))
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(),
                    fakeCompletionRepository(),
                    fakeAuthRepository(),
                    online,
                )

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                val success = awaitItem() as HomeUiState.Success
                assertEquals(
                    listOf("S1", "G1"),
                    success.schedule.entriesOn(LocalDate.now()).map { it.item.workOrderId },
                )
            }
        }

    @Test
    fun `emits Success when only one tab has work orders`() =
        runTest {
            val data = homeData(summaryItem("R1", "repair"))
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returns flowOf(data)
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(),
                    fakeCompletionRepository(),
                    fakeAuthRepository(),
                    online,
                )

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                assertEquals(data, (awaitItem() as HomeUiState.Success).data)
            }
        }

    @Test
    fun `carries sync states into Success and drops the badge once synced`() =
        runTest {
            val states = MutableStateFlow(mapOf("WO-1" to CompletionSyncState.PENDING))
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returns flowOf(homeData(summaryItem("WO-1", "repair")))
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(),
                    fakeCompletionRepository(states),
                    fakeAuthRepository(),
                    online,
                )

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                assertEquals(
                    mapOf("WO-1" to CompletionSyncState.PENDING),
                    (awaitItem() as HomeUiState.Success).completionSyncStates,
                )
                states.value = emptyMap()
                assertEquals(
                    emptyMap<String, CompletionSyncState>(),
                    (awaitItem() as HomeUiState.Success).completionSyncStates,
                )
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `an IOException is a network error, anything else is not`() =
        runTest {
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returnsMany
                listOf(
                    flow { throw IOException("timeout") },
                    flow { throw IllegalStateException("boom") },
                )
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(),
                    fakeCompletionRepository(),
                    fakeAuthRepository(),
                    online,
                )

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                assertEquals(true, (awaitItem() as HomeUiState.Error).isNetworkError)
                viewModel.retry()
                assertEquals(HomeUiState.Loading, awaitItem())
                assertEquals(false, (awaitItem() as HomeUiState.Error).isNetworkError)
            }
        }

    @Test
    fun `retry cancels the previous collector so an old sync state cannot overwrite the new one`() =
        runTest {
            val oldStates = MutableStateFlow(mapOf("WO-1" to CompletionSyncState.PENDING))
            val newStates = MutableStateFlow(mapOf("WO-1" to CompletionSyncState.FAILED))
            val completion = mockk<WorkOrderCompletionRepository>()
            every { completion.observeCompletionSyncStates() } returnsMany listOf(oldStates, newStates)
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returns flowOf(homeData(summaryItem("WO-1", "repair")))
            val viewModel = HomeViewModel(repository, fakeHistoryRepository(), completion, fakeAuthRepository(), online)

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                awaitItem()
                viewModel.retry()
                assertEquals(
                    mapOf("WO-1" to CompletionSyncState.FAILED),
                    (awaitItem() as HomeUiState.Success).completionSyncStates,
                )
                oldStates.value = mapOf("WO-1" to CompletionSyncState.CONFLICT)
                expectNoEvents()
            }
        }

    @Test
    fun `emits Error when the repository flow fails`() =
        runTest {
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returns flow { throw IllegalStateException("network down") }
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(),
                    fakeCompletionRepository(),
                    fakeAuthRepository(),
                    online,
                )

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                val error = awaitItem() as HomeUiState.Error
                assertEquals("network down", error.message)
            }
        }

    @Test
    fun `retry re-fetches and can recover from a previous error`() =
        runTest {
            val data = homeData(summaryItem("WO-1", "repair"))
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returnsMany
                listOf(
                    flow { throw IllegalStateException("network down") },
                    flowOf(data),
                )
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(),
                    fakeCompletionRepository(),
                    fakeAuthRepository(),
                    online,
                )

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                awaitItem() as HomeUiState.Error

                viewModel.retry()

                assertEquals(HomeUiState.Loading, awaitItem())
                val success = awaitItem() as HomeUiState.Success
                assertEquals(data, success.data)
            }
        }

    @Test
    fun `a failed Home reloads by itself when the network comes back`() =
        runTest {
            val repository = mockk<HomeRepository>()
            var calls = 0
            every { repository.observeHomeData() } returns
                flow {
                    calls++
                    if (calls == 1) throw IOException("offline")
                    emit(homeData().copy(fullName = "Bình"))
                }
            network.value = false
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(),
                    fakeCompletionRepository(),
                    fakeAuthRepository(),
                    online,
                )
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(true, viewModel.uiState.value is HomeUiState.Error)

            network.value = true
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(2, calls)
            assertEquals("Bình", viewModel.fullName.value)
        }

    @Test
    fun `a report that finishes syncing reloads the list without showing Loading again`() =
        runTest {
            val repair = summaryItem("R1", "repair")
            val states = MutableStateFlow(mapOf("R1" to CompletionSyncState.PENDING))
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returnsMany listOf(flowOf(homeData(repair)), flowOf(homeData()))
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(),
                    fakeCompletionRepository(states),
                    fakeAuthRepository(),
                    online,
                )
            dispatcher.scheduler.advanceUntilIdle()
            val seen = mutableListOf<HomeUiState>()
            val job = launch(dispatcher) { viewModel.uiState.collect { seen += it } }
            dispatcher.scheduler.advanceUntilIdle()

            states.value = emptyMap()
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(HomeUiState.Empty, seen.last())
            assertEquals(false, HomeUiState.Loading in seen)
            job.cancel()
        }

    @Test
    fun `a reload after a sync that fails keeps the list on screen`() =
        runTest {
            val states = MutableStateFlow(mapOf("R1" to CompletionSyncState.PENDING))
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returnsMany
                listOf(flowOf(homeData(summaryItem("R1", "repair"))), flow { throw IOException("offline") })
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(),
                    fakeCompletionRepository(states),
                    fakeAuthRepository(),
                    online,
                )
            dispatcher.scheduler.advanceUntilIdle()

            states.value = emptyMap()
            dispatcher.scheduler.advanceUntilIdle()

            assertEquals(true, viewModel.uiState.value is HomeUiState.Success)
        }

    @Test
    fun `pulling to refresh sends waiting work and reloads the list without the loading skeleton`() =
        runTest {
            val first = homeData(summaryItem("R1", "repair"))
            val second = homeData(summaryItem("R1", "repair"), summaryItem("R2", "repair"))
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returnsMany listOf(flowOf(first), flowOf(second))
            val completionRepository = fakeCompletionRepository()
            coJustRun { completionRepository.syncNow() }
            val viewModel =
                HomeViewModel(repository, fakeHistoryRepository(), completionRepository, fakeAuthRepository(), online)

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                assertEquals(first, (awaitItem() as HomeUiState.Success).data)

                viewModel.onPullRefresh()
                assertTrue(viewModel.isRefreshing.value)

                assertEquals(second, (awaitItem() as HomeUiState.Success).data)
                dispatcher.scheduler.advanceUntilIdle()
                assertFalse(viewModel.isRefreshing.value)
                coVerify(exactly = 1) { completionRepository.syncNow() }
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a failed pull keeps the list on screen and stops the spinner`() =
        runTest {
            val data = homeData(summaryItem("R1", "repair"))
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returnsMany
                listOf(flowOf(data), flow { throw IllegalStateException("boom") })
            val completionRepository = fakeCompletionRepository()
            coJustRun { completionRepository.syncNow() }
            val viewModel =
                HomeViewModel(repository, fakeHistoryRepository(), completionRepository, fakeAuthRepository(), online)

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                awaitItem()
                viewModel.onPullRefresh()
                dispatcher.scheduler.advanceUntilIdle()

                expectNoEvents()
                assertEquals(data, (viewModel.uiState.value as HomeUiState.Success).data)
                assertFalse(viewModel.isRefreshing.value)
            }
        }

    @Test
    fun `pulling on an error screen sends waiting work and loads again`() =
        runTest {
            val data = homeData(summaryItem("R1", "repair"))
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returnsMany
                listOf(flow { throw IOException("offline") }, flowOf(data))
            val completionRepository = fakeCompletionRepository()
            coJustRun { completionRepository.syncNow() }
            val viewModel =
                HomeViewModel(repository, fakeHistoryRepository(), completionRepository, fakeAuthRepository(), online)

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                assertTrue(awaitItem() is HomeUiState.Error)

                viewModel.onPullRefresh()
                assertEquals(HomeUiState.Loading, awaitItem())
                assertEquals(data, (awaitItem() as HomeUiState.Success).data)
                dispatcher.scheduler.advanceUntilIdle()
                assertFalse(viewModel.isRefreshing.value)
                coVerify(exactly = 1) { completionRepository.syncNow() }
            }
        }

    @Test
    fun `closed orders from history fill the calendar even with no open work`() =
        runTest {
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returns flowOf(homeData())
            val history = fakeHistoryRepository(flowOf(HistoryResult(listOf(historyItem("H1", "2026-12-10")), false)))
            val viewModel = HomeViewModel(repository, history, fakeCompletionRepository(), fakeAuthRepository(), online)

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                val schedule = (awaitItem() as HomeUiState.Success).schedule
                assertEquals(listOf("H1"), schedule.entriesOn(LocalDate.of(2026, 12, 10)).map { it.item.workOrderId })
            }
        }

    @Test
    fun `an open order without a scheduled date leaves the calendar empty`() =
        runTest {
            val repository = mockk<HomeRepository>()
            val unscheduled = summaryItem("R1", "repair", scheduled = null)
            every { repository.observeHomeData() } returns flowOf(homeData(unscheduled))
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(),
                    fakeCompletionRepository(),
                    fakeAuthRepository(),
                    online,
                )

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                assertEquals(HomeUiState.Empty, awaitItem())
            }
        }

    @Test
    fun `a failed history still shows the open orders`() =
        runTest {
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returns flowOf(homeData(summaryItem("R1", "repair")))
            val history = fakeHistoryRepository(flow { throw IOException("offline") })
            val viewModel = HomeViewModel(repository, history, fakeCompletionRepository(), fakeAuthRepository(), online)

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                val success = awaitItem() as HomeUiState.Success
                assertEquals(listOf("R1"), success.schedule.entriesOn(LocalDate.now()).map { it.item.workOrderId })
                assertFalse(success.isStale)
            }
        }

    @Test
    fun `a failed home is an error even when history has orders`() =
        runTest {
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returns flow { throw IOException("offline") }
            val history = fakeHistoryRepository(flowOf(HistoryResult(listOf(historyItem("H1", "2026-12-10")), false)))
            val viewModel = HomeViewModel(repository, history, fakeCompletionRepository(), fakeAuthRepository(), online)

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                assertTrue((awaitItem() as HomeUiState.Error).isNetworkError)
            }
        }

    @Test
    fun `the offline label uses the older of the two saved copies`() =
        runTest {
            val homeSavedAt = Instant.parse("2026-12-15T01:00:00Z")
            val historySavedAt = Instant.parse("2026-12-14T23:00:00Z")
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returnsMany
                listOf(
                    flowOf(homeData(summaryItem("R1", "repair")).copy(cachedAt = homeSavedAt)),
                    flowOf(homeData(summaryItem("R1", "repair"))),
                )
            val staleHistory = flowOf(HistoryResult(emptyList(), isStale = true, syncedAt = historySavedAt))
            val history = fakeHistoryRepository(staleHistory)
            val viewModel = HomeViewModel(repository, history, fakeCompletionRepository(), fakeAuthRepository(), online)

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                val bothSaved = awaitItem() as HomeUiState.Success
                assertTrue(bothSaved.isStale)
                assertEquals(historySavedAt, bothSaved.lastSyncedAt)

                viewModel.retry()
                val historySaved = awaitItem() as HomeUiState.Success
                assertTrue(historySaved.isStale)
                assertEquals(historySavedAt, historySaved.lastSyncedAt)
            }
        }

    @Test
    fun `pulling to refresh reloads history too`() =
        runTest {
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returns flowOf(homeData(summaryItem("R1", "repair")))
            val history =
                fakeHistoryRepository(
                    flowOf(HistoryResult(emptyList(), false)),
                    flowOf(HistoryResult(listOf(historyItem("H1", "2026-12-10")), false)),
                )
            val completionRepository = fakeCompletionRepository()
            coJustRun { completionRepository.syncNow() }
            val viewModel = HomeViewModel(repository, history, completionRepository, fakeAuthRepository(), online)

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                awaitItem()
                viewModel.onPullRefresh()
                val refreshed = awaitItem() as HomeUiState.Success
                assertEquals(
                    listOf("H1"),
                    refreshed.schedule.entriesOn(LocalDate.of(2026, 12, 10)).map { it.item.workOrderId },
                )
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `open orders show before a slow history answers`() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returns flowOf(homeData(summaryItem("R1", "repair")))
            val slowHistory =
                flow {
                    gate.await()
                    emit(HistoryResult(listOf(historyItem("H1", "2026-12-10")), false))
                }
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(slowHistory),
                    fakeCompletionRepository(),
                    fakeAuthRepository(),
                    online,
                )

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                val openOnly = awaitItem() as HomeUiState.Success
                assertEquals(listOf("R1"), openOnly.schedule.entriesOn(LocalDate.now()).map { it.item.workOrderId })
                assertTrue(openOnly.schedule.entriesOn(LocalDate.of(2026, 12, 10)).isEmpty())

                gate.complete(Unit)
                val full = awaitItem() as HomeUiState.Success
                assertEquals(
                    listOf("H1"),
                    full.schedule.entriesOn(LocalDate.of(2026, 12, 10)).map { it.item.workOrderId },
                )
            }
        }

    @Test
    fun `with no open orders a slow history keeps loading instead of flashing empty`() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returns flowOf(homeData())
            val slowHistory =
                flow {
                    gate.await()
                    emit(HistoryResult(listOf(historyItem("H1", "2026-12-10")), false))
                }
            val viewModel =
                HomeViewModel(
                    repository,
                    fakeHistoryRepository(slowHistory),
                    fakeCompletionRepository(),
                    fakeAuthRepository(),
                    online,
                )

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                dispatcher.scheduler.advanceTimeBy(5_000)
                expectNoEvents()

                gate.complete(Unit)
                assertTrue(awaitItem() is HomeUiState.Success)
            }
        }

    @Test
    fun `a slow refresh keeps the closed orders already on screen`() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            val closed = HistoryResult(listOf(historyItem("H1", "2026-12-10")), false)
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returns flowOf(homeData(summaryItem("R1", "repair")))
            val history =
                fakeHistoryRepository(
                    flowOf(closed),
                    flow {
                        gate.await()
                        emit(closed)
                    },
                )
            val completionRepository = fakeCompletionRepository()
            coJustRun { completionRepository.syncNow() }
            val viewModel = HomeViewModel(repository, history, completionRepository, fakeAuthRepository(), online)

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                awaitItem()
                viewModel.onPullRefresh()
                val whileWaiting = awaitItem() as HomeUiState.Success
                assertEquals(
                    listOf("H1"),
                    whileWaiting.schedule.entriesOn(LocalDate.of(2026, 12, 10)).map { it.item.workOrderId },
                )
                gate.complete(Unit)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a failed history reload drops the closed orders it showed before`() =
        runTest {
            val closed = HistoryResult(listOf(historyItem("H1", "2026-12-10")), false)
            val repository = mockk<HomeRepository>()
            every { repository.observeHomeData() } returns flowOf(homeData(summaryItem("R1", "repair")))
            val history = fakeHistoryRepository(flowOf(closed), flow { throw IOException("offline") })
            val viewModel = HomeViewModel(repository, history, fakeCompletionRepository(), fakeAuthRepository(), online)

            viewModel.uiState.test {
                assertEquals(HomeUiState.Loading, awaitItem())
                val first = awaitItem() as HomeUiState.Success
                assertEquals(1, first.schedule.countOn(LocalDate.of(2026, 12, 10)))

                viewModel.retry()
                val reloaded = awaitItem() as HomeUiState.Success
                assertEquals(0, reloaded.schedule.countOn(LocalDate.of(2026, 12, 10)))
                assertEquals(listOf("R1"), reloaded.schedule.entriesOn(LocalDate.now()).map { it.item.workOrderId })
                assertFalse(reloaded.isStale)
            }
        }
}
