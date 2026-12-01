package com.luxmap.core.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.luxmap.core.security.TokenStore
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

@HiltWorker
class SyncWorker
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted params: WorkerParameters,
        private val processor: SyncQueueProcessor,
        private val tokenStore: TokenStore,
    ) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            if (!tokenStore.observeIsLoggedIn().first()) return Result.success()
            return if (processor.processQueuedOps()) Result.retry() else Result.success()
        }
    }
