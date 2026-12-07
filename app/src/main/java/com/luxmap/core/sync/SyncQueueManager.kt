package com.luxmap.core.sync

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class SyncQueueManager
    @Inject
    constructor(
        private val dao: SyncQueueDao,
        private val syncTrigger: SyncTrigger,
        private val owner: SyncOwner = NoSyncOwner,
    ) {
        val pendingCount: Flow<Int> = owner.userId.flatMapLatest { dao.observePendingCount(it) }
        val errorCount: Flow<Int> = owner.userId.flatMapLatest { dao.observeErrorCount(it) }
        val lastSyncedAt: Flow<Instant?> = owner.userId.flatMapLatest { dao.observeLastSyncedAt(it) }

        // A work order started without signal has a queued start op (see StartWorkOrderSyncHandler).
        // Everything else sent for that order - photos, lux readings, evidence, the completion -
        // must wait for it, or the server refuses it as not in progress. Returns that op's
        // clientOpId to pass as dependsOnClientOpId, or null once the start has gone through.
        suspend fun pendingStartOf(workOrderId: String): String? {
            val opId = startOpId(workOrderId)
            val status = startStatusOf(workOrderId)
            return opId.takeIf { status != null && status != "done" }
        }

        suspend fun startStatusOf(workOrderId: String): String? =
            dao.statusOf(startOpId(workOrderId), owner.userId.first())

        // Reuses the row of an earlier start that failed, so whatever waits for it is sent as well.
        suspend fun startOffline(
            workOrderId: String,
            payloadJson: String,
        ) {
            val opId = startOpId(workOrderId)
            if (dao.statusOf(opId) == null) return enqueue(START_WORK_ORDER_OP, payloadJson, opId)
            val now = Instant.now()
            dao.requeue(opId, owner.resolve(), now)
            dao.releaseBlockedBy(opId, now)
            triggerSync()
        }

        suspend fun confirmStart(workOrderId: String) {
            val opId = startOpId(workOrderId)
            if (dao.statusOf(opId) !in setOf("failed", "queued")) return
            val now = Instant.now()
            dao.markDone(opId, now)
            dao.releaseBlockedBy(opId, now)
            triggerSync()
        }

        // Suspends until the offline start of this work order has reached the server or been refused.
        suspend fun awaitStartSent(workOrderId: String) {
            dao.observeStatusesFor(listOf(startOpId(workOrderId))).first { rows ->
                rows.none { it.status == "queued" || it.status == "syncing" }
            }
        }

        suspend fun triggerSync() {
            owner.resolve()?.let { dao.claimUnowned(it) }
            syncTrigger.triggerNow()
        }

        // Sends what is waiting each time the device comes online, so an app opened with signal, or signal
        // coming back, does not wait for the next retry or the 15-minute periodic pass.
        suspend fun syncWhenOnline(
            isOnline: Flow<Boolean>,
            isLoggedIn: Flow<Boolean>,
        ) {
            val ready = combine(isOnline, isLoggedIn) { online, loggedIn -> online && loggedIn }
            ready.distinctUntilChanged().filter { it }.collect {
                owner.resolve()
                if (pendingCount.first() > 0) triggerSync()
            }
        }

        suspend fun enqueue(
            opType: String,
            payloadJson: String,
            clientOpId: String,
            dependsOnClientOpId: String? = null,
        ) {
            dao.insert(queuedOperation(opType, payloadJson, clientOpId, dependsOnClientOpId))
            triggerSync()
        }

        internal suspend fun queuedOperation(
            opType: String,
            payloadJson: String,
            clientOpId: String,
            dependsOnClientOpId: String?,
        ): SyncQueueEntity {
            val now = Instant.now()
            return SyncQueueEntity(
                clientOpId = clientOpId,
                opType = opType,
                payloadJson = payloadJson,
                dependsOnClientOpId = dependsOnClientOpId,
                status = "queued",
                createdAt = now,
                updatedAt = now,
                ownerUserId = owner.resolve(),
            )
        }

        companion object {
            const val START_WORK_ORDER_OP = "start_work_order"

            fun startOpId(workOrderId: String) = "start:$workOrderId"
        }
    }
