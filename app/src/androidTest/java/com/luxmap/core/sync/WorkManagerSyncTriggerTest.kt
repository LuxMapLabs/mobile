package com.luxmap.core.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test

class WorkManagerSyncTriggerTest {
    @Before
    fun setUp() {
        val config = Configuration.Builder().build()
        WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext(), config)
    }

    @Test
    fun triggerNow_needs_a_connection() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val trigger = WorkManagerSyncTrigger(context)

            trigger.triggerNow()

            val work =
                WorkManager.getInstance(context)
                    .getWorkInfosForUniqueWork(WorkManagerSyncTrigger.SYNC_WORK_NAME)
                    .get()
                    .first()
            assertEquals(NetworkType.CONNECTED, work.constraints.requiredNetworkType)
        }

    @Test
    fun triggerNow_replaces_a_pass_that_is_still_waiting_instead_of_keeping_it() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val trigger = WorkManagerSyncTrigger(context)
            val workManager = WorkManager.getInstance(context)

            trigger.triggerNow()
            val first = workManager.getWorkInfosForUniqueWork(WorkManagerSyncTrigger.SYNC_WORK_NAME).get().single().id
            trigger.triggerNow()

            val enqueued =
                workManager.getWorkInfosForUniqueWork(WorkManagerSyncTrigger.SYNC_WORK_NAME).get()
                    .filter { it.state == WorkInfo.State.ENQUEUED }
            assertEquals(1, enqueued.size)
            assertNotEquals(first, enqueued.single().id)
        }
}
