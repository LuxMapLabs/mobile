package com.luxmap.feature.workorder.repairfixture.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class RepairFixtureDao {
    @Query(
        "SELECT * FROM local_repair_fixture_change WHERE ownerUserId = :owner AND workOrderId = :workOrderId " +
            "ORDER BY poleId",
    )
    abstract fun observe(
        owner: String,
        workOrderId: String,
    ): Flow<List<LocalRepairFixtureChangeEntity>>

    @Query(
        "SELECT * FROM local_repair_fixture_change WHERE ownerUserId = :owner AND workOrderId = :workOrderId " +
            "ORDER BY poleId",
    )
    abstract suspend fun all(
        owner: String,
        workOrderId: String,
    ): List<LocalRepairFixtureChangeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(row: LocalRepairFixtureChangeEntity)

    @Query(
        "DELETE FROM local_repair_fixture_change WHERE ownerUserId = :owner AND workOrderId = :workOrderId " +
            "AND poleId = :poleId",
    )
    abstract suspend fun delete(
        owner: String,
        workOrderId: String,
        poleId: String,
    )

    @Query("DELETE FROM local_repair_fixture_change WHERE ownerUserId = :owner AND workOrderId = :workOrderId")
    abstract suspend fun deleteAll(
        owner: String,
        workOrderId: String,
    )

    @Query(
        "UPDATE local_repair_fixture_change SET serverErrorCode = :code " +
            "WHERE ownerUserId = :owner AND workOrderId = :workOrderId AND poleId IN (:poleIds)",
    )
    abstract suspend fun markError(
        owner: String,
        workOrderId: String,
        poleIds: List<String>,
        code: String,
    )

    @Query(
        "UPDATE local_repair_fixture_change SET submitted = 1 " +
            "WHERE ownerUserId = :owner AND workOrderId = :workOrderId",
    )
    abstract suspend fun markSubmitted(
        owner: String,
        workOrderId: String,
    )

    @Transaction
    open suspend fun replaceWhen(
        owner: String,
        workOrderId: String,
        rows: List<LocalRepairFixtureChangeEntity>,
        condition: (List<LocalRepairFixtureChangeEntity>) -> Boolean,
    ): Boolean {
        if (!condition(all(owner, workOrderId))) return false
        deleteAll(owner, workOrderId)
        rows.forEach { upsert(it) }
        return true
    }
}
