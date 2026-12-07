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
        private val owner: SyncOwner,
    ) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            if (!tokenStore.observeIsLoggedIn().first()) return Result.success()
            val userId = owner.resolve() ?: return Result.retry()
            val stillPending = processor.processQueuedOps(userId, { owner.userId.first() == userId })
            return if (stillPending) Result.retry() else Result.success()
        }
    }
