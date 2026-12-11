package com.luxmap.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.luxmap.feature.workorder.repairfixture.data.LocalRepairFixtureChangeEntity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Migration42To43Test {
    @Test
    fun upgrade_keeps_cached_poles_and_adds_the_fixture_declaration_table() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val name = "migration-42-43-test.db"
            context.deleteDatabase(name)
            Room.databaseBuilder(context, AppDatabase::class.java, name).build().apply {
                openHelper.writableDatabase
                close()
            }
            SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use {
                it.execSQL("DROP TABLE local_repair_fixture_change")
                it.execSQL("DROP TABLE local_pole_list_item")
                it.execSQL(
                    "CREATE TABLE local_pole_list_item (workOrderId TEXT NOT NULL, poleId TEXT NOT NULL, " +
                        "position INTEGER, lat REAL, lng REAL, fixtureStatus TEXT NOT NULL, segmentId TEXT, " +
                        "note TEXT, fixtureType TEXT, lampWatt INTEGER, lampCount INTEGER, fixtureCount INTEGER, " +
                        "nearSensitivePoi INTEGER, externalRef TEXT, segmentExternalRef TEXT, segmentName TEXT, " +
                        "PRIMARY KEY(workOrderId, poleId))",
                )
                it.execSQL(
                    "INSERT INTO local_pole_list_item (workOrderId, poleId, position, fixtureStatus, lampWatt) " +
                        "VALUES ('WO-1', 'P-1', 1, 'out', 100)",
                )
                it.version = 42
            }
            val after =
                Room.databaseBuilder(context, AppDatabase::class.java, name)
                    .addMigrations(*chainToLatest(MIGRATION_42_43))
                    .build()
            val pole = after.poleListCacheDao().byWorkOrder("WO-1").single()
            assertEquals(100, pole.lampWatt)
            assertNull(pole.fixtureId)
            assertNull(pole.warrantyExpiry)
            val row =
                LocalRepairFixtureChangeEntity(
                    ownerUserId = "U",
                    workOrderId = "WO-1",
                    poleId = "P-1",
                    action = "not_fixed",
                    replacedOn = null,
                    manufacturer = "",
                    lampModel = "",
                    lampCode = "",
                    lampWatt = null,
                    lampCount = null,
                    warrantyMonths = null,
                    labelPhotoMissingReason = "",
                    note = "Thiếu xe nâng",
                    serverErrorCode = null,
                )
            after.repairFixtureDao().upsert(row)
            assertEquals(listOf(row), after.repairFixtureDao().all("U", "WO-1"))
            after.close()
            context.deleteDatabase(name)
        }
}
