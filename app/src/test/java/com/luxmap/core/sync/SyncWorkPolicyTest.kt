package com.luxmap.core.sync

import androidx.work.ExistingWorkPolicy
import androidx.work.WorkInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncWorkPolicyTest {
    @Test
    fun `a pass that is running is kept so it picks up the new rows itself`() {
        assertEquals(ExistingWorkPolicy.KEEP, syncWorkPolicy(listOf(WorkInfo.State.RUNNING)))
    }

    @Test
    fun `a pass waiting out its retry backoff is replaced so the sync starts now`() {
        assertEquals(ExistingWorkPolicy.REPLACE, syncWorkPolicy(listOf(WorkInfo.State.ENQUEUED)))
    }

    @Test
    fun `no pass at all or a finished one starts a new pass`() {
        assertEquals(ExistingWorkPolicy.REPLACE, syncWorkPolicy(emptyList()))
        assertEquals(ExistingWorkPolicy.REPLACE, syncWorkPolicy(listOf(WorkInfo.State.SUCCEEDED)))
    }
}
