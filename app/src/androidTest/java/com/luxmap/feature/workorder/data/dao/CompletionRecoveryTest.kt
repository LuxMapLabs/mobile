package com.luxmap.feature.workorder.data.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.luxmap.core.database.AppDatabase
import com.luxmap.core.sync.SyncOpHandler
import com.luxmap.core.sync.SyncOpResult
import com.luxmap.core.sync.SyncQueueEntity
import com.luxmap.core.sync.SyncQueueProcessor
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import com.luxmap.feature.workorder.data.sync.CompletionSyncPayload
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class CompletionRecoveryTest {
    private lateinit var db: AppDatabase
    private val now = Instant.parse("2026-12-01T10:00:00Z")
    private val dao get() = db.workOrderCompletionDao()
    private val queue get() = db.syncQueueDao()

    private val accepting =
        object : SyncOpHandler {
            override val opType = "complete_work_order"

            override suspend fun handle(payloadJson: String): SyncOpResult = SyncOpResult.Done
        }

    @Before
    fun setUp() {
        db =
            Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }

    @After
    fun tearDown() = db.close()

    private suspend fun report(
        payload: CompletionSyncPayload = CompletionSyncPayload("WO-1"),
        status: String = "queued",
        attempts: Int = 0,
        dependsOn: String? = null,
        submitStatus: String = "pending",
    ) {
        dao.insertOrReplaceCompletion(
            LocalWorkOrderCompletionEntity("WO-1", "note", null, null, "COMP-1", submitStatus),
        )
        op("COMP-1", "complete_work_order", status, null, attempts, dependsOn, Json.encodeToString(payload))
    }

    private suspend fun op(
        id: String,
        type: String,
        status: String,
        error: String? = null,
        attempts: Int = 0,
        dependsOn: String? = null,
        payload: String = "{}",
    ) {
        queue.insert(SyncQueueEntity(0, id, type, payload, dependsOn, status, attempts, error, now, now))
    }

    private suspend fun photo(status: String) =
        dao.insertEvidence(
            LocalWorkOrderEvidenceEntity("EV-1", "WO-1", "after", "/x.jpg", now, 10.0, 106.0, status),
        )

    private suspend fun submitStatus() = dao.completionByWorkOrderId("WO-1")?.submitStatus

    private suspend fun pass() = SyncQueueProcessor(queue, setOf(accepting)).processQueuedOps()

    @Test
    fun aReportThatRanOutOfAttemptsShowsAsFailedAndCanBeSentAgain() =
        runTest {
            photo("synced")
            report(CompletionSyncPayload("WO-1", listOf("EV-1")), attempts = 8)

            pass()
            assertEquals("failed", submitStatus())

            assertTrue(dao.retryEvidenceSubmission("WO-1"))
            assertEquals("pending", submitStatus())
            pass()
            assertEquals("done", queue.statusOf("COMP-1"))
        }

    @Test
    fun aReportBlockedByAFailedStartIsSentAgainTogetherWithTheStart() =
        runTest {
            op("start:WO-1", "start_work_order", "failed", "HTTP 403")
            report(dependsOn = "start:WO-1")

            pass()
            assertEquals("failed", submitStatus())

            assertTrue(dao.retryEvidenceSubmission("WO-1"))
            assertEquals("queued", queue.statusOf("start:WO-1"))
            assertEquals("queued", queue.statusOf("COMP-1"))
        }

    @Test
    fun aReportAlreadyStuckFromAnOlderVersionIsRepairedByTheNextPass() =
        runTest {
            report(status = "failed")

            pass()

            assertEquals("failed", submitStatus())
        }

    @Test
    fun aConflictIsShownAndNeverSentAgain() =
        runTest {
            report(status = "conflict")

            pass()

            assertEquals("conflict", submitStatus())
            assertFalse(dao.retryEvidenceSubmission("WO-1"))
        }

    @Test
    fun surveyPhotosAndReviewsThatFailedAreSentAgainWithTheReport() =
        runTest {
            op("PH-1", "upload_pole_photo", "failed", "HTTP 403")
            op("PH-1:review", "submit_pole_photo_review", "failed", "Dependency op failed", dependsOn = "PH-1")
            report(
                CompletionSyncPayload(
                    "WO-1",
                    poleReviewClientOpIds = listOf("PH-1:review"),
                    poleMediaClientOpIds = listOf("PH-1"),
                ),
                status = "failed",
                submitStatus = "failed",
            )

            assertTrue(dao.retryEvidenceSubmission("WO-1"))

            assertEquals(listOf("PH-1", "PH-1:review", "COMP-1"), queue.queuedRows().map { it.clientOpId })
        }

    @Test
    fun aReportWhosePhotoTheServerDoesNotHaveIsNotSentAgain() =
        runTest {
            dao.insertOrReplaceCompletion(
                LocalWorkOrderCompletionEntity("WO-1", "note", null, null, "COMP-1", "failed"),
            )
            op(
                "COMP-1",
                "complete_work_order",
                "failed",
                "POLE_EVIDENCE_REQUIRED",
                payload = Json.encodeToString(CompletionSyncPayload("WO-1")),
            )

            assertFalse(dao.retryEvidenceSubmission("WO-1"))
        }

    @Test
    fun aReportTheServerRefusedCanBeReopenedForEditingWithItsPhotosKept() =
        runTest {
            photo("synced")
            report(CompletionSyncPayload("WO-1", listOf("EV-1")), status = "failed", submitStatus = "failed")

            assertEquals(emptyList<String>(), dao.reopenEvidenceSubmission("WO-1"))

            assertEquals("draft", submitStatus())
            assertNull(queue.statusOf("COMP-1"))
            assertTrue(dao.evidenceByClientOpId("EV-1") != null)
        }

    @Test
    fun aSurveyReportAndItsQueueRowAreSavedTogether() =
        runTest {
            val report = LocalWorkOrderCompletionEntity("WO-1", "note", null, null, "COMP-1", "pending")
            op("start:WO-1", "start_work_order", "queued")

            assertTrue(dao.stageCompletion(report, CompletionSyncPayload("WO-1")))

            assertEquals("start:WO-1", queue.queuedRows().single { it.clientOpId == "COMP-1" }.dependsOnClientOpId)
            assertFalse(dao.stageCompletion(report.copy(clientOpId = "COMP-2"), CompletionSyncPayload("WO-1")))
            assertEquals("COMP-1", dao.completionByWorkOrderId("WO-1")?.clientOpId)
        }

    @Test
    fun aReportLeftWithoutAQueueRowIsClearedSoItCanBeSubmittedAgain() =
        runTest {
            dao.insertOrReplaceCompletion(
                LocalWorkOrderCompletionEntity("WO-1", "note", null, null, "COMP-1", "pending"),
            )
            dao.insertOrReplaceCompletion(
                LocalWorkOrderCompletionEntity("WO-2", "note", null, null, "COMP-2", "synced"),
            )

            pass()

            assertNull(dao.completionByWorkOrderId("WO-1"))
            assertEquals("synced", dao.completionByWorkOrderId("WO-2")?.submitStatus)
        }

    @Test
    fun reopeningAConflictPreservesThePhotoAndRequiresAReplacement() =
        runTest {
            photo("pending")
            op("EV-1", "upload_work_order_evidence", "conflict")
            report(CompletionSyncPayload("WO-1", listOf("EV-1")), status = "conflict", submitStatus = "conflict")

            assertFalse(dao.resolveEvidenceSubmission("WO-1", "OLD", accept = false))
            assertEquals("conflict", submitStatus())
            assertTrue(dao.resolveEvidenceSubmission("WO-1", "COMP-1", accept = false))
            assertEquals("draft", submitStatus())
            assertEquals("/x.jpg", dao.evidenceByClientOpId("EV-1")?.filePath)
            assertEquals("superseded", dao.evidenceByClientOpId("EV-1")?.uploadStatus)
            assertEquals("superseded", queue.statusOf("EV-1"))
            assertTrue(dao.evidenceForCompletion("WO-1", "after").isEmpty())
            assertEquals("note", dao.completionByWorkOrderId("WO-1")?.reportNote)
        }

    @Test
    fun anAcceptedConflictMarksTheQueueAndLocalReportTogether() =
        runTest {
            report(status = "conflict", submitStatus = "conflict")
            assertTrue(dao.resolveEvidenceSubmission("WO-1", "COMP-1", accept = true))
            assertEquals("done", queue.statusOf("COMP-1"))
            assertEquals("synced", submitStatus())
            assertFalse(dao.resolveEvidenceSubmission("WO-1", "COMP-1", accept = false))
        }

    @Test
    fun aPhotoBeingUploadedPreventsReopeningWithoutChangingTheReport() =
        runTest {
            photo("pending")
            op("EV-1", "upload_work_order_evidence", "syncing")
            report(CompletionSyncPayload("WO-1", listOf("EV-1")), status = "conflict", submitStatus = "conflict")
            assertFalse(dao.resolveEvidenceSubmission("WO-1", "COMP-1", accept = false))
            assertEquals("conflict", submitStatus())
            assertEquals("pending", dao.evidenceByClientOpId("EV-1")?.uploadStatus)
        }
}
