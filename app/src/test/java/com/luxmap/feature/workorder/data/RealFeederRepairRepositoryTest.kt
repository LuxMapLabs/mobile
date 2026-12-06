package com.luxmap.feature.workorder.data

import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.offline.LocalOfflineSnapshotEntity
import com.luxmap.core.offline.OfflineSnapshotDao
import com.luxmap.feature.workorder.data.dto.FeederRepairDto
import com.luxmap.feature.workorder.data.dto.FeederRepairRequestDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Instant

class RealFeederRepairRepositoryTest {
    private val snapshots =
        object : OfflineSnapshotDao {
            val saved = mutableMapOf<String, LocalOfflineSnapshotEntity>()

            override fun observe(key: String) = kotlinx.coroutines.flow.flowOf(saved[key])

            override suspend fun get(key: String) = saved[key]

            override suspend fun put(snapshot: LocalOfflineSnapshotEntity) {
                saved[snapshot.key] = snapshot
            }

            override suspend fun remove(key: String) {
                saved.remove(key)
            }

            override suspend fun clear() = saved.clear()
        }
    private val api = mockk<WorkOrdersApi>()
    private val repository = RealFeederRepairRepository(api, snapshots)

    private fun dto(
        feeder: String = "FDR-009",
        ended: String? = null,
    ) = FeederRepairDto(
        id = 42,
        workOrderId = "WO-1",
        feederId = feeder,
        status = if (ended == null) "repairing" else "finished",
        startedAt = "2026-11-27T03:00:00Z",
        endedAt = ended,
    )

    private fun answer(dto: FeederRepairDto) {
        coEvery { api.repairFeeder("WO-1", any()) } returns dto
    }

    private fun refuse(
        status: Int,
        code: String,
        details: String = "{}",
    ) {
        val body = """{"error":{"code":"$code","message":"x","details":$details}}"""
        coEvery { api.repairFeeder("WO-1", any()) } throws
            HttpException(Response.error<Any>(status, body.toResponseBody("application/json".toMediaType())))
    }

    @Test
    fun `start without a feeder lets the server choose and remembers the open repair`() =
        runTest {
            answer(dto())
            val expected = FeederRepair("FDR-009", "2026-11-27T03:00:00Z", null)
            assertEquals(FeederRepairOutcome.Saved(expected), repository.start("WO-1"))
            assertEquals(listOf(expected), repository.known("WO-1"))
            assertTrue(repository.known("WO-2").isEmpty())
            coVerify { api.repairFeeder("WO-1", FeederRepairRequestDto("start")) }
        }

    @Test
    fun `the request leaves out a feeder that was not chosen`() {
        assertEquals("""{"action":"start"}""", Json.encodeToString(FeederRepairRequestDto("start")))
        assertEquals(
            """{"action":"finish","feeder_id":"FDR-009"}""",
            Json.encodeToString(FeederRepairRequestDto("finish", "FDR-009")),
        )
    }

    @Test
    fun `finish replaces the open repair of that feeder only`() =
        runTest {
            answer(dto("FDR-009"))
            repository.start("WO-1")
            answer(dto("FDR-010"))
            repository.start("WO-1", "FDR-010")
            answer(dto("FDR-009", ended = "2026-11-27T03:30:00Z"))
            repository.finish("WO-1", "FDR-009")
            assertEquals(
                mapOf("FDR-009" to false, "FDR-010" to true),
                repository.known("WO-1").associate { it.feederId to it.isRepairing },
            )
        }

    @Test
    fun `several feeders are returned for the engineer to choose`() =
        runTest {
            refuse(409, "WORK_ORDER_FEEDER_SELECTION_REQUIRED", """{"feeder_ids":["FDR-001","FDR-002"]}""")
            assertEquals(
                FeederRepairOutcome.SelectFeeder(listOf("FDR-001", "FDR-002")),
                repository.start("WO-1"),
            )
            assertEquals(listOf("FDR-001", "FDR-002"), repository.options("WO-1"))
        }

    @Test
    fun `a finish that lists only the open feeders does not replace the choices`() =
        runTest {
            refuse(409, "WORK_ORDER_FEEDER_SELECTION_REQUIRED", """{"feeder_ids":["FDR-001"]}""")
            repository.finish("WO-1")
            assertTrue(repository.options("WO-1").isEmpty())
        }

    @Test
    fun `a selection refusal without a list is an unknown error`() =
        runTest {
            refuse(409, "WORK_ORDER_FEEDER_SELECTION_REQUIRED")
            assertEquals(FeederRepairOutcome.Failed(FeederRepairError.UNKNOWN), repository.start("WO-1"))
        }

    @Test
    fun `each server refusal maps to its own error`() =
        runTest {
            val cases =
                listOf(
                    Triple(409, "WORK_ORDER_FEEDER_NOT_FOUND", FeederRepairError.NO_FEEDER),
                    Triple(409, "FEEDER_ALREADY_REPAIRING", FeederRepairError.ALREADY_REPAIRING),
                    Triple(409, "FEEDER_REPAIR_NOT_STARTED", FeederRepairError.NOT_STARTED),
                    Triple(409, "INVALID_STATE_TRANSITION", FeederRepairError.NOT_IN_PROGRESS),
                    Triple(404, "WORK_ORDER_NOT_FOUND", FeederRepairError.NO_ACCESS),
                    Triple(403, "ROLE_FORBIDDEN", FeederRepairError.NO_ACCESS),
                    Triple(400, "VALIDATION_FAILED", FeederRepairError.UNKNOWN),
                )
            cases.forEach { (status, code, error) ->
                refuse(status, code)
                assertEquals(code, FeederRepairOutcome.Failed(error), repository.start("WO-1"))
            }
        }

    @Test
    fun `no connection keeps what was known`() =
        runTest {
            answer(dto())
            repository.start("WO-1")
            coEvery { api.repairFeeder("WO-1", any()) } throws IOException("offline")
            assertEquals(
                FeederRepairOutcome.Failed(FeederRepairError.NO_CONNECTION),
                repository.finish("WO-1", "FDR-009"),
            )
            assertTrue(repository.known("WO-1").single().isRepairing)
        }

    @Test
    fun `a repair the server never had is no longer shown as open`() =
        runTest {
            answer(dto())
            repository.start("WO-1")
            refuse(409, "FEEDER_REPAIR_NOT_STARTED")
            repository.finish("WO-1", "FDR-009")
            assertTrue(repository.known("WO-1").isEmpty())
        }

    @Test
    fun `forgetOpen keeps finished repairs`() =
        runTest {
            answer(dto("FDR-009", ended = "2026-11-27T03:30:00Z"))
            repository.finish("WO-1")
            answer(dto("FDR-010"))
            repository.start("WO-1", "FDR-010")
            repository.forgetOpen("WO-1")
            assertEquals(listOf("FDR-009"), repository.known("WO-1").map { it.feederId })
        }

    @Test
    fun `an unreadable snapshot is treated as nothing known`() =
        runTest {
            snapshots.put(LocalOfflineSnapshotEntity("feeder_repair:WO-1", "broken", Instant.EPOCH))
            assertTrue(repository.known("WO-1").isEmpty())
        }
}
