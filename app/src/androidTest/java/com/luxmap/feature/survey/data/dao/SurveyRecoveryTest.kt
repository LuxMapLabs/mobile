package com.luxmap.feature.survey.data.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.luxmap.core.database.AppDatabase
import com.luxmap.core.sync.SYNC_ATTEMPTS_EXHAUSTED
import com.luxmap.core.sync.SyncQueueEntity
import com.luxmap.feature.survey.data.entity.LocalPolePhotoEntity
import com.luxmap.feature.survey.data.entity.LocalSurveyPoleSkipEntity
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.sync.CompletionSyncPayload
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class SurveyRecoveryTest {
    private lateinit var database: AppDatabase
    private val now = Instant.parse("2026-12-01T05:39:00Z")

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun photo(
        id: String,
        poleId: String,
        serverId: String? = null,
    ) = database.polePhotoDao().insert(
        LocalPolePhotoEntity(
            photoId = id,
            workOrderId = "WO-1",
            poleId = poleId,
            filePath = "/x/$id.jpg",
            capturedAt = now,
            lat = 10.0,
            lng = 106.0,
            serverPhotoId = serverId,
            engineerObservation = "off",
            draftFinalCvState = if (serverId == null) "off" else null,
        ),
    )

    private suspend fun op(
        id: String,
        type: String,
        status: String,
        error: String? = null,
        payload: String = "{}",
        dependsOn: String? = null,
    ) = database.syncQueueDao().insert(
        SyncQueueEntity(
            clientOpId = id,
            opType = type,
            payloadJson = payload,
            dependsOnClientOpId = dependsOn,
            status = status,
            attemptCount = 0,
            lastError = error,
            createdAt = now,
            updatedAt = now,
        ),
    )

    private suspend fun completion(status: String) =
        database.workOrderCompletionDao().insertOrReplaceCompletion(
            LocalWorkOrderCompletionEntity(
                workOrderId = "WO-1",
                reportNote = "note",
                materialsUsed = null,
                faultOutcomesJson = null,
                clientOpId = "complete",
                submitStatus = status,
            ),
        )

    private suspend fun seedRejectedSurvey() {
        photo("good", "POLE-1", serverId = "PPH-1")
        photo("bad", "POLE-2")
        op("good", "upload_pole_photo", "done")
        op("good:review", "submit_pole_photo_review", "done")
        op("bad", "upload_pole_photo", "conflict", "POLE_LOCATION_REQUIRED")
        op("bad:review", "submit_pole_photo_review", "failed", "Dependency op failed")
        val payload =
            CompletionSyncPayload(
                "WO-1",
                poleReviewClientOpIds = listOf("good:review", "bad:review"),
                poleMediaClientOpIds = listOf("good", "bad"),
            )
        op("complete", "complete_work_order", "failed", "Pole media upload failed: bad", Json.encodeToString(payload))
        completion("failed")
    }

    @Test
    fun aSurveyBlockedByARejectedPhotoCanBeReopenedSkippedAndSentAgain() =
        runTest {
            seedRejectedSurvey()
            val orders = database.workOrderCompletionDao()
            val photos = database.polePhotoDao()
            val queue = database.syncQueueDao()

            assertTrue(orders.reopenFailedSurvey("WO-1"))
            assertNull(orders.completionByWorkOrderId("WO-1"))
            assertNull(queue.statusOf("complete"))
            assertNull(queue.statusOf("bad:review"))
            assertEquals("done", queue.statusOf("good:review"))
            assertEquals("conflict", queue.statusOf("bad"))

            val dropped =
                photos.skipAndDropRejectedMedia(LocalSurveyPoleSkipEntity("WO-1", "POLE-2", "Cột chưa có vị trí", now))

            assertEquals(listOf("bad"), dropped.map { it.photoId })
            assertNull(queue.statusOf("bad"))
            assertEquals(listOf("good"), orders.latestPoleMediaIds("WO-1"))
            assertTrue(orders.pendingLatestPoleReviewIds("WO-1").isEmpty())
            assertEquals(listOf("POLE-2"), photos.observeSkips("WO-1").first().map { it.poleId })
        }

    @Test
    fun reopeningRetriesUploadsThatOnlyRanOutOfAttempts() =
        runTest {
            seedRejectedSurvey()
            photo("late", "POLE-3")
            op("late", "upload_pole_photo", "failed", SYNC_ATTEMPTS_EXHAUSTED)
            val payload = CompletionSyncPayload("WO-1", poleMediaClientOpIds = listOf("late", "bad"))
            database.workOrderCompletionDao().updateCompletionPayload("complete", Json.encodeToString(payload))

            assertTrue(database.workOrderCompletionDao().reopenFailedSurvey("WO-1"))

            assertEquals("queued", database.syncQueueDao().statusOf("late"))
            assertEquals("conflict", database.syncQueueDao().statusOf("bad"))
        }

    @Test
    fun skippingRejectedMediaRemovesReviewsThatStillWaitForItsUpload() =
        runTest {
            photo("bad", "POLE-1")
            op("bad", "upload_pole_photo", "failed")
            op("bad:review", "submit_pole_photo_review", "queued", dependsOn = "bad")

            database.polePhotoDao()
                .skipAndDropRejectedMedia(LocalSurveyPoleSkipEntity("WO-1", "POLE-1", "x", now))

            assertNull(database.syncQueueDao().statusOf("bad:review"))
        }

    @Test
    fun aSurveyThatWasSentCannotBeReopened() =
        runTest {
            op("complete", "complete_work_order", "done")
            completion("synced")

            assertFalse(database.workOrderCompletionDao().reopenFailedSurvey("WO-1"))
            assertNotNull(database.workOrderCompletionDao().completionByWorkOrderId("WO-1"))
        }

    @Test
    fun skippingKeepsPhotosThatAreUploadedOrStillWaiting() =
        runTest {
            photo("sent", "POLE-1", serverId = "PPH-1")
            op("sent", "upload_pole_photo", "conflict")
            photo("waiting", "POLE-1")
            op("waiting", "upload_pole_photo", "queued")

            val dropped =
                database
                    .polePhotoDao()
                    .skipAndDropRejectedMedia(LocalSurveyPoleSkipEntity("WO-1", "POLE-1", "x", now))

            assertTrue(dropped.isEmpty())
            assertEquals(2, database.polePhotoDao().byPole("WO-1", "POLE-1").size)
            val orders = database.workOrderCompletionDao()
            assertTrue(orders.latestPoleMediaIds("WO-1").isEmpty())
            assertTrue(orders.pendingLatestPoleReviewIds("WO-1").isEmpty())
            assertTrue(database.polePhotoDao().latestUnskippedDrafts("WO-1").isEmpty())
            assertEquals(setOf("sent", "waiting"), orders.skippedSurveyMediaIds("WO-1").toSet())
        }

    @Test
    fun aCaptureWhoseUploadCannotBeStagedKeepsThePreviousSkip() =
        runTest {
            val photos = database.polePhotoDao()
            val oldQueueId = op("existing", "upload_pole_photo", "queued")
            val skip = LocalSurveyPoleSkipEntity("WO-1", "POLE-1", "Không tiếp cận được", now)
            photos.upsertSkip(skip)
            val capture = LocalPolePhotoEntity("new", "WO-1", "POLE-1", "/x/new.jpg", now, 10.0, 106.0)
            val upload =
                SyncQueueEntity(
                    id = oldQueueId,
                    clientOpId = "new",
                    opType = "upload_pole_photo",
                    payloadJson = "{}",
                    dependsOnClientOpId = null,
                    status = "queued",
                    createdAt = now,
                    updatedAt = now,
                )

            val result = runCatching { photos.stageCapture(capture, upload) }

            assertTrue(result.isFailure)
            assertNull(photos.byId("new"))
            assertEquals(listOf(skip), photos.observeSkips("WO-1").first())
        }

    @Test
    fun previouslyUploadedMediaDoesNotNeedItsOldQueueRow() =
        runTest {
            photo("sent", "POLE-1", serverId = "PPH-1")
            photo("orphan", "POLE-2")
            photo("inconsistent", "POLE-3")
            op("inconsistent", "upload_pole_photo", "done")
            val orders = database.workOrderCompletionDao()

            assertEquals("done", orders.surveyMediaStatus("WO-1", "sent"))
            assertNull(orders.surveyMediaStatus("WO-1", "orphan"))
            assertNull(orders.surveyMediaStatus("WO-1", "inconsistent"))
        }

    @Test
    fun aConflictedSurveyOnlyReopensAfterItsSpecificReportWasChecked() =
        runTest {
            val payload = Json.encodeToString(CompletionSyncPayload("WO-1"))
            op("complete", "complete_work_order", "conflict", payload = payload)
            completion("conflict")
            val orders = database.workOrderCompletionDao()

            assertFalse(orders.reopenFailedSurvey("WO-1"))
            assertFalse(orders.reopenFailedSurvey("WO-1", "different-report"))
            assertTrue(orders.reopenFailedSurvey("WO-1", "complete"))
            assertNull(orders.completionByWorkOrderId("WO-1"))
            assertNull(database.syncQueueDao().statusOf("complete"))
        }
}
