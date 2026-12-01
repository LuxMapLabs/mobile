package com.luxmap.core.sync

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

private fun row(
    id: Long,
    clientOpId: String,
    opType: String = "upload_work_order_evidence",
    dependsOnClientOpId: String? = null,
    attemptCount: Int = 0,
) = SyncQueueEntity(
    id = id,
    clientOpId = clientOpId,
    opType = opType,
    payloadJson = "{}",
    dependsOnClientOpId = dependsOnClientOpId,
    status = "queued",
    attemptCount = attemptCount,
    lastError = null,
    createdAt = Instant.parse("2026-10-06T10:00:00Z"),
    updatedAt = Instant.parse("2026-10-06T10:00:00Z"),
)

private fun handler(
    opType: String,
    result: SyncOpResult,
) = object : SyncOpHandler {
    override val opType = opType

    override suspend fun handle(
        payloadJson: String,
        onProgress: suspend (Long, Long) -> Unit,
    ): SyncOpResult = result
}

class SyncQueueProcessorTest {
    @Test
    fun `waiting for an attachment leaves the completion retry count unchanged`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            coEvery { dao.queuedRows() } returns listOf(row(2, "COMP-1", "complete_work_order", attemptCount = 3))
            val processor =
                SyncQueueProcessor(dao, setOf(handler("complete_work_order", SyncOpResult.WaitingForDependency)))

            assertTrue(processor.processQueuedOps())
            coVerify { dao.updateStatus(2, "queued", 3, null, any()) }
        }

    @Test
    fun `a Done result marks the row done and does not ask for a retry`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            coEvery { dao.queuedRows() } returns listOf(row(1, "OP-1"))
            val processor = SyncQueueProcessor(dao, setOf(handler("upload_work_order_evidence", SyncOpResult.Done)))

            val stillPending = processor.processQueuedOps()

            assertFalse(stillPending)
            coVerify { dao.updateStatus(1, "done", 0, null, any()) }
        }

    @Test
    fun `a RetryLater result keeps the row queued, bumps attemptCount, and asks for a retry`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            coEvery { dao.queuedRows() } returns listOf(row(1, "OP-1"))
            val processor =
                SyncQueueProcessor(dao, setOf(handler("upload_work_order_evidence", SyncOpResult.RetryLater)))

            val stillPending = processor.processQueuedOps()

            assertTrue(stillPending)
            coVerify { dao.updateStatus(1, "queued", 1, null, any()) }
        }

    @Test
    fun `a row is skipped while its dependency has not finished yet`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            coEvery { dao.queuedRows() } returns
                listOf(row(2, "OP-2", opType = "complete_work_order", dependsOnClientOpId = "OP-1"))
            coEvery { dao.statusOf("OP-1") } returns "queued"
            val processor = SyncQueueProcessor(dao, setOf(handler("complete_work_order", SyncOpResult.Done)))

            processor.processQueuedOps()

            coVerify(exactly = 0) { dao.updateStatus(2, any(), any(), any(), any()) }
        }

    @Test
    fun `a row whose dependency permanently failed is also marked failed, not left queued forever`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            coEvery { dao.queuedRows() } returns
                listOf(row(2, "OP-2", opType = "complete_work_order", dependsOnClientOpId = "OP-1"))
            coEvery { dao.statusOf("OP-1") } returns "failed"
            val processor = SyncQueueProcessor(dao, setOf(handler("complete_work_order", SyncOpResult.Done)))

            processor.processQueuedOps()

            coVerify { dao.updateStatus(2, "failed", 0, "Dependency op failed", any()) }
        }

    @Test
    fun `a row that has exceeded the retry cap is marked failed without calling the handler again`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            coEvery { dao.queuedRows() } returns listOf(row(1, "OP-1", attemptCount = SyncQueueProcessor.MAX_ATTEMPTS))
            var handlerCalls = 0
            val processor =
                SyncQueueProcessor(
                    dao,
                    setOf(
                        object : SyncOpHandler {
                            override val opType = "upload_work_order_evidence"

                            override suspend fun handle(
                                payloadJson: String,
                                onProgress: suspend (Long, Long) -> Unit,
                            ): SyncOpResult {
                                handlerCalls += 1
                                return SyncOpResult.RetryLater
                            }
                        },
                    ),
                )

            processor.processQueuedOps()

            assertEquals(0, handlerCalls)
            coVerify {
                dao.updateStatus(1, "failed", SyncQueueProcessor.MAX_ATTEMPTS, "Exceeded retry attempts", any())
            }
        }

    @Test
    fun `onRowProgress is called with the row's own clientOpId while the handler reports progress`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            coEvery { dao.queuedRows() } returns listOf(row(1, "OP-1"))
            val reported = mutableListOf<Triple<String, Long, Long>>()
            val progressHandler =
                object : SyncOpHandler {
                    override val opType = "upload_work_order_evidence"

                    override suspend fun handle(
                        payloadJson: String,
                        onProgress: suspend (Long, Long) -> Unit,
                    ): SyncOpResult {
                        onProgress(50L, 100L)
                        return SyncOpResult.Done
                    }
                }
            val processor = SyncQueueProcessor(dao, setOf(progressHandler))

            processor.processQueuedOps(
                onRowProgress = { clientOpId, sent, total -> reported.add(Triple(clientOpId, sent, total)) },
            )

            assertEquals(listOf(Triple("OP-1", 50L, 100L)), reported)
        }

    @Test
    fun `two concurrent processQueuedOps calls on the same instance never run handler bodies at once`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            coEvery { dao.queuedRows() } returns listOf(row(1, "OP-1"))
            var concurrentEntries = 0
            var maxConcurrentEntries = 0
            val slowHandler =
                object : SyncOpHandler {
                    override val opType = "upload_work_order_evidence"

                    override suspend fun handle(
                        payloadJson: String,
                        onProgress: suspend (Long, Long) -> Unit,
                    ): SyncOpResult {
                        concurrentEntries += 1
                        maxConcurrentEntries = maxOf(maxConcurrentEntries, concurrentEntries)
                        delay(50)
                        concurrentEntries -= 1
                        return SyncOpResult.Done
                    }
                }
            val processor = SyncQueueProcessor(dao, setOf(slowHandler))

            coroutineScope {
                launch { processor.processQueuedOps() }
                launch { processor.processQueuedOps() }
            }

            assertEquals(1, maxConcurrentEntries)
        }

    @Test
    fun `a row enqueued while a pass is running is processed in the same call`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            coEvery { dao.queuedRows() } returnsMany
                listOf(
                    listOf(row(1, "REVIEW-1", "submit_pole_photo_review")),
                    listOf(row(2, "COMP-1", "complete_work_order")),
                    emptyList(),
                )
            val processor =
                SyncQueueProcessor(
                    dao,
                    setOf(
                        handler("submit_pole_photo_review", SyncOpResult.Done),
                        handler("complete_work_order", SyncOpResult.Done),
                    ),
                )

            assertFalse(processor.processQueuedOps())

            coVerify { dao.updateStatus(1, "done", 0, null, any()) }
            coVerify { dao.updateStatus(2, "done", 0, null, any()) }
        }

    @Test
    fun `a row that stays queued is not processed again in the same call`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            coEvery { dao.queuedRows() } returns listOf(row(1, "OP-1"))
            val processor =
                SyncQueueProcessor(dao, setOf(handler("upload_work_order_evidence", SyncOpResult.RetryLater)))

            assertTrue(processor.processQueuedOps())

            coVerify(exactly = 1) { dao.updateStatus(1, "queued", 1, null, any()) }
        }

    @Test
    fun `a handler that throws is retried later and does not stop the rows behind it`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            coEvery { dao.queuedRows() } returns
                listOf(row(1, "EV-1"), row(2, "COMP-1", "complete_work_order"))
            val throwing =
                object : SyncOpHandler {
                    override val opType = "upload_work_order_evidence"

                    override suspend fun handle(
                        payloadJson: String,
                        onProgress: suspend (Long, Long) -> Unit,
                    ): SyncOpResult = throw IllegalArgumentException("Unable to create converter")
                }
            val processor = SyncQueueProcessor(dao, setOf(throwing, handler("complete_work_order", SyncOpResult.Done)))

            assertTrue(processor.processQueuedOps())

            coVerify(exactly = 1) {
                dao.updateStatus(1, "queued", 1, "IllegalArgumentException: Unable to create converter", any())
            }
            coVerify(exactly = 1) { dao.updateStatus(2, "done", 0, null, any()) }
        }

    @Test
    fun `an unreachable server never uses up the attempts of a row, however often a pass runs`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            coEvery { dao.queuedRows() } returns listOf(row(1, "OP-1", attemptCount = 7))
            val processor =
                SyncQueueProcessor(dao, setOf(handler("upload_work_order_evidence", SyncOpResult.Unavailable)))

            repeat(20) { assertTrue(processor.processQueuedOps()) }

            coVerify(exactly = 20) { dao.updateStatus(1, "queued", 7, null, any()) }
            coVerify(exactly = 0) { dao.updateStatus(1, "failed", any(), any(), any()) }
        }

    @Test
    fun `cancellation is not swallowed by the handler error guard`() =
        runTest {
            val dao = mockk<SyncQueueDao>(relaxed = true)
            coEvery { dao.queuedRows() } returns listOf(row(1, "EV-1"))
            val cancelling =
                object : SyncOpHandler {
                    override val opType = "upload_work_order_evidence"

                    override suspend fun handle(
                        payloadJson: String,
                        onProgress: suspend (Long, Long) -> Unit,
                    ): SyncOpResult = throw CancellationException("worker stopped")
                }
            val processor = SyncQueueProcessor(dao, setOf(cancelling))

            val thrown = runCatching { processor.processQueuedOps() }.exceptionOrNull()

            assertTrue(thrown is CancellationException)
            coVerify(exactly = 0) { dao.updateStatus(1, "queued", any(), any(), any()) }
        }
}
