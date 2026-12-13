package com.luxmap.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Migration41To42Test {
    @Test
    fun upgrade_keeps_pole_measurements_and_accepts_one_without_a_position() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val name = "migration-41-42-test.db"
            context.deleteDatabase(name)
            Room.databaseBuilder(context, AppDatabase::class.java, name).build().apply {
                openHelper.writableDatabase
                close()
            }
            SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use {
                it.execSQL("DROP TABLE local_pole_gps_measurement")
                it.execSQL(
                    "CREATE TABLE local_pole_gps_measurement (workOrderId TEXT NOT NULL, poleId TEXT NOT NULL, " +
                        "lat REAL NOT NULL, lng REAL NOT NULL, accuracyM REAL, capturedAt INTEGER NOT NULL, " +
                        "source TEXT NOT NULL, photoFilePath TEXT, evidenceClientOpId TEXT, " +
                        "evidenceUploadStatus TEXT, observedLampState TEXT, PRIMARY KEY(workOrderId, poleId))",
                )
                it.execSQL(
                    "INSERT INTO local_pole_gps_measurement VALUES " +
                        "('WO-1', 'P-1', 10.5, 106.5, 3.0, 1000, 'device', '/photo.jpg', 'E', 'queued', 'off')",
                )
                it.version = 41
            }
            val after =
                Room.databaseBuilder(context, AppDatabase::class.java, name)
                    .addMigrations(*chainToLatest(MIGRATION_41_42))
                    .build()
            try {
                val row = after.poleGpsDao().measurements("WO-1").single()
                assertEquals(10.5, row.lat!!, 0.0)
                assertEquals(3.0, row.accuracyM!!, 0.0)
                assertEquals("/photo.jpg", row.photoFilePath)
                assertEquals("E", row.evidenceClientOpId)
                assertEquals("queued", row.evidenceUploadStatus)
                assertEquals("off", row.observedLampState)
                assertFalse(row.keepPosition)
                after.openHelper.writableDatabase.execSQL(
                    "INSERT INTO local_pole_gps_measurement (workOrderId, poleId, lat, lng, accuracyM, capturedAt, " +
                        "source, observedLampState) VALUES ('WO-1', 'P-2', NULL, NULL, NULL, 2000, 'server', 'on')",
                )
                val lampOnly = after.poleGpsDao().measurements("WO-1").single { it.poleId == "P-2" }
                assertNull(lampOnly.lat)
                assertNull(lampOnly.lng)
            } finally {
                after.close()
                context.deleteDatabase(name)
            }
        }
}
