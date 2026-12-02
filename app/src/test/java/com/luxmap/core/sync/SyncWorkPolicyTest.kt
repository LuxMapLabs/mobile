package com.luxmap.core.sync

import androidx.work.BackoffPolicy
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkRequest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID
import java.util.concurrent.TimeUnit

private fun work(
    state: WorkInfo.State,
    runAttemptCount: Int = 0,
) = WorkInfo(UUID.randomUUID(), state, emptySet(), Data.EMPTY, Data.EMPTY, runAttemptCount)

class SyncWorkPolicyTest {
    @Test
    fun `a row added while a pass is finishing gets one pass of its own right after it`() {
        val running = listOf(work(WorkInfo.State.RUNNING, runAttemptCount = 1))
        assertEquals(ExistingWorkPolicy.APPEND_OR_REPLACE, syncWorkPolicy(running))
        assertEquals(ExistingWorkPolicy.KEEP, syncWorkPolicy(running + work(WorkInfo.State.BLOCKED)))
    }

    @Test
    fun `a pass waiting out its retry backoff is replaced so the sync starts now`() {
        assertEquals(
            ExistingWorkPolicy.REPLACE,
            syncWorkPolicy(listOf(work(WorkInfo.State.ENQUEUED, runAttemptCount = 1))),
        )
    }

    @Test
    fun `a pass that has not run yet is kept so it is not cancelled as it starts`() {
        assertEquals(ExistingWorkPolicy.KEEP, syncWorkPolicy(listOf(work(WorkInfo.State.ENQUEUED))))
    }

    @Test
    fun `no pass at all or a finished one starts a new pass`() {
        assertEquals(ExistingWorkPolicy.REPLACE, syncWorkPolicy(emptyList()))
        assertEquals(ExistingWorkPolicy.REPLACE, syncWorkPolicy(listOf(work(WorkInfo.State.SUCCEEDED, 1))))
    }

    @Test
    fun `a pass that has to retry waits the shortest backoff WorkManager allows`() {
        val one = OneTimeWorkRequestBuilder<SyncWorker>().setSyncBackoff().build().workSpec
        val periodic = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES).setSyncBackoff().build().workSpec

        for (spec in listOf(one, periodic)) {
            assertEquals(BackoffPolicy.EXPONENTIAL, spec.backoffPolicy)
            assertEquals(WorkRequest.MIN_BACKOFF_MILLIS, spec.backoffDelayDuration)
        }
    }
}
