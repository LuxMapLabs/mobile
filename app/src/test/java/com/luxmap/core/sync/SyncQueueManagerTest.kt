package com.luxmap.core.sync

import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class SyncQueueManagerTest {
    @Test
    fun `enqueue inserts a queued row then triggers sync`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            val trigger = mockk<SyncTrigger>(relaxed = true)
            val manager = SyncQueueManager(dao, trigger)

            manager.enqueue(opType = "complete_work_order", payloadJson = "{}", clientOpId = "OP-1")

            coVerify(exactly = 1) {
                dao.insert(
                    match {
                        it.clientOpId == "OP-1" &&
                            it.opType == "complete_work_order" &&
                            it.payloadJson == "{}" &&
                            it.dependsOnClientOpId == null &&
                            it.status == "queued" &&
                            it.attemptCount == 0
                    },
                )
            }
            coVerify(exactly = 1) { trigger.triggerNow() }
        }

    @Test
    fun `enqueue carries the dependsOnClientOpId through when given one`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            val trigger = mockk<SyncTrigger>(relaxed = true)
            val manager = SyncQueueManager(dao, trigger)

            manager.enqueue(
                opType = "complete_work_order",
                payloadJson = "{}",
                clientOpId = "OP-2",
                dependsOnClientOpId = "OP-1",
            )

            coVerify(exactly = 1) { dao.insert(match { it.dependsOnClientOpId == "OP-1" }) }
        }

    @Test
    fun `pendingCount delegates to the dao`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            every { dao.observePendingCount() } returns flowOf(3)
            val manager = SyncQueueManager(dao, mockk(relaxed = true))

            assertEquals(3, manager.pendingCount.first())
        }

    @Test
    fun `errorCount delegates to the dao`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            every { dao.observeErrorCount() } returns flowOf(2)
            val manager = SyncQueueManager(dao, mockk(relaxed = true))

            assertEquals(2, manager.errorCount.first())
        }

    @Test
    fun `lastSyncedAt delegates to the dao`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            val instant = Instant.parse("2026-10-06T12:00:00Z")
            every { dao.observeLastSyncedAt() } returns flowOf(instant)
            val manager = SyncQueueManager(dao, mockk(relaxed = true))

            assertEquals(instant, manager.lastSyncedAt.first())
        }

    @Test
    fun `syncWhenOnline triggers a sync each time the device comes online while rows are pending`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            val trigger = mockk<SyncTrigger>(relaxed = true)
            every { dao.observePendingCount() } returns flowOf(2)
            val manager = SyncQueueManager(dao, trigger)

            manager.syncWhenOnline(flowOf(false, true, false, true).onEach { delay(1) }, flowOf(true))

            coVerify(exactly = 2) { trigger.triggerNow() }
        }

    @Test
    fun `syncWhenOnline waits for a sign in, then sends what was waiting`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            val trigger = mockk<SyncTrigger>(relaxed = true)
            every { dao.observePendingCount() } returns flowOf(2)
            val manager = SyncQueueManager(dao, trigger)

            manager.syncWhenOnline(flowOf(true), flowOf(false))
            coVerify(exactly = 0) { trigger.triggerNow() }

            manager.syncWhenOnline(flowOf(true), flowOf(false, true))
            coVerify(exactly = 1) { trigger.triggerNow() }
        }

    @Test
    fun `syncWhenOnline does nothing when no row is waiting`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            val trigger = mockk<SyncTrigger>(relaxed = true)
            every { dao.observePendingCount() } returns flowOf(0)
            val manager = SyncQueueManager(dao, trigger)

            manager.syncWhenOnline(flowOf(true), flowOf(true))

            coVerify(exactly = 0) { trigger.triggerNow() }
        }

    @Test
    fun `a row queued before the account id was cached is still stamped with that account`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            val owner =
                object : SyncOwner {
                    override val userId = flowOf<String?>(null)

                    override suspend fun resolve() = "U-1"
                }
            val manager = SyncQueueManager(dao, mockk(relaxed = true), owner)

            manager.enqueue(opType = "complete_work_order", payloadJson = "{}", clientOpId = "OP-1")

            coVerify(exactly = 1) { dao.insert(match { it.ownerUserId == "U-1" }) }
            coVerify(exactly = 1) { dao.claimUnowned("U-1") }
        }

    @Test
    fun `lastSyncedAt only counts the signed in account`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            val mine = Instant.parse("2026-12-02T00:00:00Z")
            every { dao.observeLastSyncedAt("U-1") } returns flowOf(mine)
            val owner =
                object : SyncOwner {
                    override val userId = flowOf("U-1")

                    override suspend fun resolve() = "U-1"
                }

            assertEquals(mine, SyncQueueManager(dao, mockk(relaxed = true), owner).lastSyncedAt.first())
        }
}
