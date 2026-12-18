package com.luxmap.feature.notification.ui

import app.cash.turbine.test
import com.luxmap.feature.notification.data.NotificationBadge
import com.luxmap.feature.notification.data.NotificationHead
import com.luxmap.feature.notification.data.NotificationRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationBadgeViewModelTest {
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
    fun `starts at zero before the first refresh`() =
        runTest {
            val repository = mockk<NotificationRepository>()
            val vm = NotificationBadgeViewModel(repository)

            assertEquals(0, vm.badge.value.unreadCount)
        }

    @Test
    fun `refresh updates unreadCount from the repository`() =
        runTest {
            val repository = mockk<NotificationRepository>()
            coEvery { repository.badge() } returns Result.success(NotificationBadge(5))
            val vm = NotificationBadgeViewModel(repository)

            vm.badge.test {
                assertEquals(NotificationBadge(0), awaitItem())
                vm.refresh()
                assertEquals(NotificationBadge(5), awaitItem())
            }
        }

    @Test
    fun `refresh keeps the previous count when the fetch fails`() =
        runTest {
            val repository = mockk<NotificationRepository>()
            coEvery { repository.badge() } returnsMany
                listOf(Result.success(NotificationBadge(3)), Result.failure(IllegalStateException("network down")))
            val vm = NotificationBadgeViewModel(repository)

            vm.badge.test {
                assertEquals(NotificationBadge(0), awaitItem())
                vm.refresh()
                assertEquals(NotificationBadge(3), awaitItem())
                vm.refresh()
                // No new emission - StateFlow conflates the unchanged value, so there is nothing
                // further to await here; if a failed refresh is the test's last action, confirm
                // via vm.badge.value.unreadCount instead of awaiting a second time.
                expectNoEvents()
            }
            assertEquals(3, vm.badge.value.unreadCount)
        }

    @Test
    fun `a new notification is observable when the unread count stays the same`() =
        runTest {
            val repository = mockk<NotificationRepository>()
            val old = NotificationBadge(1, NotificationHead("NTF-0001"))
            val new = NotificationBadge(1, NotificationHead("NTF-0002"))
            coEvery { repository.badge(includeLatest = true) } returnsMany
                listOf(Result.success(old), Result.success(new))
            val vm = NotificationBadgeViewModel(repository)

            vm.badge.test {
                assertEquals(NotificationBadge(), awaitItem())
                vm.refresh(includeLatest = true)
                assertEquals(old, awaitItem())
                vm.refresh(includeLatest = true)
                assertEquals(new, awaitItem())
            }
        }

    @Test
    fun `a badge-only refresh updates the unread count and keeps the last Home snapshot`() =
        runTest {
            val repository = mockk<NotificationRepository>()
            val latest = NotificationHead("NTF-0001")
            coEvery { repository.badge(includeLatest = true) } returns Result.success(NotificationBadge(1, latest))
            coEvery { repository.badge() } returns Result.success(NotificationBadge(0))
            val vm = NotificationBadgeViewModel(repository)

            vm.badge.test {
                assertEquals(NotificationBadge(), awaitItem())
                vm.refresh(includeLatest = true)
                assertEquals(NotificationBadge(1, latest), awaitItem())
                vm.refresh()
                assertEquals(NotificationBadge(0, latest), awaitItem())
            }
        }

    @Test
    fun `reset clears the count back to zero`() =
        runTest {
            val repository = mockk<NotificationRepository>()
            coEvery { repository.badge() } returns Result.success(NotificationBadge(9))
            val vm = NotificationBadgeViewModel(repository)

            vm.badge.test {
                assertEquals(NotificationBadge(0), awaitItem())
                vm.refresh()
                assertEquals(NotificationBadge(9), awaitItem())
                vm.reset()
                assertEquals(NotificationBadge(0), awaitItem())
            }
        }
}
