package com.luxmap.feature.survey.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.luxmap.core.sync.SyncQueueEntity
import com.luxmap.feature.survey.data.entity.LocalLuxReadingEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LuxReadingDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(reading: LocalLuxReadingEntity)

    @Insert
    suspend fun insertOperation(operation: SyncQueueEntity)

    @Transaction
    suspend fun stage(
        reading: LocalLuxReadingEntity,
        operation: SyncQueueEntity,
    ) {
        insert(reading)
        insertOperation(operation)
    }

    @Query("UPDATE local_lux_reading SET waiverReason = :reason WHERE photoId = :photoId")
    suspend fun waive(
        photoId: String,
        reason: String,
    )

    @Query("SELECT * FROM local_lux_reading WHERE clientOpId = :clientOpId LIMIT 1")
    suspend fun byId(clientOpId: String): LocalLuxReadingEntity?

    @Query("UPDATE local_lux_reading SET serverLuxId = :serverLuxId WHERE clientOpId = :clientOpId")
    suspend fun updateServerLuxId(
        clientOpId: String,
        serverLuxId: String,
    )

    @Query("SELECT * FROM local_lux_reading WHERE workOrderId = :workOrderId ORDER BY measuredAt DESC, rowid DESC")
    fun observeByWorkOrder(workOrderId: String): Flow<List<LocalLuxReadingEntity>>
}
