package com.luxmap.feature.workorder.maintenance.data

import com.luxmap.core.network.AssetsApi
import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.network.dto.PagedResultDto
import com.luxmap.core.offline.LocalOfflineSnapshotEntity
import com.luxmap.core.offline.OfflineSnapshotDao
import com.luxmap.feature.workorder.data.dto.AssetLocationDto
import com.luxmap.feature.workorder.data.dto.MaintenanceAssetDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class RealMaintenanceAssetRepositoryTest {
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
    private val assetsApi = mockk<AssetsApi>()
    private val repository = RealMaintenanceAssetRepository(api, assetsApi, snapshots)

    private fun asset(
        position: Int,
        kind: String = "cabinet",
        id: String = "CAB-00$position",
        location: AssetLocationDto? = AssetLocationDto(10.5, 106.7),
        deletedAt: String? = null,
    ) = MaintenanceAssetDto(
        workOrderId = "WO-1",
        position = position,
        assetKind = kind,
        assetId = id,
        cabinetName = "Tủ $position",
        location = location,
        maintenanceStatus = "due",
        deletedAt = deletedAt,
    )

    private fun page(
        items: List<MaintenanceAssetDto>,
        total: Int = items.size,
        number: Int = 1,
    ) = PagedResultDto(page = number, pageSize = 200, total = total, items = items)

    @Test
    fun `loads every asset in position order and keeps a copy on the device`() =
        runTest {
            coEvery { api.assets("WO-1", 1, 200) } returns
                page(listOf(asset(1, kind = "iot_node", id = "NODE-1", location = null), asset(0)))

            val result = repository.load("WO-1") as MaintenanceAssetsResult.Loaded

            assertEquals(listOf("CAB-000", "NODE-1"), result.assets.map { it.assetId })
            assertEquals(MaintenanceAssetKind.CABINET, result.assets[0].kind)
            assertEquals(MaintenanceAssetKind.IOT_NODE, result.assets[1].kind)
            assertNull(result.assets[1].lat)
            assertFalse(result.isStale)
            assertTrue(snapshots.saved.containsKey("maintenance_assets:WO-1"))
        }

    @Test
    fun `follows pages until the total is reached`() =
        runTest {
            coEvery { api.assets("WO-1", 1, 200) } returns page(listOf(asset(0)), total = 2)
            coEvery { api.assets("WO-1", 2, 200) } returns page(listOf(asset(1)), total = 2, number = 2)

            val result = repository.load("WO-1") as MaintenanceAssetsResult.Loaded

            assertEquals(2, result.assets.size)
        }

    @Test
    fun `without signal it shows the saved copy as stale`() =
        runTest {
            coEvery { api.assets("WO-1", 1, 200) } returns page(listOf(asset(0, deletedAt = "2026-12-01T00:00:00Z")))
            repository.load("WO-1")
            coEvery { api.assets("WO-1", any(), any()) } throws IOException("offline")

            val result = repository.load("WO-1") as MaintenanceAssetsResult.Loaded

            assertTrue(result.isStale)
            assertTrue(result.assets.single().isRemoved)
        }

    @Test
    fun `without signal and without a copy it reports a network error`() =
        runTest {
            coEvery { api.assets("WO-1", any(), any()) } throws IOException("offline")

            assertEquals(MaintenanceAssetsResult.Unavailable(isNetworkError = true), repository.load("WO-1"))
        }

    @Test
    fun `an order that is no longer visible drops its saved copy`() =
        runTest {
            coEvery { api.assets("WO-1", 1, 200) } returns page(listOf(asset(0)))
            repository.load("WO-1")
            coEvery { api.assets("WO-1", any(), any()) } throws
                HttpException(Response.error<Any>(404, "{}".toResponseBody("application/json".toMediaType())))

            assertEquals(MaintenanceAssetsResult.Unavailable(isNetworkError = false), repository.load("WO-1"))
            assertFalse(snapshots.saved.containsKey("maintenance_assets:WO-1"))
        }

    @Test
    fun `prefetch stops at the first network error`() =
        runTest {
            coEvery { api.assets("WO-1", any(), any()) } throws IOException("offline")

            repository.prefetch(listOf("WO-1", "WO-2"))

            coVerify(exactly = 0) { api.assets("WO-2", any(), any()) }
        }

    private fun record(
        id: String,
        workOrderId: String? = "WO-9",
    ) = MaintenanceRecordDto(id, "2026-12-12T08:39:01Z", "Kỹ sư A", "  Vệ sinh tủ  ", workOrderId)

    @Test
    fun `history loads newest records and keeps a copy for offline`() =
        runTest {
            coEvery { assetsApi.maintenanceHistory("cabinet", "CAB-001", 1, 20) } returns
                MaintenanceRecordPageDto(listOf(record("AMT-2"), record("AMT-1", workOrderId = null)), 2)

            val loaded = repository.history("cabinet", "CAB-001") as MaintenanceHistoryResult.Loaded

            assertEquals(listOf("AMT-2", "AMT-1"), loaded.records.map { it.maintenanceId })
            assertEquals("Vệ sinh tủ", loaded.records.first().note)
            assertNull(loaded.records.last().workOrderId)
            assertFalse(loaded.isStale)
            assertTrue("maintenance_history:cabinet:CAB-001" in snapshots.saved)
        }

    @Test
    fun `history falls back to the saved copy when offline`() =
        runTest {
            coEvery { assetsApi.maintenanceHistory(any(), any(), any(), any()) } returns
                MaintenanceRecordPageDto(listOf(record("AMT-1")), 1)
            repository.history("iot_node", "NODE-001")
            coEvery { assetsApi.maintenanceHistory(any(), any(), any(), any()) } throws IOException("offline")

            val cached = repository.history("iot_node", "NODE-001") as MaintenanceHistoryResult.Loaded

            assertTrue(cached.isStale)
            assertEquals(listOf("AMT-1"), cached.records.map { it.maintenanceId })
            assertEquals(
                MaintenanceHistoryResult.Unavailable(isNetworkError = true),
                repository.history("iot_node", "NODE-002"),
            )
        }
}
