package com.luxmap.core.sync

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Dao
interface SyncQueueDao {
    @Insert
    suspend fun insert(row: SyncQueueEntity): Long

    // These ops can resume after a worker interruption: the API deduplicates their client operation IDs
    // (uploads, lux readings), ignores a repeated review, and a repeated start is resolved by the handler.
    @Query(
        "SELECT * FROM sync_queue WHERE status = 'queued' OR " +
            "(status = 'syncing' AND opType IN (" +
            "'upload_work_order_evidence', 'upload_pole_photo', 'upload_pole_video', " +
            "'upload_lux_reading', 'submit_pole_photo_review', 'start_work_order')) OR " +
            "(status = 'syncing' AND opType = 'complete_work_order' AND clientOpId IN (" +
            "SELECT completion.clientOpId FROM local_work_order_completion AS completion " +
            "INNER JOIN local_pole_gps_order AS gps ON gps.workOrderId = completion.workOrderId)) " +
            "ORDER BY createdAt ASC, id ASC",
    )
    suspend fun queuedRows(): List<SyncQueueEntity>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status IN ('queued', 'syncing')")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status IN ('failed', 'conflict')")
    fun observeErrorCount(): Flow<Int>

    @Query("SELECT MAX(updatedAt) FROM sync_queue WHERE status = 'done'")
    fun observeLastSyncedAt(): Flow<Instant?>

    @Query("SELECT * FROM sync_queue WHERE clientOpId LIKE :sessionIdPrefix ORDER BY createdAt ASC, id ASC")
    fun observeOpsForSession(sessionIdPrefix: String): Flow<List<SyncQueueEntity>>

    @Query("SELECT * FROM sync_queue WHERE clientOpId IN (:clientOpIds)")
    fun observeStatusesFor(clientOpIds: List<String>): Flow<List<SyncQueueEntity>>

    @Query("SELECT status FROM sync_queue WHERE clientOpId = :clientOpId LIMIT 1")
    suspend fun statusOf(clientOpId: String): String?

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
