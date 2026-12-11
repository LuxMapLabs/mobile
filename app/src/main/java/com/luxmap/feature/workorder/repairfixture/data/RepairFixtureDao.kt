package com.luxmap.feature.workorder.repairfixture.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RepairFixtureDao {
    @Query(
        "SELECT * FROM local_repair_fixture_change WHERE ownerUserId = :owner AND workOrderId = :workOrderId " +
            "ORDER BY poleId",
    )
    fun observe(
        owner: String,
        workOrderId: String,
    ): Flow<List<LocalRepairFixtureChangeEntity>>

    @Query(
        "SELECT * FROM local_repair_fixture_change WHERE ownerUserId = :owner AND workOrderId = :workOrderId " +
            "ORDER BY poleId",
    )
    suspend fun all(
        owner: String,
        workOrderId: String,
    ): List<LocalRepairFixtureChangeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: LocalRepairFixtureChangeEntity)

    @Query(
        "DELETE FROM local_repair_fixture_change WHERE ownerUserId = :owner AND workOrderId = :workOrderId " +
            "AND poleId = :poleId",
    )
    suspend fun delete(
        owner: String,
        workOrderId: String,
        poleId: String,
    )

    @Query(
        "UPDATE local_repair_fixture_change SET serverErrorCode = :code " +
            "WHERE workOrderId = :workOrderId AND poleId IN (:poleIds)",
    )
    suspend fun markError(
        workOrderId: String,
        poleIds: List<String>,
        code: String,
    )
}
