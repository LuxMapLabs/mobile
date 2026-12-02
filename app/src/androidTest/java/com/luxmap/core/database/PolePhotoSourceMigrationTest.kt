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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PolePhotoSourceMigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "pole-photo-source-migration-test.db"

    @After
    fun tearDown() {
        context.deleteDatabase(name)
    }

    @Test
    fun upgradingKeepsEveryPhotoAndDefaultsTheNewColumns() =
        runTest {
            context.deleteDatabase(name)
            Room.databaseBuilder(context, AppDatabase::class.java, name).build().apply {
                openHelper.writableDatabase
                close()
            }
            downgradeTo38()

            val db =
                Room.databaseBuilder(context, AppDatabase::class.java, name)
                    .addMigrations(*chainToLatest(MIGRATION_38_39, MIGRATION_39_40))
                    .build()
            val photo = db.polePhotoDao().byId("PHOTO-1")
            db.close()

            assertEquals("POLE-1", photo?.poleId)
            assertEquals("on", photo?.engineerObservation)
            assertNull(photo?.fileCapturedAt)
            assertFalse(photo?.locationFromDevice ?: true)
            assertFalse(photo?.observedAfterAi ?: true)
            assertFalse(photo?.aiComparisonAcknowledged ?: true)
        }

    private fun downgradeTo38() {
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
        db.execSQL("DROP TABLE local_pole_photo")
        db.execSQL(
            "CREATE TABLE local_pole_photo (photoId TEXT NOT NULL, workOrderId TEXT NOT NULL, poleId TEXT NOT NULL, " +
                "filePath TEXT NOT NULL, capturedAt INTEGER NOT NULL, lat REAL NOT NULL, lng REAL NOT NULL, " +
                "serverPhotoId TEXT, aiStatus TEXT, cvState TEXT, confidence REAL, modelVersion TEXT, " +
                "analyzedAt INTEGER, finalCvState TEXT, reviewNote TEXT, reviewedBy TEXT, reviewedAt INTEGER, " +
                "decision TEXT, decisionNote TEXT, decidedBy TEXT, decidedAt INTEGER, draftFinalCvState TEXT, " +
                "draftReviewNote TEXT, videoUrl TEXT, mediaType TEXT NOT NULL, engineerObservation TEXT, " +
                "PRIMARY KEY(photoId))",
        )
        db.execSQL(
            "INSERT INTO local_pole_photo (photoId, workOrderId, poleId, filePath, capturedAt, lat, lng, " +
                "mediaType, engineerObservation) " +
                "VALUES ('PHOTO-1', 'WO-1', 'POLE-1', '/data/photo.jpg', 1, 10.97, 106.49, 'photo', 'on')",
        )
        db.version = 38
        helper.close()
    }
}
