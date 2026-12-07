package com.luxmap.core.database

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyncQueueOwnerMigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "owner-migration-test.db"

    @After
    fun tearDown() {
        context.deleteDatabase(name)
    }

    @Test
    fun upgradingKeepsEveryQueuedReportAndOpensWithRoom() =
        runTest {
            context.deleteDatabase(name)
            Room.databaseBuilder(context, AppDatabase::class.java, name).build().apply {
                openHelper.writableDatabase
                close()
            }
            downgradeTo37()

            val db =
                Room.databaseBuilder(context, AppDatabase::class.java, name)
                    .addMigrations(*chainToLatest(MIGRATION_37_38))
                    .build()
            val row = db.syncQueueDao().queuedRows().single()
            db.close()

            assertEquals("COMP-1", row.clientOpId)
            assertNull(row.ownerUserId)
        }

    private fun downgradeTo37() {
        val callback =
            object : SupportSQLiteOpenHelper.Callback(DATABASE_VERSION) {
                override fun onCreate(db: SupportSQLiteDatabase) = Unit

                override fun onUpgrade(
                    db: SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int,
                ) = Unit
            }
        val config = SupportSQLiteOpenHelper.Configuration.builder(context).name(name).callback(callback).build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val db = helper.writableDatabase
        db.execSQL("DROP TABLE sync_queue")
        db.execSQL(
            "CREATE TABLE sync_queue (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, clientOpId TEXT NOT NULL, " +
                "opType TEXT NOT NULL, payloadJson TEXT NOT NULL, dependsOnClientOpId TEXT, status TEXT NOT NULL, " +
                "attemptCount INTEGER NOT NULL, lastError TEXT, createdAt INTEGER NOT NULL, " +
                "updatedAt INTEGER NOT NULL)",
        )
        db.execSQL(
            "INSERT INTO sync_queue VALUES " +
                "(1, 'COMP-1', 'complete_work_order', '{}', NULL, 'queued', 0, NULL, 1, 1)",
        )
        db.version = 37
        helper.close()
    }
}
