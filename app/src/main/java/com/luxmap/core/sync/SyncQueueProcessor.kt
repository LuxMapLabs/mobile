package com.luxmap.core.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

// Singleton so every caller shares the same Mutex - an unscoped instance per injection site would
// give each caller its own lock, which would not stop two callers from draining sync_queue at
// the same time.
@Singleton
class SyncQueueProcessor
    @Inject
    constructor(
        private val dao: SyncQueueDao,
        private val handlers: Set<@JvmSuppressWildcards SyncOpHandler>,
    ) {
        private val mutex = Mutex()

        suspend fun processQueuedOps(
            owner: String? = null,
            isStillOwner: suspend () -> Boolean = { true },
            onRowProgress: suspend (clientOpId: String, bytesSent: Long, totalBytes: Long) -> Unit = { _, _, _ -> },
        ): Boolean =
            mutex.withLock {
                owner?.let { dao.claimUnowned(it) }
                dao.clearOrphanCompletions()
                dao.reconcileCompletions()
                var stillPending = false
                val seenRowIds = mutableSetOf<Long>()
                while (true) {
                    val newRows = dao.queuedRows(owner).filter { seenRowIds.add(it.id) }
                    if (newRows.isEmpty()) break
                    if (processRows(newRows, isStillOwner, onRowProgress)) stillPending = true
                }
                dao.reconcileCompletions()
                stillPending
            }

        private suspend fun processRows(
            rows: List<SyncQueueEntity>,
            isStillOwner: suspend () -> Boolean,
            onRowProgress: suspend (clientOpId: String, bytesSent: Long, totalBytes: Long) -> Unit,
        ): Boolean {
            var stillPending = false
            for (row in rows) {
                if (!isStillOwner()) return stillPending
                if (row.dependsOnClientOpId != null) {
                    when (dao.statusOf(row.dependsOnClientOpId)) {
                        "done" -> Unit
                        "failed", "conflict" ->
                            dao.updateStatus(
                                row.id,
                                "failed",
                                row.attemptCount,
                                DEPENDENCY_FAILED,
                                Instant.now(),
                            )
                        else -> stillPending = true
                    }
                    if (dao.statusOf(row.dependsOnClientOpId) != "done") continue
                }

                if (row.attemptCount >= MAX_ATTEMPTS) {
                    dao.updateStatus(row.id, "failed", row.attemptCount, SYNC_ATTEMPTS_EXHAUSTED, Instant.now())
                    continue
                }

                val handler = handlers.firstOrNull { it.opType == row.opType }
                if (handler == null) {
                    dao.updateStatus(
                        row.id,
                        "failed",
                        row.attemptCount,
                        "No handler for ${row.opType}",
                        Instant.now(),
                    )
                    continue
                }

                dao.updateStatus(row.id, "syncing", row.attemptCount, null, Instant.now())
                val result =
                    try {
                        handler.handle(row.payloadJson) { sent, total -> onRowProgress(row.clientOpId, sent, total) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        dao.updateStatus(
                            row.id,
                            "queued",
                            row.attemptCount + 1,
                            "${e.javaClass.simpleName}: ${e.message}",
                            Instant.now(),
                        )
                        stillPending = true
                        continue
                    }
                when (result) {
                    is SyncOpResult.Done -> dao.updateStatus(row.id, "done", row.attemptCount, null, Instant.now())
                    is SyncOpResult.RetryLater -> {
                        dao.updateStatus(row.id, "queued", row.attemptCount + 1, null, Instant.now())
                        stillPending = true
                    }
                    is SyncOpResult.Unavailable, is SyncOpResult.WaitingForDependency -> {
                        dao.updateStatus(row.id, "queued", row.attemptCount, null, Instant.now())
                        stillPending = true
                    }
                    is SyncOpResult.Failed ->
                        dao.updateStatus(row.id, "failed", row.attemptCount, result.message, Instant.now())
                    is SyncOpResult.Conflict ->
                        dao.updateStatus(row.id, "conflict", row.attemptCount, result.message, Instant.now())
                }
            }
            return stillPending
        }

        companion object {
            const val MAX_ATTEMPTS = 8
        }
    }
