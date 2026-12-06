package com.luxmap.feature.map.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.ui.components.assertTouchTargetIsAtLeast
import com.luxmap.feature.map.data.CabinetMarker
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MapChromeTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun filter_button_announces_hidden_statuses_and_shows_a_dot() {
        var opened = 0
        composeRule.setContent {
            LuxMapTheme {
                MapSearchBar(query = "", onQueryChange = {}, onFilterClick = { opened++ }, hiddenStatusCount = 2)
            }
        }
        composeRule
            .onNodeWithContentDescription("Lọc và lớp bản đồ. Đang lọc: ẩn 2 trạng thái")
            .assertTouchTargetIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, opened)
        composeRule.onNodeWithTag("map_filter_dot", useUnmergedTree = true).assertExists()
    }

    @Test
    fun filter_button_without_filtering_has_no_dot() {
        composeRule.setContent {
            LuxMapTheme { MapSearchBar(query = "", onQueryChange = {}, onFilterClick = {}) }
        }
        composeRule.onNodeWithContentDescription("Lọc và lớp bản đồ").assertExists()
        composeRule.onNodeWithTag("map_filter_dot", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun the_needs_attention_chip_is_a_selectable_filter_with_a_48dp_target() {
        var toggled = 0
        composeRule.setContent {
            LuxMapTheme {
                MapKpiChipRow(
                    poleCount = 120,
                    needsAttentionCount = 7,
                    routeCount = 9,
                    needsAttentionActive = true,
                    onNeedsAttentionClick = { toggled++ },
                )
            }
        }
        composeRule
            .onNode(hasText("cần xử lý", substring = true) and hasClickAction())
            .assertIsSelected()
            .assertTouchTargetIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, toggled)
    }

    @Test
    fun the_locate_button_is_56dp_and_labelled() {
        var clicks = 0
        composeRule.setContent {
            LuxMapTheme { LocateMeButton(isLocating = false, onClick = { clicks++ }) }
        }
        composeRule
            .onNodeWithContentDescription("Định vị vị trí hiện tại")
            .assertTouchTargetIsAtLeast(56.dp)
            .performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun the_legend_uses_the_web_labels_and_announces_its_state() {
        composeRule.setContent { LuxMapTheme { MapLegend() } }
        composeRule
            .onNode(hasText("Chú giải") and hasClickAction())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Đang đóng"))
            .performClick()
        listOf(
            "Đang bật",
            "Đang tắt",
            "Đèn mờ",
            "Hỏng",
            "Chưa quét",
            "Gần trường, cầu",
            "Tuyến bình thường",
            "Tuyến đang có sự cố",
            "Tủ điện điều khiển",
            "Mạch đang bật",
            "Mạch đang tắt",
            "Mạch cảnh báo",
            "Mạch sự cố",
            "Mạch đang sửa",
            "Mạch chưa có IoT",
            "Ranh giới xã",
        ).forEach { composeRule.onNodeWithText(it).assertExists() }
        composeRule.onNodeWithText("Có thiết bị IoT").assertDoesNotExist()
        composeRule.onNodeWithText("Lộ ngắt điện / Mất nguồn").assertDoesNotExist()
        composeRule
            .onNode(hasText("Chú giải") and hasClickAction())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Đang mở"))
    }

    @Test
    fun layer_rows_are_switches() {
        var fixtures: Boolean? = null
        var cabinets: Boolean? = null
        composeRule.setContent {
            LuxMapTheme {
                MapLayerToggle(
                    showFixtures = true,
                    onShowFixturesChange = { fixtures = it },
                    showRoadSegments = false,
                    onShowRoadSegmentsChange = {},
                    showCabinets = true,
                    onShowCabinetsChange = { cabinets = it },
                    showCommunes = false,
                    onShowCommunesChange = {},
                )
            }
        }
        composeRule
            .onNode(hasText("Cột đèn") and hasClickAction())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .performClick()
        assertEquals(false, fixtures)
        composeRule
            .onNode(hasText("Tuyến đường") and hasClickAction())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertIsOff()
        composeRule
            .onNode(hasText("Tủ điện") and hasClickAction())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .performClick()
        assertEquals(false, cabinets)
        composeRule
            .onNode(hasText("Ranh giới xã") and hasClickAction())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertIsOff()
    }

    @Test
    fun status_filters_use_the_web_labels_and_selection() {
        composeRule.setContent {
            LuxMapTheme {
                MapStatusFilterRow(
                    selectedStatuses = setOf(AssetCondition.NORMAL, AssetCondition.OUT),
                    onToggle = {},
                )
            }
        }
        composeRule.onNode(hasText("Bình thường", substring = true) and hasClickAction()).assertIsSelected()
        composeRule.onNode(hasText("Hỏng", substring = true) and hasClickAction()).assertIsSelected()
        composeRule.onNode(hasText("Đèn mờ", substring = true) and hasClickAction()).assertIsNotSelected()
        composeRule.onNode(hasText("Chưa quét", substring = true) and hasClickAction()).assertIsNotSelected()
    }

    @Test
    fun the_filter_dot_also_counts_hidden_layers() {
        composeRule.setContent {
            LuxMapTheme {
                MapSearchBar(
                    query = "",
                    onQueryChange = {},
                    onFilterClick = {},
                    hiddenStatusCount = 0,
                    hiddenLayerCount = 1,
                )
            }
        }
        composeRule.onNodeWithContentDescription("Lọc và lớp bản đồ. Đang lọc: ẩn 1 lớp").assertExists()
        composeRule.onNodeWithTag("map_filter_dot", useUnmergedTree = true).assertExists()
    }

    @Test
    fun the_locate_button_keeps_a_label_while_locating() {
        composeRule.setContent { LuxMapTheme { LocateMeButton(isLocating = true, onClick = {}) } }
        composeRule.onNodeWithContentDescription("Đang định vị vị trí hiện tại").assertExists()
    }

    @Test
    fun status_filter_chips_carry_their_marker_colour_dot() {
        composeRule.setContent {
            LuxMapTheme { MapStatusFilterRow(selectedStatuses = emptySet(), onToggle = {}) }
        }
        MAP_STATUS_ORDER.forEach {
            composeRule.onNodeWithTag(
                "status_dot_${it.name}",
                useUnmergedTree = true,
            ).assertExists()
        }
    }

    @Test
    fun search_lists_cabinets_and_opens_one() {
        var opened: String? = null
        composeRule.setContent {
            LuxMapTheme {
                MapSearchResultsList(
                    results =
                        MapSearchResults(
                            cabinets =
                                listOf(
                                    CabinetMarker("CAB-1", "Tủ chợ Phước Hiệp", "COM-1", 10.8, 106.7, emptyList(), 0),
                                ),
                        ),
                    onPoleClick = {},
                    onSegmentClick = {},
                    onCabinetClick = { opened = it.cabinetId },
                )
            }
        }
        composeRule.onNodeWithText("Tủ điện").assertExists()
        composeRule.onNode(hasText("Tủ chợ Phước Hiệp") and hasClickAction()).performClick()
        assertEquals("CAB-1", opened)
    }
}
