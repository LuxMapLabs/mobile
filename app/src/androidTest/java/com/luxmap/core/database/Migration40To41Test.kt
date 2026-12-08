package com.luxmap.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.luxmap.feature.survey.data.entity.LocalLuxReadingEntity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class Migration40To41Test {
    @Test
    fun upgradingPreservesReadingsAndStoresWaiverReason() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val name = "migration-40-41-test.db"
            context.deleteDatabase(name)
            val old = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
            old.luxReadingDao().insert(
                LocalLuxReadingEntity(
                    "L1", "W1", "P1", "PH1", Instant.EPOCH, 12.0, "ESP32C3_LUX", "field",
                    createdAt = Instant.EPOCH,
                ),
            )
            old.close()
            SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use {
                it.execSQL("ALTER TABLE local_lux_reading DROP COLUMN waiverReason")
                it.version = 40
            }
            val upgraded =
                Room.databaseBuilder(context, AppDatabase::class.java, name)
                    .addMigrations(*chainToLatest(MIGRATION_40_41)).build()
            try {
                assertEquals(12.0, upgraded.luxReadingDao().byId("L1")!!.luxValue, 0.0)
                assertNull(upgraded.luxReadingDao().byId("L1")!!.waiverReason)
                upgraded.luxReadingDao().waive("PH1", "Meter connection failed")
                assertEquals("Meter connection failed", upgraded.luxReadingDao().byId("L1")!!.waiverReason)
            } finally {
                upgraded.close()
                context.deleteDatabase(name)
            }
        }
}
