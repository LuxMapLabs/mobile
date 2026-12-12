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
class Migration43To44Test {
    @Test
    fun upgrade_keeps_photos_and_leaves_them_without_an_asset() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val name = "migration-43-44-test.db"
            context.deleteDatabase(name)
            Room.databaseBuilder(context, AppDatabase::class.java, name).build().apply {
                openHelper.writableDatabase
                close()
            }
            SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use {
                it.execSQL("DROP TABLE local_work_order_evidence")
                it.execSQL(
                    "CREATE TABLE local_work_order_evidence (clientOpId TEXT NOT NULL, workOrderId TEXT NOT NULL, " +
                        "kind TEXT NOT NULL, filePath TEXT NOT NULL, capturedAt INTEGER NOT NULL, lat REAL NOT NULL, " +
                        "lng REAL NOT NULL, uploadStatus TEXT NOT NULL, poleId TEXT, PRIMARY KEY(clientOpId))",
                )
                it.execSQL(
                    "INSERT INTO local_work_order_evidence VALUES " +
                        "('OP-1', 'WO-1', 'observation', '/f', 0, 10.0, 106.0, 'draft', NULL)",
                )
                it.version = 43
            }
            val after =
                Room.databaseBuilder(context, AppDatabase::class.java, name)
                    .addMigrations(*chainToLatest(MIGRATION_43_44))
                    .build()
            val photo = after.workOrderCompletionDao().evidenceByClientOpId("OP-1")!!
            assertEquals("draft", photo.uploadStatus)
            assertNull(photo.assetKind)
            assertNull(photo.assetId)
            after.close()
        }
}
