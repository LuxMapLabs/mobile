package com.luxmap.feature.map.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.ui.components.assertTouchTargetIsAtLeast
import com.luxmap.feature.map.data.FeederPower
import com.luxmap.feature.map.data.PoleAssetPhoto
import com.luxmap.feature.map.data.PoleDetail
import com.luxmap.feature.map.data.PoleDetailFault
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private fun detail(
    iotStatus: String? = "online",
    lat: Double? = 10.8,
    fixtureStatus: AssetCondition = AssetCondition.OUT,
    powerState: FeederPower = FeederPower.UNKNOWN,
    externalRef: String? = null,
    lifetimeAlert: String? = null,
    nearSensitivePoi: Boolean = false,
    assetPhotos: List<PoleAssetPhoto> = emptyList(),
    openFaults: List<PoleDetailFault> = emptyList(),
) = PoleDetail(
    poleId = "POLE-0047",
    segmentId = "SEG-1",
    segmentName = "Đường liên xã",
    lat = lat,
    lng = 106.7,
    fixtureType = "led_road_lamp",
    powerSource = "grid",
    lampWatt = 60,
    fixtureId = "FIX-0005",
    manufacturer = "Rạng Đông",
    installDate = "2024-03-18",
    warrantyExpiry = "2027-01-01",
    fixtureStatus = fixtureStatus,
    statusConfidence = 0.9,
    determinedAt = "2026-11-10T03:00:00Z",
    sourceChannel = "cv",
    hasIotNode = iotStatus != null,
    iotNodeStatus = iotStatus,
    iotLastReportAt = "2026-11-17T01:00:00Z",
    luminanceHistory = emptyList(),
    runtimeHistory = emptyList(),
    openFaults = openFaults,
    recentFrames = emptyList(),
    note = null,
    powerState = powerState,
    lampCount = 2,
    lifetimeAlert = lifetimeAlert,
    assetPhotos = assetPhotos,
    externalRef = externalRef,
    nearSensitivePoi = nearSensitivePoi,
)

class PoleDetailScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun the_top_bar_names_the_pole() {
        composeRule.setContent {
            LuxMapTheme { PoleDetailScreen(uiState = PoleDetailUiState.Success(detail()), onBack = {}) }
        }
        composeRule.onNodeWithText("Chi tiết cột đèn").assertExists()
        composeRule.onNodeWithText("POLE-0047").assertExists()
    }

    @Test
    fun loading_is_one_announced_region() {
        composeRule.setContent { LuxMapTheme { PoleDetailScreen(uiState = PoleDetailUiState.Loading, onBack = {}) } }
        composeRule.onNodeWithContentDescription("Đang tải chi tiết cột").assertExists()
    }

    @Test
    fun empty_says_the_pole_was_not_found() {
        composeRule.setContent { LuxMapTheme { PoleDetailScreen(uiState = PoleDetailUiState.Empty, onBack = {}) } }
        composeRule.onNodeWithText("Không tìm thấy cột đèn này").assertExists()
    }

    @Test
    fun a_network_error_uses_screen_copy_and_retries() {
        var retries = 0
        composeRule.setContent {
            LuxMapTheme {
                PoleDetailScreen(
                    uiState = PoleDetailUiState.Error("java.net.UnknownHostException", isNetworkError = true),
                    onBack = {},
                    onRetry = { retries++ },
                )
            }
        }
        composeRule.onNodeWithText("Không tải được chi tiết cột").assertExists()
        composeRule.onNodeWithText("Kiểm tra kết nối rồi thử lại.").assertExists()
        composeRule.onNodeWithText("UnknownHostException", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Thử lại").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun there_is_no_iot_row_and_navigate_keeps_a_48dp_target() {
        var navigated = 0
        composeRule.setContent {
            LuxMapTheme {
                PoleDetailScreen(
                    uiState = PoleDetailUiState.Success(detail()),
                    onBack = {},
                    onNavigateToPole = { _, _ -> navigated++ },
                )
            }
        }
        composeRule.onNodeWithText("Trực tuyến", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("IoT").assertDoesNotExist()
        composeRule
            .onNode(hasText("Đường đi") and hasClickAction())
            .performScrollTo()
            .assertTouchTargetIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, navigated)
    }

    @Test
    fun a_broken_lamp_uses_the_web_label_and_alert() {
        composeRule.setContent {
            LuxMapTheme { PoleDetailScreen(uiState = PoleDetailUiState.Success(detail()), onBack = {}) }
        }
        composeRule.onNodeWithText("Hỏng").assertExists()
        composeRule.onNodeWithText("Cần xử lý ngay — đèn hỏng").assertExists()
        composeRule.onNodeWithText("đèn đang tắt", substring = true).assertDoesNotExist()
    }

    @Test
    fun the_status_source_names_a_verified_repair_and_its_order() {
        val repaired =
            detail(fixtureStatus = AssetCondition.NORMAL).copy(sourceChannel = "repair", statusWorkOrderId = "WO-0018")
        composeRule.setContent {
            LuxMapTheme { PoleDetailScreen(uiState = PoleDetailUiState.Success(repaired), onBack = {}) }
        }
        composeRule.onNodeWithText("Nguồn: Nghiệm thu sửa chữa (WO-0018)", substring = true).assertExists()
        composeRule.onNodeWithText("Phát hiện từ", substring = true).assertDoesNotExist()
    }

    @Test
    fun a_field_report_source_is_named() {
        val reported = detail(fixtureStatus = AssetCondition.NORMAL).copy(sourceChannel = "field_report")
        composeRule.setContent {
            LuxMapTheme { PoleDetailScreen(uiState = PoleDetailUiState.Success(reported), onBack = {}) }
        }
        composeRule.onNodeWithText("Nguồn: Báo cáo hiện trường", substring = true).assertExists()
    }

    @Test
    fun a_normal_lamp_on_a_switched_off_circuit_says_it_is_off() {
        composeRule.setContent {
            LuxMapTheme {
                PoleDetailScreen(
                    uiState =
                        PoleDetailUiState.Success(
                            detail(fixtureStatus = AssetCondition.NORMAL, powerState = FeederPower.OFF),
                        ),
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("Đang tắt").assertExists()
    }

    @Test
    fun the_newest_photo_is_shown_large_and_opens_full_screen() {
        val photos =
            listOf(
                PoleAssetPhoto("APH-1", "2026-12-01T00:00:00Z", "http://x/1"),
                PoleAssetPhoto("APH-2", "2026-12-03T00:00:00Z", "http://x/2"),
            )
        composeRule.setContent {
            LuxMapTheme {
                PoleDetailScreen(uiState = PoleDetailUiState.Success(detail(assetPhotos = photos)), onBack = {})
            }
        }
        composeRule.onNodeWithContentDescription("Ảnh cột đèn ngày 03/12/2026").performScrollTo().assertExists()
        composeRule.onNodeWithContentDescription("Ảnh cột đèn ngày 01/12/2026").assertDoesNotExist()
        composeRule.onNodeWithText("Ảnh cột: 2/10").performScrollTo().assertExists()
        composeRule.onNodeWithContentDescription("Ảnh cột đèn ngày 03/12/2026").performClick()
        composeRule.onNodeWithTag("photo_viewer").assertExists()
    }

    @Test
    fun see_all_lists_every_photo_newest_first() {
        val photos =
            listOf(
                PoleAssetPhoto("APH-1", "2026-12-01T00:00:00Z", "http://x/1", isCover = true),
                PoleAssetPhoto("APH-2", "2026-12-03T00:00:00Z", "http://x/2"),
            )
        composeRule.setContent {
            LuxMapTheme {
                PoleDetailScreen(uiState = PoleDetailUiState.Success(detail(assetPhotos = photos)), onBack = {})
            }
        }
        composeRule.onNodeWithContentDescription("Ảnh cột đèn ngày 01/12/2026").performScrollTo().assertExists()
        composeRule.onNodeWithText("Xem tất cả").performScrollTo().performClick()
        composeRule.onNodeWithText("Ảnh cột đèn (2/10)").assertExists()
        val dates =
            composeRule
                .onAllNodes(hasText("Ngày tải", substring = true), useUnmergedTree = true)
                .fetchSemanticsNodes()
        assertEquals(
            listOf("Ngày tải 03/12/2026", "Ngày tải 01/12/2026"),
            dates.map { it.config[SemanticsProperties.Text].joinToString { text -> text.text } },
        )
        composeRule.onNodeWithText("Ảnh chính").assertExists()
        composeRule.onNodeWithText("Ngày tải 03/12/2026").performClick()
        composeRule.onNodeWithTag("photo_viewer").assertExists()
    }

    @Test
    fun the_detail_shows_the_web_fixture_facts() {
        composeRule.setContent {
            LuxMapTheme {
                PoleDetailScreen(
                    uiState =
                        PoleDetailUiState.Success(
                            detail(
                                externalRef = "TB-2024-047",
                                lifetimeAlert = "Còn 4.000 giờ (8%)",
                                nearSensitivePoi = true,
                                assetPhotos = listOf(PoleAssetPhoto("APH-1", "2026-11-25T10:00:00Z", "http://x/thumb")),
                            ),
                        ),
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("TB-2024-047").assertExists()
        listOf(
            "Ảnh cột đèn",
            "Thông số kỹ thuật",
            "Nguồn cấp",
            "Điện lưới",
            "Bộ đèn",
            "Đèn LED đường phố (60W × 2)",
            "Hãng",
            "Rạng Đông",
            "Mã bộ đèn",
            "FIX-0005",
            "Tọa độ GPS",
            "Lắp đặt",
            "Hạn bảo hành",
            "Tuổi thọ",
            "Còn 4.000 giờ (8%)",
            "Gần trường học",
            "Ghi chú vị trí",
            "Sự cố đang ghi nhận",
        )
            .forEach { composeRule.onNodeWithText(it).performScrollTo().assertExists() }
        composeRule.onNodeWithText("Công suất").assertDoesNotExist()
        composeRule.onNodeWithText("Xu hướng độ sáng").assertDoesNotExist()
    }

    @Test
    fun an_open_fault_shows_its_id_severity_status_and_web_label() {
        composeRule.setContent {
            LuxMapTheme {
                PoleDetailScreen(
                    uiState =
                        PoleDetailUiState.Success(
                            detail(
                                openFaults = listOf(PoleDetailFault("FAULT-0002", "lamp_out", "medium", "confirmed")),
                            ),
                        ),
                    onBack = {},
                )
            }
        }
        listOf("1 sự cố", "FAULT-0002", "Trung bình", "Đã xác nhận", "Đèn tắt hoàn toàn")
            .forEach { composeRule.onNodeWithText(it).performScrollTo().assertExists() }
    }
}
