package com.luxmap.feature.workorder.maintenance.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAsset
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAssetKind
import com.luxmap.feature.workorder.maintenance.data.MaintenanceRecord
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MaintenanceAssetDetailScreenTest {
    @get:Rule val rule = createComposeRule()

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

    private fun show(
        history: MaintenanceHistoryUiState,
        onRetryHistory: () -> Unit = {},
    ) {
        rule.setContent {
            LuxMapTheme {
                MaintenanceAssetDetailScreen(
                    assetKind = "iot_node",
                    assetId = "NODE-001",
                    info = MaintenanceAssetInfoUiState.Success(node),
                    history = history,
                    onBack = {},
                    onRetryHistory = onRetryHistory,
                )
            }
        }
    }

    @Test
    fun theAssetFactsAndEachPastVisitAreShown() {
        show(
            MaintenanceHistoryUiState.Success(
                listOf(MaintenanceRecord("AMT-1", "2026-12-12T08:39:01Z", "Kỹ sư A", "Vệ sinh node", "WO-0016")),
            ),
        )
        rule.onNodeWithText("Chi tiết IoT node").assertExists()
        listOf("Tủ chợ", "6 tháng", "Tình trạng: Sắp tới", "Lịch sử bảo dưỡng", "Vệ sinh node")
            .forEach { rule.onNodeWithText(it).performScrollTo().assertExists() }
        rule.onNodeWithText("Kỹ sư A, Phiếu WO-0016").performScrollTo().assertExists()
    }

    @Test
    fun anEmptyHistorySaysSo() {
        show(MaintenanceHistoryUiState.Empty)
        rule.onNodeWithText("Chưa có lần bảo dưỡng nào được ghi nhận.").performScrollTo().assertExists()
    }

    @Test
    fun aFailedHistoryOffersARetry() {
        var retried = 0
        show(MaintenanceHistoryUiState.Error(isNetworkError = true), onRetryHistory = { retried++ })
        rule.onNodeWithText("Thử lại").performScrollTo().performClick()
        assertEquals(1, retried)
    }
}
