package com.luxmap.core.offline

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OfflineSnapshotDao {
    @Query("SELECT * FROM local_offline_snapshot WHERE `key` = :key LIMIT 1")
    suspend fun get(key: String): LocalOfflineSnapshotEntity?

    @Query("SELECT * FROM local_offline_snapshot WHERE `key` = :key LIMIT 1")
    fun observe(key: String): Flow<LocalOfflineSnapshotEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(snapshot: LocalOfflineSnapshotEntity)

    @Query("DELETE FROM local_offline_snapshot WHERE `key` = :key")
    suspend fun remove(key: String)

    @Query("DELETE FROM local_offline_snapshot")
    suspend fun clear()
}
