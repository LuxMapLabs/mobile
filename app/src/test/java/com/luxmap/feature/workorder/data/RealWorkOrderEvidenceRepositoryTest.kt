package com.luxmap.feature.workorder.data

import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.network.dto.PagedResultDto
import com.luxmap.core.offline.LocalOfflineSnapshotEntity
import com.luxmap.core.offline.OfflineSnapshotDao
import com.luxmap.core.security.TokenStore
import com.luxmap.feature.workorder.data.dto.EvidenceItemDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Instant

class RealWorkOrderEvidenceRepositoryTest {
    private val api = mockk<WorkOrdersApi>()
    private val snapshots = mockk<OfflineSnapshotDao>()
    private val tokens = mockk<TokenStore>()
    private val saved = mutableMapOf<String, LocalOfflineSnapshotEntity>()
    private var session: String? = "session-1"
    private var owner = "U-1"
    private val repository = RealWorkOrderEvidenceRepository(api, snapshots, tokens)

    init {
        coEvery { tokens.identitySessionId() } answers { session }
        coEvery { tokens.cachedUserId() } answers { owner }
        coEvery { snapshots.get(any()) } answers { saved[firstArg()] }
        coEvery { snapshots.put(any()) } answers {
            val snapshot = firstArg<LocalOfflineSnapshotEntity>()
            saved[snapshot.key] = snapshot
        }
        coEvery { snapshots.remove(any()) } answers {
            saved.remove(firstArg())
            Unit
        }
    }

    private fun photo(id: String) =
        EvidenceItemDto(id, "after", "2026-12-03T01:00:00Z", 10.0, 106.0, "/thumb/$id", "/original/$id")

    @Test
    fun `fetches every page and caches unique server evidence`() =
        runTest {
            coEvery { api.evidence("WO-1", 1, 100) } returns
                PagedResultDto(1, 100, 3, listOf(photo("A"), photo("B")))
            coEvery { api.evidence("WO-1", 2, 100) } returns PagedResultDto(2, 100, 3, listOf(photo("C")))

            assertEquals(listOf(photo("A"), photo("B"), photo("C")), repository.refresh("WO-1"))
            assertEquals(listOf(photo("A"), photo("B"), photo("C")), repository.cached("WO-1"))
            coVerify(exactly = 1) { snapshots.put(any()) }
        }

    @Test
    fun `an empty server listing replaces previous metadata`() =
        runTest {
            seed()
            coEvery { api.evidence("WO-1", 1, 100) } returns PagedResultDto(1, 100, 0, emptyList())

            assertTrue(repository.refresh("WO-1").isEmpty())
            assertEquals(emptyList<EvidenceItemDto>(), repository.cachedSnapshot("WO-1"))
        }

    @Test
    fun `failure halfway through paging preserves the complete previous snapshot`() =
        runTest {
            seed()
            coEvery { api.evidence("WO-1", 1, 100) } returns PagedResultDto(1, 100, 2, listOf(photo("NEW")))
            coEvery { api.evidence("WO-1", 2, 100) } throws IOException("offline")

            assertEquals(listOf(photo("OLD")), repository.refresh("WO-1"))
            assertEquals(listOf(photo("OLD")), repository.cached("WO-1"))
            coVerify(exactly = 0) { snapshots.put(any()) }
        }

    @Test
    fun `unknown evidence remains unknown when the first request fails`() =
        runTest {
            coEvery { api.evidence("WO-1", 1, 100) } throws IOException("offline")
            assertTrue(runCatching { repository.refresh("WO-1") }.exceptionOrNull() is IOException)
            assertTrue(repository.cached("WO-1").isEmpty())
        }

    @Test
    fun `missing cache and older empty envelopes are readable`() =
        runTest {
            assertTrue(repository.cached("WO-1").isEmpty())
            seed("{}")
            assertTrue(repository.cached("WO-1").isEmpty())
        }

    @Test
    fun `denied access removes cached evidence and surfaces the server error`() =
        runTest {
            for (code in listOf(403, 404)) {
                seed()
                coEvery { api.evidence("WO-1", 1, 100) } throws
                    HttpException(Response.error<Any>(code, "{}".toResponseBody()))

                val error = runCatching { repository.refresh("WO-1") }.exceptionOrNull()
                assertEquals(code, (error as HttpException).code())
                assertTrue(repository.cached("WO-1").isEmpty())
            }
        }

    @Test
    fun `session changes during a request cannot cache or return its response`() =
        runTest {
            coEvery { api.evidence("WO-1", 1, 100) } answers {
                session = "session-2"
                owner = "U-2"
                PagedResultDto(1, 100, 1, listOf(photo("A")))
            }

            assertTrue(runCatching { repository.refresh("WO-1") }.exceptionOrNull() is CancellationException)
            coVerify(exactly = 0) { snapshots.put(any()) }
            assertTrue(repository.cached("WO-1").isEmpty())
        }

    @Test
    fun `another user cannot read the previous users evidence`() =
        runTest {
            seed()
            owner = "U-2"
            assertTrue(repository.cached("WO-1").isEmpty())
        }

    @Test
    fun `logout and request cancellation are propagated`() =
        runTest {
            session = null
            assertTrue(runCatching { repository.cached("WO-1") }.exceptionOrNull() is CancellationException)
            session = "session-1"
            coEvery { api.evidence("WO-1", 1, 100) } throws CancellationException("cancelled")
            assertTrue(runCatching { repository.refresh("WO-1") }.exceptionOrNull() is CancellationException)
        }

    @Test
    fun `invalidation removes only the current orders metadata`() =
        runTest {
            seed()
            saved["work_order_evidence:U-1:WO-2"] = saved.getValue("work_order_evidence:U-1:WO-1")
            repository.invalidate("WO-1")

            assertTrue(repository.cached("WO-1").isEmpty())
            assertEquals(listOf(photo("OLD")), repository.cached("WO-2"))
        }

    @Test
    fun `duplicate pages do not replace a complete snapshot`() =
        runTest {
            seed()
            coEvery { api.evidence("WO-1", 1, 100) } returns
                PagedResultDto(1, 100, 2, listOf(photo("NEW")))
            coEvery { api.evidence("WO-1", 2, 100) } returns
                PagedResultDto(2, 100, 2, listOf(photo("NEW")))

            assertEquals(listOf(photo("OLD")), repository.refresh("WO-1"))
            assertEquals(listOf(photo("OLD")), repository.cached("WO-1"))
        }

    @Test
    fun `page two pole evidence remains readable from a complete offline snapshot`() =
        runTest {
            val polePhoto =
                Json.decodeFromString<EvidenceItemDto>(
                    """
                    {
                      "evidence_id":"B","kind":"observation","captured_at":"2026-12-03T01:00:00Z",
                      "lat":10.0,"lng":106.0,"thumbnail_url":"/thumb/B","original_url":"/original/B","pole_id":"P-2"
                    }
                    """.trimIndent(),
                )
            assertNull(repository.cachedSnapshot("WO-1"))
            coEvery { api.evidence("WO-1", 1, 100) } returns PagedResultDto(1, 100, 2, listOf(photo("A")))
            coEvery { api.evidence("WO-1", 2, 100) } returns PagedResultDto(2, 100, 2, listOf(polePhoto))
            repository.refreshFromServer("WO-1")
            coEvery { api.evidence("WO-1", any(), any()) } throws IOException("offline")

            assertEquals("P-2", repository.cachedSnapshot("WO-1")?.last()?.poleId)
            assertTrue(runCatching { repository.refreshFromServer("WO-1") }.exceptionOrNull() is IOException)
        }

    @Test
    fun `switching accounts on page two never publishes a partial or cross account snapshot`() =
        runTest {
            coEvery { api.evidence("WO-1", 1, 100) } returns PagedResultDto(1, 100, 2, listOf(photo("A")))
            coEvery { api.evidence("WO-1", 2, 100) } answers {
                session = "session-2"
                owner = "U-2"
                PagedResultDto(2, 100, 2, listOf(photo("B")))
            }

            assertTrue(runCatching { repository.refreshFromServer("WO-1") }.exceptionOrNull() is CancellationException)
            assertNull(repository.cachedSnapshot("WO-1"))
            assertTrue(saved.isEmpty())
        }

    private fun seed(json: String = Json.encodeToString(mapOf("items" to listOf(photo("OLD"))))) {
        val key = "work_order_evidence:U-1:WO-1"
        saved[key] = LocalOfflineSnapshotEntity(key, json, Instant.EPOCH)
    }
}
