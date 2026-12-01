package com.luxmap.core.sync

import androidx.work.ListenableWorker.Result
import com.luxmap.core.security.TokenStore
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncWorkerTest {
    private val processor = mockk<SyncQueueProcessor>()
    private val tokenStore = mockk<TokenStore>()
    private val owner =
        object : SyncOwner {
            override val userId = MutableStateFlow<String?>("U-1")

            override suspend fun resolve() = userId.value
        }

    private fun worker() = SyncWorker(mockk(relaxed = true), mockk(relaxed = true), processor, tokenStore, owner)

    @Test
    fun `nothing is sent while nobody is signed in`() =
        runTest {
            every { tokenStore.observeIsLoggedIn() } returns flowOf(false)

            assertEquals(Result.success(), worker().doWork())

            coVerify(exactly = 0) { processor.processQueuedOps(any(), any(), any()) }
        }

    @Test
    fun `a signed in pass with rows left asks for a retry`() =
        runTest {
            every { tokenStore.observeIsLoggedIn() } returns flowOf(true)
            coEvery { processor.processQueuedOps(any(), any(), any()) } returns true

            assertEquals(Result.retry(), worker().doWork())
        }

    @Test
    fun `nothing is sent until the signed in user is known`() =
        runTest {
            every { tokenStore.observeIsLoggedIn() } returns flowOf(true)
            owner.userId.value = null

            assertEquals(Result.retry(), worker().doWork())

            coVerify(exactly = 0) { processor.processQueuedOps(any(), any(), any()) }
        }
}
