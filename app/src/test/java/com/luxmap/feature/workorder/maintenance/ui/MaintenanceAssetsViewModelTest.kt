package com.luxmap.feature.workorder.maintenance.ui

import androidx.lifecycle.SavedStateHandle
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAsset
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAssetKind
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAssetRepository
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAssetsResult
import com.luxmap.feature.workorder.ui.detail.DetailMainDispatcherRule
import com.luxmap.feature.workorder.ui.detail.WorkOrderDetailViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class MaintenanceAssetsViewModelTest {
    @get:Rule val mainRule = DetailMainDispatcherRule()

    private val repository = mockk<MaintenanceAssetRepository>()

    private fun create() =
        MaintenanceAssetsViewModel(
            SavedStateHandle(mapOf(WorkOrderDetailViewModel.WORK_ORDER_ID_ARG to "W")),
            repository,
        )

    private val cabinet =
        MaintenanceAsset(
            position = 0,
            kind = MaintenanceAssetKind.CABINET,
            assetId = "CAB-001",
            cabinetId = "CAB-001",
            cabinetName = "Tủ chợ",
            lat = 10.5,
            lng = 106.7,
            lastMaintainedAt = null,
            nextMaintenanceDue = "2026-12-20",
            maintenanceStatus = "upcoming",
            isRemoved = false,
        )

    @Test
    fun `nothing is loaded until the screen knows it is a maintenance order`() =
        runTest(mainRule.dispatcher) {
            val viewModel = create()
            viewModel.refresh()
            advanceUntilIdle()

            assertEquals(MaintenanceAssetsUiState.Loading, viewModel.uiState.value)
            coVerify(exactly = 0) { repository.load(any()) }
        }

    @Test
    fun `starting twice loads once and shows the assets`() =
        runTest(mainRule.dispatcher) {
            coEvery { repository.load("W") } returns MaintenanceAssetsResult.Loaded(listOf(cabinet))
            val viewModel = create()

            viewModel.start()
            viewModel.start()
            advanceUntilIdle()

            assertEquals(MaintenanceAssetsUiState.Success(listOf(cabinet)), viewModel.uiState.value)
            coVerify(exactly = 1) { repository.load("W") }
        }

    @Test
    fun `a saved copy is shown as stale with its time`() =
        runTest(mainRule.dispatcher) {
            val at = Instant.parse("2026-12-09T01:00:00Z")
            coEvery { repository.load("W") } returns
                MaintenanceAssetsResult.Loaded(listOf(cabinet), isStale = true, fetchedAt = at)
            val viewModel = create()

            viewModel.start()
            advanceUntilIdle()

            assertEquals(MaintenanceAssetsUiState.Success(listOf(cabinet), true, at), viewModel.uiState.value)
        }

    @Test
    fun `an empty list and a failure have their own states`() =
        runTest(mainRule.dispatcher) {
            coEvery { repository.load("W") } returns MaintenanceAssetsResult.Loaded(emptyList())
            val viewModel = create()
            viewModel.start()
            advanceUntilIdle()
            assertEquals(MaintenanceAssetsUiState.Empty, viewModel.uiState.value)

            coEvery { repository.load("W") } returns MaintenanceAssetsResult.Unavailable(isNetworkError = true)
            viewModel.refresh()
            advanceUntilIdle()
            assertEquals(MaintenanceAssetsUiState.Error(isNetworkError = true), viewModel.uiState.value)
        }

    @Test
    fun `a refresh that fails keeps nothing stuck on loading`() =
        runTest(mainRule.dispatcher) {
            coEvery { repository.load("W") } returns MaintenanceAssetsResult.Unavailable(isNetworkError = false)
            val viewModel = create()
            viewModel.start()
            advanceUntilIdle()

            coEvery { repository.load("W") } returns MaintenanceAssetsResult.Loaded(listOf(cabinet))
            viewModel.refresh()
            advanceUntilIdle()

            assertEquals(MaintenanceAssetsUiState.Success(listOf(cabinet)), viewModel.uiState.value)
        }
}
