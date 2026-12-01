package com.luxmap.core.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorkManagerSyncTrigger
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val uploadPreferences: UploadPreferences,
    ) : SyncTrigger {
        private val workManager = WorkManager.getInstance(context)

        override suspend fun triggerNow() {
            val wifiOnly = uploadPreferences.observeWifiOnlyUpload().first()
            val networkType = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
            val request =
                OneTimeWorkRequestBuilder<SyncWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(networkType).build())
                    .build()
            val existing = workManager.getWorkInfosForUniqueWorkFlow(SYNC_WORK_NAME).first().map { it.state }
            workManager.enqueueUniqueWork(SYNC_WORK_NAME, syncWorkPolicy(existing), request)
        }

        companion object {
            const val SYNC_WORK_NAME = "sync_queue"
        }
    }

// A pass that is running reads new rows itself, so leave it alone. A pass that returned "retry" sits in
// WorkManager's backoff (30 s, doubling up to 5 h), and keeping it would make a report just submitted
// wait out that delay, so it is replaced by a pass that starts now.
internal fun syncWorkPolicy(existing: Collection<WorkInfo.State>): ExistingWorkPolicy =
    if (WorkInfo.State.RUNNING in existing) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE
