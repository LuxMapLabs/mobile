package com.luxmap.core.sync

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.luxmap.core.database.AppDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class SyncQueueOwnerTest {
    private lateinit var db: AppDatabase
    private lateinit var manager: SyncQueueManager
    private val user = MutableStateFlow<String?>("A")
    private val queue get() = db.syncQueueDao()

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
                object : SyncOwner {
                    override val userId = user

                    override suspend fun resolve() = user.value
                },
            )
    }

    @After
    fun tearDown() = db.close()

    private suspend fun mine() = queue.queuedRows(user.value).map { it.clientOpId }

    @Test
    fun eachAccountSendsAndCountsOnlyItsOwnRows() =
        runTest {
            manager.enqueue("upload_pole_photo", "{}", "PH-A")
            user.value = "B"
            manager.enqueue("upload_pole_photo", "{}", "PH-B")

            assertEquals(listOf("PH-B"), mine())
            assertEquals(1, manager.pendingCount.first())
            user.value = "A"
            assertEquals(listOf("PH-A"), mine())
        }

    @Test
    fun rowsFromAnOlderVersionGoToWhoeverIsSignedInAndStayTheirs() =
        runTest {
            val now = Instant.now()
            queue.insert(SyncQueueEntity(0, "OLD", "upload_pole_photo", "{}", null, "queued", 0, null, now, now))

            manager.triggerSync()
            user.value = "B"

            assertEquals(emptyList<String>(), mine())
        }

    @Test
    fun aReassignedOrderIsNotShownAsStartedByItsPreviousOwner() =
        runTest {
            manager.startOffline("WO-1", "{}")
            user.value = "B"

            assertNull(manager.startStatusOf("WO-1"))
            assertNull(manager.pendingStartOf("WO-1"))
        }

    @Test
    fun theNewOwnerOfAnOrderCanStartItOffline() =
        runTest {
            manager.startOffline("WO-1", "{}")
            user.value = "B"

            manager.startOffline("WO-1", "{}")

            assertEquals(listOf("start:WO-1"), mine())
        }

    @Test
    fun aStartConfirmedByTheServerIsDoneWhoeverQueuedIt() =
        runTest {
            manager.startOffline("WO-1", "{}")
            user.value = "B"

            manager.confirmStart("WO-1")

            assertEquals("done", queue.statusOf("start:WO-1"))
        }

    @Test
    fun aPassStopsWhenTheAccountChangesPartWay() =
        runTest {
            manager.enqueue("upload_pole_photo", "{}", "PH-1")
            manager.enqueue("upload_pole_photo", "{}", "PH-2")
            val switching =
                object : SyncOpHandler {
                    override val opType = "upload_pole_photo"

                    override suspend fun handle(
                        payloadJson: String,
                        onProgress: suspend (Long, Long) -> Unit,
                    ): SyncOpResult {
                        user.value = null
                        return SyncOpResult.Done
                    }
                }

            SyncQueueProcessor(queue, setOf(switching)).processQueuedOps("A", { user.value == "A" })

            assertEquals("done", queue.statusOf("PH-1"))
            assertEquals("queued", queue.statusOf("PH-2"))
        }
}
