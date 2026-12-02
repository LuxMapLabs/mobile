package com.luxmap.core.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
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
                    .setSyncBackoff()
                    .build()
            val existing = workManager.getWorkInfosForUniqueWorkFlow(SYNC_WORK_NAME).first().map { it.state }
            workManager.enqueueUniqueWork(SYNC_WORK_NAME, syncWorkPolicy(existing), request)
        }

        companion object {
            const val SYNC_WORK_NAME = "sync_queue"
        }
    }

// One pass is queued behind a running one: a row added just after its last read would otherwise wait for
// the periodic pass. A pass that returned "retry" sits in WorkManager's backoff (30 s, doubling up to 5 h), and
// keeping it would make a report just submitted wait out that delay, so it is replaced by one that starts now.
internal fun <B : WorkRequest.Builder<B, *>> B.setSyncBackoff(): B =
    setBackoffCriteria(BackoffPolicy.EXPONENTIAL, WorkRequest.MIN_BACKOFF_MILLIS, TimeUnit.MILLISECONDS)

internal fun syncWorkPolicy(existing: Collection<WorkInfo.State>): ExistingWorkPolicy =
    when {
        WorkInfo.State.RUNNING !in existing -> ExistingWorkPolicy.REPLACE
        WorkInfo.State.BLOCKED in existing -> ExistingWorkPolicy.KEEP
        else -> ExistingWorkPolicy.APPEND_OR_REPLACE
    }
