package com.luxmap.feature.workorder.maintenance.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.feature.workorder.data.WorkOrderAssetTarget
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAsset
import com.luxmap.feature.workorder.maintenance.data.MaintenanceAssetKind
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class MaintenanceAssetsSectionTest {
    @get:Rule
    val rule = createComposeRule()

    private val captured = mutableListOf<Pair<String, String>>()

    private fun asset(
        kind: MaintenanceAssetKind,
        id: String,
    ) = MaintenanceAsset(
        position = 1,
        kind = kind,
        assetId = id,
        cabinetId = null,
        cabinetName = null,
        lat = null,
        lng = null,
        lastMaintainedAt = null,
        nextMaintenanceDue = null,
        maintenanceStatus = "ok",
        isRemoved = false,
    )

    private val cabinetPhoto =
        LocalWorkOrderEvidenceEntity(
            "OP-1",
            "WO-1",
            "observation",
            "/f",
            Instant.EPOCH,
            0.0,
            0.0,
            "draft",
            assetKind = "cabinet",
            assetId = "CAB-001",
        )

    private fun show(
        state: MaintenanceAssetsUiState,
        editable: Boolean,
    ) {
        rule.setContent {
            LuxMapTheme {
                MaintenanceAssetsSection(
                    state = state,
                    targets =
                        listOf(
                            WorkOrderAssetTarget("cabinet", "CAB-001"),
                            WorkOrderAssetTarget("iot_node", "NODE-001"),
                        ),
                    onNavigate = { _, _ -> },
                    onRetry = {},
                    photosOf = { id -> listOf(cabinetPhoto).filter { it.assetId == id } },
                    photosEditable = editable,
                    onCapturePhoto = { kind, id -> captured += kind to id },
                )
            }
        }
    }

    @Test
    fun eachAssetTakesItsOwnPhotos() {
        show(
            MaintenanceAssetsUiState.Success(
                listOf(
                    asset(MaintenanceAssetKind.CABINET, "CAB-001"),
                    asset(MaintenanceAssetKind.IOT_NODE, "NODE-001"),
                ),
            ),
            editable = true,
        )
        assertEquals(2, rule.onAllNodesWithContentDescription("Ảnh bảo dưỡng").fetchSemanticsNodes().size)
        rule.onNodeWithText("1 ảnh").assertExists()
        rule.onAllNodesWithText("Thêm ảnh")[1].performClick()
        assertEquals(listOf("iot_node" to "NODE-001"), captured)
    }

    @Test
    fun theOrderTargetsStillTakePhotosWhenAssetsFailToLoad() {
        show(MaintenanceAssetsUiState.Error(isNetworkError = true), editable = true)
        rule.onAllNodesWithText("Thêm ảnh")[0].performClick()
        assertEquals(listOf("cabinet" to "CAB-001"), captured)
    }

    @Test
    fun aLockedOrderOnlyShowsAssetsThatHavePhotos() {
        show(
            MaintenanceAssetsUiState.Success(
                listOf(
                    asset(MaintenanceAssetKind.CABINET, "CAB-001"),
                    asset(MaintenanceAssetKind.IOT_NODE, "NODE-001"),
                ),
            ),
            editable = false,
        )
        assertEquals(1, rule.onAllNodesWithContentDescription("Ảnh bảo dưỡng").fetchSemanticsNodes().size)
        assertEquals(0, rule.onAllNodesWithText("Thêm ảnh").fetchSemanticsNodes().size)
    }
}
