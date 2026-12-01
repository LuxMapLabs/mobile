package com.luxmap.core.sync

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Dao
interface SyncQueueDao {
    @Insert
    suspend fun insert(row: SyncQueueEntity): Long

    // These ops can resume after a worker interruption: the API deduplicates their client operation IDs
    // (uploads, lux readings), ignores a repeated review, and the handlers of a repeated start or
    // completion read the order back when the server answers 409.
    @Query(
        "SELECT * FROM sync_queue WHERE (:owner IS NULL OR ownerUserId IS NULL OR ownerUserId = :owner) AND " +
            "(status = 'queued' OR " +
            "(status = 'syncing' AND opType IN (" +
            "'upload_work_order_evidence', 'upload_pole_photo', 'upload_pole_video', " +
            "'upload_lux_reading', 'submit_pole_photo_review', 'start_work_order', 'complete_work_order'))) " +
            "ORDER BY createdAt ASC, id ASC",
    )
    suspend fun queuedRows(owner: String? = null): List<SyncQueueEntity>

    @Query(
        "UPDATE local_work_order_completion SET submitStatus = " +
            "(SELECT status FROM sync_queue WHERE clientOpId = local_work_order_completion.clientOpId " +
            "AND opType = 'complete_work_order' ORDER BY id DESC LIMIT 1) " +
            "WHERE submitStatus = 'pending' AND " +
            "(SELECT status FROM sync_queue WHERE clientOpId = local_work_order_completion.clientOpId " +
            "AND opType = 'complete_work_order' ORDER BY id DESC LIMIT 1) IN ('failed', 'conflict')",
    )
    suspend fun reconcileCompletions()

    @Query(
        "DELETE FROM local_work_order_completion WHERE submitStatus = 'pending' " +
            "AND clientOpId NOT IN (SELECT clientOpId FROM sync_queue)",
    )
    suspend fun clearOrphanCompletions()

    @Query("UPDATE sync_queue SET ownerUserId = :owner WHERE ownerUserId IS NULL")
    suspend fun claimUnowned(owner: String)

    @Query(
        "SELECT COUNT(*) FROM sync_queue WHERE status IN ('queued', 'syncing') AND " +
            "(:owner IS NULL OR ownerUserId IS NULL OR ownerUserId = :owner)",
    )
    fun observePendingCount(owner: String? = null): Flow<Int>

    @Query(
        "SELECT COUNT(*) FROM sync_queue WHERE status IN ('failed', 'conflict') AND " +
            "(:owner IS NULL OR ownerUserId IS NULL OR ownerUserId = :owner)",
    )
    fun observeErrorCount(owner: String? = null): Flow<Int>

    @Query(
        "SELECT MAX(updatedAt) FROM sync_queue WHERE status = 'done' AND " +
            "(:owner IS NULL OR ownerUserId IS NULL OR ownerUserId = :owner)",
    )
    fun observeLastSyncedAt(owner: String? = null): Flow<Instant?>

    @Query("SELECT * FROM sync_queue WHERE clientOpId LIKE :sessionIdPrefix ORDER BY createdAt ASC, id ASC")
    fun observeOpsForSession(sessionIdPrefix: String): Flow<List<SyncQueueEntity>>

    @Query("SELECT * FROM sync_queue WHERE clientOpId IN (:clientOpIds)")
    fun observeStatusesFor(clientOpIds: List<String>): Flow<List<SyncQueueEntity>>

    @Query(
        "SELECT status FROM sync_queue WHERE clientOpId = :clientOpId AND " +
            "(:owner IS NULL OR ownerUserId IS NULL OR ownerUserId = :owner) ORDER BY id DESC LIMIT 1",
    )
    suspend fun statusOf(
        clientOpId: String,
        owner: String? = null,
    ): String?

    @Query(
        "UPDATE sync_queue SET status = 'queued', attemptCount = 0, lastError = NULL, updatedAt = :now, " +
            "ownerUserId = COALESCE(:owner, ownerUserId) WHERE clientOpId = :clientOpId AND " +
            "(status NOT IN ('queued', 'syncing') OR (:owner IS NOT NULL AND ownerUserId != :owner))",
    )
    suspend fun requeue(
        clientOpId: String,
        owner: String?,
        now: Instant,
    )

    @Query("UPDATE sync_queue SET status = 'done', lastError = NULL, updatedAt = :now WHERE clientOpId = :clientOpId")
    suspend fun markDone(
        clientOpId: String,
        now: Instant,
    )

    @Query(
        "SELECT clientOpId FROM sync_queue WHERE dependsOnClientOpId IN (:clientOpIds) " +
            "AND status = 'failed' AND lastError = '$DEPENDENCY_FAILED'",
    )
    suspend fun blockedBy(clientOpIds: List<String>): List<String>

    @Query(
        "UPDATE local_work_order_completion SET submitStatus = 'pending' " +
            "WHERE submitStatus = 'failed' AND clientOpId IN (:clientOpIds)",
    )
    suspend fun markCompletionsPending(clientOpIds: List<String>)

    @Transaction
    suspend fun releaseBlockedBy(
        clientOpId: String,
        now: Instant,
    ) {
        var parents = listOf(clientOpId)
        while (parents.isNotEmpty()) {
            val blocked = blockedBy(parents)
            resetFailedOps(blocked, now)
            markCompletionsPending(blocked)
            parents = blocked
        }
    }

    // Only resets 'failed' rows, never 'conflict' - a conflict must stay for a human to resolve,
    // not get silently retried.
    @Query(
        "UPDATE sync_queue SET status = 'queued', attemptCount = 0, lastError = null, updatedAt = :updatedAt " +
            "WHERE clientOpId IN (:clientOpIds) AND status = 'failed'",
    )
    suspend fun resetFailedOps(
        clientOpIds: List<String>,
        updatedAt: Instant,
    )

    @Query(
        "UPDATE sync_queue SET status = :status, attemptCount = :attemptCount, lastError = :lastError, " +
            "updatedAt = :updatedAt WHERE id = :id",
    )
    suspend fun updateStatus(
        id: Long,
        status: String,
        attemptCount: Int,
        lastError: String?,
        updatedAt: Instant,
    )
}
