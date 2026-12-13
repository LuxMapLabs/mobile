package com.luxmap.feature.workorder.maintenance.ui

import androidx.lifecycle.SavedStateHandle
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAsset
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAssetKind
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAssetRepository
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAssetsResult
import com.luxmap.feature.workorder.maintenance.data.MaintenanceHistoryResult
import com.luxmap.feature.workorder.maintenance.data.MaintenanceRecord
import com.luxmap.feature.workorder.ui.detail.DetailMainDispatcherRule
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class MaintenanceAssetDetailViewModelTest {
    @get:Rule val mainRule = DetailMainDispatcherRule()

    private val repository = mockk<MaintenanceAssetRepository>()

    private fun create() =
        MaintenanceAssetDetailViewModel(
            SavedStateHandle(
                mapOf(
                    MaintenanceAssetDetailViewModel.WORK_ORDER_ID_ARG to "W",
                    MaintenanceAssetDetailViewModel.ASSET_KIND_ARG to "iot_node",
                    MaintenanceAssetDetailViewModel.ASSET_ID_ARG to "NODE-001",
                ),
            ),
            repository,
        )

    private val node =
        MaintenanceAsset(
            position = 1,
            kind = MaintenanceAssetKind.IOT_NODE,
            assetId = "NODE-001",
            cabinetId = "CAB-001",
            cabinetName = "Tủ chợ",
            lat = 10.5,
            lng = 106.7,
            installDate = "2026-06-01",
            maintenanceIntervalMonths = 6,
            lastMaintainedAt = "2026-12-12T08:39:01Z",
            nextMaintenanceDue = "2027-06-12",
            maintenanceStatus = "upcoming",
            isRemoved = false,
        )

    private val record = MaintenanceRecord("AMT-1", "2026-12-12T08:39:01Z", "Kỹ sư A", "Vệ sinh node", "WO-9")

    @Test
    fun `shows the asset of the order and its history`() =
        runTest {
            val fetched = Instant.parse("2026-12-13T01:00:00Z")
            coEvery { repository.load("W") } returns MaintenanceAssetsResult.Loaded(listOf(node), true, fetched)
            coEvery { repository.history("iot_node", "NODE-001") } returns
                MaintenanceHistoryResult.Loaded(listOf(record))

            val vm = create()
            advanceUntilIdle()

            assertEquals(MaintenanceAssetInfoUiState.Success(node, true, fetched), vm.info.value)
            assertEquals(MaintenanceHistoryUiState.Success(listOf(record)), vm.history.value)
        }

    @Test
    fun `an asset missing from the order is empty and no history is empty`() =
        runTest {
            coEvery { repository.load("W") } returns MaintenanceAssetsResult.Loaded(emptyList())
            coEvery { repository.history(any(), any()) } returns MaintenanceHistoryResult.Loaded(emptyList())

            val vm = create()
            advanceUntilIdle()

            assertEquals(MaintenanceAssetInfoUiState.Empty, vm.info.value)
            assertEquals(MaintenanceHistoryUiState.Empty, vm.history.value)
        }

    @Test
    fun `a failed history can be retried on its own`() =
        runTest {
            coEvery { repository.load("W") } returns MaintenanceAssetsResult.Loaded(listOf(node))
            coEvery { repository.history(any(), any()) } returns MaintenanceHistoryResult.Unavailable(true)

            val vm = create()
            advanceUntilIdle()
            assertEquals(MaintenanceHistoryUiState.Error(true), vm.history.value)

            coEvery { repository.history(any(), any()) } returns MaintenanceHistoryResult.Loaded(listOf(record))
            vm.retryHistory()
            advanceUntilIdle()

            assertEquals(MaintenanceHistoryUiState.Success(listOf(record)), vm.history.value)
            assertEquals(MaintenanceAssetInfoUiState.Success(node), vm.info.value)
        }
}
