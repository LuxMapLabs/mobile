package com.luxmap.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Migration36To37Test {
    @Test
    fun upgrade_keeps_cached_poles_and_leaves_the_codes_empty() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val name = "migration-36-37-test.db"
            context.deleteDatabase(name)
            Room.databaseBuilder(context, AppDatabase::class.java, name).build().apply {
                openHelper.writableDatabase
                close()
            }
            SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use {
                it.execSQL("DROP TABLE local_pole_list_item")
                it.execSQL(
                    "CREATE TABLE local_pole_list_item (workOrderId TEXT NOT NULL, poleId TEXT NOT NULL, " +
                        "position INTEGER, lat REAL, lng REAL, fixtureStatus TEXT NOT NULL, segmentId TEXT, " +
                        "note TEXT, fixtureType TEXT, lampWatt INTEGER, lampCount INTEGER, fixtureCount INTEGER, " +
                        "nearSensitivePoi INTEGER, PRIMARY KEY(workOrderId, poleId))",
                )
                it.execSQL(
                    "INSERT INTO local_pole_list_item VALUES " +
                        "('WO-1', 'POLE-1', 3, 10.5, 106.5, 'normal', 'SEG-1', NULL, NULL, NULL, NULL, NULL, NULL)",
                )
                it.version = 36
            }
            val after =
                Room.databaseBuilder(context, AppDatabase::class.java, name)
                    .addMigrations(*chainToLatest(MIGRATION_36_37))
                    .build()
            val row = after.poleListCacheDao().byWorkOrder("WO-1").single()
            assertEquals("POLE-1", row.poleId)
            assertEquals("SEG-1", row.segmentId)
            assertNull(row.externalRef)
            assertNull(row.segmentExternalRef)
            assertNull(row.segmentName)
            after.close()
            context.deleteDatabase(name)
        }
}
