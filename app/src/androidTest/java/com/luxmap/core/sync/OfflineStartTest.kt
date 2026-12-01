package com.luxmap.core.sync

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.luxmap.core.database.AppDatabase
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class OfflineStartTest {
    private lateinit var db: AppDatabase
    private lateinit var manager: SyncQueueManager
    private val now = Instant.parse("2026-12-01T10:00:00Z")
    private val queue get() = db.syncQueueDao()
    private val completion = LocalWorkOrderCompletionEntity("WO-1", "note", null, null, "COMP-1", "pending")
    private val sent = mutableListOf<String>()

    @Before
    fun setUp() {
        db =
            Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        manager =
            SyncQueueManager(
                queue,
                object : SyncTrigger {
                    override suspend fun triggerNow() = Unit
                },
            )
    }

    @After
    fun tearDown() = db.close()

    private fun handler(
        type: String,
        result: SyncOpResult = SyncOpResult.Done,
    ) = object : SyncOpHandler {
        override val opType = type

        override suspend fun handle(
            payloadJson: String,
            onProgress: suspend (Long, Long) -> Unit,
        ): SyncOpResult {
            sent += type
            return result
        }
    }

    private suspend fun pass(start: SyncOpResult) =
        SyncQueueProcessor(
            queue,
            setOf(
                handler("start_work_order", start),
                handler("upload_pole_photo"),
                handler("submit_pole_photo_review"),
                handler("upload_work_order_evidence"),
                handler("complete_work_order"),
            ),
        ).processQueuedOps()

    private suspend fun surveyStartedOffline() {
        manager.startOffline("WO-1", "{}")
        manager.enqueue("upload_pole_photo", "{}", "PH-1", manager.pendingStartOf("WO-1"))
        manager.enqueue("submit_pole_photo_review", "{}", "PH-1:review", "PH-1")
        db.workOrderCompletionDao().insertOrReplaceCompletion(completion)
        manager.enqueue("complete_work_order", "{}", "COMP-1", manager.pendingStartOf("WO-1"))
    }

    @Test
    fun startingAgainAfterARefusedStartSendsItAndEverythingItBlocked() =
        runTest {
            surveyStartedOffline()
            pass(SyncOpResult.Failed("HTTP 403"))
            assertEquals("failed", manager.startStatusOf("WO-1"))
            assertEquals("failed", queue.statusOf("PH-1:review"))
            assertEquals("failed", db.workOrderCompletionDao().completionByWorkOrderId("WO-1")?.submitStatus)

            manager.startOffline("WO-1", "{}")
            assertEquals("queued", manager.startStatusOf("WO-1"))
            assertEquals("pending", db.workOrderCompletionDao().completionByWorkOrderId("WO-1")?.submitStatus)
            sent.clear()
            pass(SyncOpResult.Done)

            val order = listOf("start_work_order", "upload_pole_photo", "submit_pole_photo_review")
            assertEquals(order + "complete_work_order", sent)
        }

    @Test
    fun aStartConfirmedByTheServerReleasesWhatTheFailedOneBlocked() =
        runTest {
            surveyStartedOffline()
            pass(SyncOpResult.Failed("HTTP 403"))

            manager.confirmStart("WO-1")

            assertEquals("done", manager.startStatusOf("WO-1"))
            assertNull(manager.pendingStartOf("WO-1"))
            assertEquals(listOf("PH-1", "PH-1:review", "COMP-1"), queue.queuedRows().map { it.clientOpId })
        }

    @Test
    fun confirmingAStartLeavesRowsThatFailedForAnotherReasonAlone() =
        runTest {
            manager.startOffline("WO-1", "{}")
            manager.enqueue("upload_pole_photo", "{}", "PH-1", "start:WO-1")
            queue.queuedRows().forEach { queue.updateStatus(it.id, "failed", 1, "HTTP 404", now) }

            manager.confirmStart("WO-1")

            assertEquals("failed", queue.statusOf("PH-1"))
        }

    @Test
    fun aSecondTapDoesNotQueueTheStartTwice() =
        runTest {
            manager.startOffline("WO-1", "{}")
            manager.startOffline("WO-1", "{}")

            assertEquals(1, queue.queuedRows().size)
        }

    @Test
    fun repairPhotosAndReportWaitForAStartThatHasNotBeenSent() =
        runTest {
            manager.startOffline("WO-1", "{}")
            val dao = db.workOrderCompletionDao()
            dao.insertEvidence(
                LocalWorkOrderEvidenceEntity("EV-1", "WO-1", "after", "/x.jpg", now, 10.0, 106.0, "draft"),
            )
            assertTrue(dao.stageEvidenceCompletion(completion, "after"))

            pass(SyncOpResult.Unavailable)
            assertEquals(listOf("start_work_order"), sent)

            sent.clear()
            pass(SyncOpResult.Done)
            assertEquals(listOf("start_work_order", "upload_work_order_evidence", "complete_work_order"), sent)
        }
}
