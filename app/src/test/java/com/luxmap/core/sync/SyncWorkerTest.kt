package com.luxmap.core.sync

import androidx.work.ListenableWorker.Result
import com.luxmap.core.security.TokenStore
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncWorkerTest {
    private val processor = mockk<SyncQueueProcessor>()
    private val tokenStore = mockk<TokenStore>()

    private fun worker() = SyncWorker(mockk(relaxed = true), mockk(relaxed = true), processor, tokenStore)

    @Test
    fun `nothing is sent while nobody is signed in`() =
        runTest {
            every { tokenStore.observeIsLoggedIn() } returns flowOf(false)

            assertEquals(Result.success(), worker().doWork())

            coVerify(exactly = 0) { processor.processQueuedOps(any()) }
        }

    @Test
    fun `a signed in pass with rows left asks for a retry`() =
        runTest {
            every { tokenStore.observeIsLoggedIn() } returns flowOf(true)
            coEvery { processor.processQueuedOps(any()) } returns true

            assertEquals(Result.retry(), worker().doWork())
        }
}
