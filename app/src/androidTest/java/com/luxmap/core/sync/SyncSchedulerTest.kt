package com.luxmap.core.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class SyncSchedulerTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())
    }

    @Test
    fun schedulePeriodicSync_needs_a_connection() {
        SyncScheduler(context).schedulePeriodicSync()

        val work =
            WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork(SyncScheduler.PERIODIC_SYNC_WORK_NAME)
                .get()
                .single()
        assertEquals(NetworkType.CONNECTED, work.constraints.requiredNetworkType)
    }

    @Test
    fun scheduling_again_on_launch_updates_the_job_in_place() {
        val scheduler = SyncScheduler(context)
        scheduler.schedulePeriodicSync()
        val first =
            WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork(SyncScheduler.PERIODIC_SYNC_WORK_NAME)
                .get()
                .single()
                .id

        scheduler.schedulePeriodicSync()

        val works =
            WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork(SyncScheduler.PERIODIC_SYNC_WORK_NAME)
                .get()
        assertEquals(first, works.single().id)
        assertEquals(WorkInfo.State.ENQUEUED, works.single().state)
    }
}
