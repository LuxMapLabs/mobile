package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.SyncStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private fun pole(
    poleId: String = "POLE-1",
    position: Int = 1,
    fixtureStatus: String = "normal",
    serverPhotoId: String? = null,
    syncStatus: SyncStatus? = null,
) = PoleListRowState(poleId, position, fixtureStatus, serverPhotoId, syncStatus)

class PoleListScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun identification_and_map_action_are_available_even_for_completed_poles() {
        var mapped: String? = null
        val item =
            com.luxmap.feature.survey.data.PoleListItem(
                "POLE-1", 2, 10.0, 106.0, "normal", segmentId = "S1", note = "Trước cổng trường",
                fixtureType = "led_road_lamp", lampWatt = 100, lampCount = 2, fixtureCount = 1, nearSensitivePoi = true,
            )
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "W",
                    state =
                        PoleListUiState.Success(
                            listOf(pole().copy(identification = item)),
                            submissionStatus = SurveySubmissionStatus.SYNCED,
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                    onOpenMap = { id, _, _ -> mapped = id },
                )
            }
        }
        composeRule.onNodeWithText("Thông số: Đèn LED, 100W × 2 · Nhạy cảm").assertExists()
        assertTrue(composeRule.onAllNodesWithText("Trước cổng trường").fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithText("Bản đồ").performClick()
        assertEquals("POLE-1", mapped)
    }

    @Test
    fun survey_feedback_is_displayed_above_the_bottom_action() {
        val host = SnackbarHostState()
        val message = "Đã hoàn tất khảo sát"
        composeRule.setContent {
            LuxMapTheme(forceDark = true) {
                LaunchedEffect(host) {
                    host.showSnackbar(message, duration = SnackbarDuration.Indefinite)
                }
                PoleListScreen(
                    workOrderId = "WO-1",
                    state =
                        PoleListUiState.Success(
                            poles = listOf(pole(syncStatus = SyncStatus.DONE).copy(observation = Observation.ON)),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                    snackbarHostState = host,
                )
            }
        }
        val feedback = composeRule.onNodeWithText(message).fetchSemanticsNode()
        val action = composeRule.onNode(hasText("Kiểm tra & gửi") and hasClickAction()).fetchSemanticsNode()
        assertTrue(feedback.boundsInRoot.bottom <= action.boundsInRoot.top)
    }

    private fun routed(
        poleId: String,
        position: Int,
        segmentId: String,
        segmentRef: String,
    ) = pole(poleId = poleId, position = position).copy(
        identification =
            com.luxmap.feature.survey.data.PoleListItem(
                poleId,
                position,
                10.0,
                106.0,
                "normal",
                segmentId = segmentId,
                segmentExternalRef = segmentRef,
            ),
    )

    @Test
    fun a_survey_over_several_routes_groups_poles_and_counts_inside_each_route() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-21",
                    state =
                        PoleListUiState.Success(
                            poles =
                                listOf(
                                    routed("P1", 1, "SEG-001", "QL-1A")
                                        .copy(
                                            serverPhotoId = "PH-1",
                                            syncStatus = SyncStatus.DONE,
                                            observation = Observation.ON,
                                        ),
                                    routed("P2", 2, "SEG-001", "QL-1A")
                                        .copy(
                                            serverPhotoId = "PH-2",
                                            syncStatus = SyncStatus.DONE,
                                            observation = Observation.OFF,
                                        ),
                                    routed("P3", 1, "SEG-003", "ĐT-742"),
                                ),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }

        composeRule.onNodeWithText("2 tuyến").assertExists()
        composeRule.onNodeWithText("WO-21").assertExists()
        composeRule.onNodeWithText("QL-1A 2/2").assertExists()
        composeRule.onNodeWithText("ĐT-742 0/1").assertIsSelected()
        composeRule.onNodeWithText("P1").assertDoesNotExist()
        composeRule.onNodeWithText("P3").assertExists()
        composeRule.onNodeWithText("Danh sách cột").assertDoesNotExist()

        composeRule.onNodeWithTag("capture_next_pole").performClick()
        composeRule.onNodeWithTag("report_method_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Cột 1/1, tuyến ĐT-742").assertIsDisplayed()
    }

    @Test
    fun a_route_chip_shows_only_the_poles_of_that_route() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-21",
                    state =
                        PoleListUiState.Success(
                            poles =
                                listOf(
                                    routed("P1", 1, "SEG-001", "QL-1A"),
                                    routed("P2", 2, "SEG-001", "QL-1A"),
                                    routed("P3", 1, "SEG-003", "ĐT-742"),
                                ),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("QL-1A 0/2").assertIsSelected()
        composeRule.onNodeWithText("P3").assertDoesNotExist()
        composeRule.onNodeWithText("ĐT-742 0/1").performClick()
        composeRule.onNodeWithText("P3").assertExists()
        composeRule.onNodeWithText("P1").assertDoesNotExist()

        composeRule.onNodeWithTag("capture_next_pole").performClick()
        composeRule.onNodeWithText("QL-1A 0/2").assertIsSelected()
    }

    @Test
    fun a_survey_on_one_route_keeps_the_plain_list_header_and_names_the_route() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state = PoleListUiState.Success(poles = listOf(routed("P1", 1, "SEG-001", "QL-1A"))),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }

        composeRule.onNodeWithText("QL-1A").assertExists()
        composeRule.onNodeWithText("WO-1").assertExists()
        composeRule.onNodeWithText("Danh sách cột").assertExists()
    }

    @Test
    fun the_top_bar_shows_the_title_and_the_work_order() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state = PoleListUiState.Success(poles = listOf(pole())),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("Khảo sát cột đèn").assertExists()
        composeRule.onNodeWithText("WO-1").assertExists()
    }

    @Test
    fun a_pole_shows_the_verdict_of_its_photo_not_the_system_status() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state =
                        PoleListUiState.Success(
                            poles =
                                listOf(
                                    pole(
                                        poleId = "POLE-1",
                                        fixtureStatus = "dim",
                                        syncStatus = SyncStatus.DONE,
                                        serverPhotoId = "S-1",
                                    )
                                        .copy(aiVerdict = PoleAiVerdict.OFF),
                                    pole(poleId = "POLE-2", position = 2, fixtureStatus = "dim"),
                                ),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("POLE-1").assertExists()
        composeRule.onNodeWithText("Đèn tắt").assertExists()
        composeRule.onNodeWithText("Đèn mờ").assertDoesNotExist()
    }

    @Test
    fun success_state_tapping_a_pole_row_opens_the_report_method_sheet() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state = PoleListUiState.Success(poles = listOf(pole(poleId = "POLE-1"))),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("POLE-1").performClick()
        composeRule.onNodeWithText("Chụp ảnh").assertExists()
        composeRule.onNodeWithText("Quay video").assertExists()
        composeRule.onNodeWithText("Chọn ảnh từ thư viện").assertExists()
        composeRule.onNodeWithText("Chọn video từ thư viện").assertExists()
    }

    @Test
    fun report_method_sheet_choosing_chup_anh_calls_onCapturePole_with_its_id() {
        var capturedPoleId: String? = null
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state = PoleListUiState.Success(poles = listOf(pole(poleId = "POLE-1"))),
                    onCapturePole = { poleId, _ -> capturedPoleId = poleId },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("POLE-1").performClick()
        composeRule.onNodeWithText("Chụp ảnh").performClick()
        assertEquals("POLE-1", capturedPoleId)
    }

    @Test
    fun report_method_sheet_choosing_video_calls_onCaptureVideo_with_CAMERA() {
        var capturedPoleId: String? = null
        var capturedSource: PoleVideoCaptureSource? = null
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state = PoleListUiState.Success(poles = listOf(pole(poleId = "POLE-1"))),
                    onCapturePole = { _, _ -> },
                    onCaptureVideo = { poleId, source ->
                        capturedPoleId = poleId
                        capturedSource = source
                    },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("POLE-1").performClick()
        composeRule.onNodeWithText("Quay video").performClick()
        assertEquals("POLE-1", capturedPoleId)
        assertEquals(PoleVideoCaptureSource.CAMERA, capturedSource)
    }

    @Test
    fun report_method_sheet_choosing_video_from_the_gallery_calls_onCaptureVideo_with_GALLERY() {
        var capturedSource: PoleVideoCaptureSource? = null
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state = PoleListUiState.Success(poles = listOf(pole(poleId = "POLE-1"))),
                    onCapturePole = { _, _ -> },
                    onCaptureVideo = { _, source -> capturedSource = source },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("POLE-1").performClick()
        composeRule.onNodeWithText("Chọn video từ thư viện").performClick()
        assertEquals(PoleVideoCaptureSource.GALLERY, capturedSource)
    }

    @Test
    fun a_photo_that_uploaded_fine_shows_no_sync_badge() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state =
                        PoleListUiState.Success(
                            poles = listOf(pole(serverPhotoId = "SERVER-PH-1", syncStatus = SyncStatus.DONE)),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("Đã tải lên").assertDoesNotExist()
    }

    @Test
    fun tapping_a_pole_with_an_ai_result_opens_it() {
        var viewed: String? = null
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state =
                        PoleListUiState.Success(
                            poles = listOf(pole(serverPhotoId = "PH-9", syncStatus = SyncStatus.DONE)),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                    onViewAiResult = { viewed = it },
                )
            }
        }
        composeRule
            .onNode(hasText("POLE-1", substring = true) and hasClickAction() and !hasTestTag("capture_next_pole"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performClick()
        assertEquals("PH-9", viewed)
        composeRule.onNodeWithTag("pole_chevron_POLE-1", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("report_method_sheet").assertDoesNotExist()
    }

    @Test
    fun a_sync_error_hides_the_review_badge() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state =
                        PoleListUiState.Success(
                            poles = listOf(pole(syncStatus = SyncStatus.FAILED).copy(hasPendingReview = true)),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("Đồng bộ lỗi").assertExists()
        composeRule.onNodeWithText("Đã xác nhận").assertDoesNotExist()
    }

    @Test
    fun a_completed_survey_keeps_ai_rows_clickable_but_not_the_others() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state =
                        PoleListUiState.Success(
                            poles =
                                listOf(
                                    pole(serverPhotoId = "PH-9", syncStatus = SyncStatus.DONE),
                                    pole(poleId = "POLE-2", position = 2),
                                ),
                            submissionStatus = SurveySubmissionStatus.SYNCED,
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.onNode(
            hasText("POLE-1", substring = true) and hasClickAction() and !hasTestTag("capture_next_pole"),
        ).assertExists()
        composeRule.onNode(
            hasText("POLE-2", substring = true) and hasClickAction() and !hasTestTag("capture_next_pole"),
        ).assertDoesNotExist()
    }

    @Test
    fun success_state_shows_the_stale_banner_only_when_isStale_is_true() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state = PoleListUiState.Success(poles = listOf(pole()), isStale = true),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("Đang xem danh sách cột đã lưu trên máy, có thể chưa phải bản mới nhất")
            .assertExists()
    }

    @Test
    fun the_next_pole_button_replaces_the_check_button_while_poles_are_left() {
        var opened = false
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state =
                        PoleListUiState.Success(
                            poles =
                                listOf(
                                    pole(poleId = "POLE-1", serverPhotoId = "PH-1", syncStatus = SyncStatus.DONE)
                                        .copy(observation = Observation.OFF),
                                    pole(poleId = "POLE-2", position = 2),
                                ),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                    onOpenSummary = { opened = true },
                )
            }
        }
        composeRule.onNodeWithText("Xong 1/2 cột").assertExists()
        composeRule.onNodeWithText("Còn 1 cột chưa khảo sát").assertExists()
        composeRule.onNodeWithTag("capture_next_pole").assertTextEquals("Chụp cột tiếp theo POLE-2")
        composeRule.onNodeWithTag("open_survey_summary").assertDoesNotExist()
        assertEquals(false, opened)

        composeRule.onNodeWithTag("capture_next_pole").performClick()
        composeRule.onNodeWithTag("report_method_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Cột 2/2").assertIsDisplayed()
        composeRule.onNodeWithText("Chụp ảnh").assertIsDisplayed()
    }

    @Test
    fun hoan_tat_opens_the_summary_once_every_pole_is_surveyed() {
        var opened = false
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state =
                        PoleListUiState.Success(
                            poles =
                                listOf(
                                    pole(poleId = "POLE-1", serverPhotoId = "PH-1", syncStatus = SyncStatus.DONE)
                                        .copy(observation = Observation.OFF),
                                    pole(poleId = "POLE-2", position = 2).copy(skipReason = "Bị che"),
                                ),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                    onOpenSummary = { opened = true },
                )
            }
        }
        composeRule.onNodeWithText("cột chưa khảo sát", substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag("open_survey_summary").assertIsEnabled().performClick()
        assertEquals(true, opened)
    }

    @Test
    fun a_pole_skipped_with_a_reason_counts_and_hoan_tat_opens_the_summary() {
        var summaryOpened = false
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state =
                        PoleListUiState.Success(
                            poles =
                                listOf(
                                    pole(poleId = "POLE-1").copy(observation = Observation.ON),
                                    pole(poleId = "POLE-2", position = 2).copy(skipReason = "Bị cây che"),
                                ),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                    onOpenSummary = { summaryOpened = true },
                )
            }
        }
        composeRule.onNodeWithText("Bỏ qua: Bị cây che").assertExists()
        val rowLabels = hasText("Sáng") and !hasAnyAncestor(hasTestTag("overview_on"))
        assertEquals(1, composeRule.onAllNodes(rowLabels, useUnmergedTree = true).fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("open_survey_summary").performClick()
        assertEquals(true, summaryOpened)
    }

    @Test
    fun tapping_the_back_arrow_only_calls_onBack_not_the_summary() {
        var backCalled = false
        var summaryOpened = false
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state =
                        PoleListUiState.Success(
                            poles =
                                listOf(
                                    pole(serverPhotoId = "PH-1", syncStatus = SyncStatus.DONE)
                                        .copy(observation = Observation.ON),
                                ),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = { backCalled = true },
                    onOpenSummary = { summaryOpened = true },
                )
            }
        }
        composeRule.onNodeWithContentDescription("Quay lại").performClick()
        assertEquals(true, backCalled)
        assertEquals(false, summaryOpened)
    }

    @Test
    fun a_completed_survey_shows_da_hoan_tat_disabled_and_does_not_open_the_report_sheet() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state = PoleListUiState.Success(listOf(pole()), submissionStatus = SurveySubmissionStatus.SYNCED),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("Đã gửi khảo sát").assertIsNotEnabled()
        composeRule.onNodeWithText("POLE-1").performClick()
        composeRule.onNodeWithText("Chụp ảnh").assertDoesNotExist()
    }

    @Test
    fun empty_state_shows_the_no_poles_message() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state = PoleListUiState.Empty,
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("Tuyến này chưa có cột đèn nào").assertExists()
    }

    @Test
    fun a_network_error_uses_screen_copy_and_retries() {
        var retries = 0
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state = PoleListUiState.Error("java.net.UnknownHostException", isNetworkError = true),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                    onRetry = { retries++ },
                )
            }
        }
        composeRule.onNodeWithText("Không tải được danh sách cột").assertExists()
        composeRule.onNodeWithText("Kiểm tra kết nối rồi thử lại.").assertExists()
        composeRule.onNodeWithText("UnknownHostException", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Thử lại").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun loading_is_one_announced_region() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state = PoleListUiState.Loading,
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription("Đang tải danh sách cột").assertExists()
    }

    @Test
    fun a_label_waiting_to_be_sent_shows_no_review_tag() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state =
                        PoleListUiState.Success(
                            poles =
                                listOf(
                                    pole(serverPhotoId = "SERVER-PH-1", syncStatus = SyncStatus.DONE).copy(
                                        hasPendingReview = true,
                                    ),
                                ),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("Đã xác nhận").assertDoesNotExist()
    }

    @Test
    fun a_photo_waiting_for_the_manager_shows_no_decision_tag() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state =
                        PoleListUiState.Success(
                            poles =
                                listOf(
                                    pole(serverPhotoId = "SERVER-PH-1", syncStatus = SyncStatus.DONE).copy(
                                        hasPendingDecision = true,
                                    ),
                                ),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("Chờ duyệt").assertDoesNotExist()
    }

    @Test
    fun report_method_sheet_choosing_the_gallery_option_calls_onCapturePole_with_GALLERY() {
        var capturedSource: PolePhotoCaptureSource? = null
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state = PoleListUiState.Success(poles = listOf(pole(poleId = "POLE-1"))),
                    onCapturePole = { _, source -> capturedSource = source },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("POLE-1").performClick()
        composeRule.onNodeWithText("Chọn ảnh từ thư viện").performClick()
        assertEquals(PolePhotoCaptureSource.GALLERY, capturedSource)
    }

    @Test
    fun report_rows_are_buttons_and_a_captured_row_says_it_will_retake() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state =
                        PoleListUiState.Success(
                            poles =
                                listOf(
                                    pole(),
                                    pole(poleId = "POLE-2", position = 2, syncStatus = SyncStatus.QUEUED_ONLINE),
                                ),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }

        fun clickLabel(label: String) =
            SemanticsMatcher("click label $label") { it.config.getOrNull(SemanticsActions.OnClick)?.label == label }
        composeRule
            .onNode(hasText("POLE-1", substring = true) and hasClickAction() and !hasTestTag("capture_next_pole"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(clickLabel("Chụp ảnh cột"))
        composeRule
            .onNode(hasText("POLE-2", substring = true) and hasClickAction() and !hasTestTag("capture_next_pole"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(clickLabel("Chụp lại cột"))
    }

    private fun showRow(lux: PoleLuxInfo?) {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state = PoleListUiState.Success(poles = listOf(pole().copy(lux = lux))),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
    }

    @Test
    fun a_row_shows_the_lux_measured_with_its_photo() {
        showRow(PoleLuxInfo(0.83, isSyncFailed = false))

        composeRule.onNodeWithTag("pole_lux_POLE-1", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("0,83 lux", useUnmergedTree = true).assertExists()
    }

    @Test
    fun a_row_marks_a_lux_reading_that_failed_to_sync() {
        showRow(PoleLuxInfo(0.83, isSyncFailed = true))

        composeRule.onNodeWithText("0,83 lux, chưa gửi được", useUnmergedTree = true).assertExists()
    }

    @Test
    fun a_row_without_lux_has_no_lux_chip() {
        showRow(null)

        composeRule.onNodeWithTag("pole_lux_POLE-1", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun a_row_flags_an_ai_reading_that_differs_from_the_capture_label() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state =
                        PoleListUiState.Success(
                            poles =
                                listOf(
                                    pole(serverPhotoId = "PH-1", syncStatus = SyncStatus.DONE)
                                        .copy(observation = Observation.ON, aiStatus = "available", cvState = "off"),
                                    pole(
                                        poleId = "POLE-2",
                                        position = 2,
                                        serverPhotoId = "PH-2",
                                        syncStatus = SyncStatus.DONE,
                                    )
                                        .copy(observation = Observation.ON, aiStatus = "available", cvState = "on"),
                                ),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithTag("pole_ai_disagrees_POLE-1", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("AI: Đèn tắt", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("pole_ai_disagrees_POLE-2", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun a_row_still_to_capture_shows_a_chevron_too() {
        showRow(null)

        composeRule.onNodeWithTag("pole_chevron_POLE-1", useUnmergedTree = true).assertExists()
    }

    @Test
    fun a_pole_without_a_position_can_only_be_skipped() {
        val item = com.luxmap.feature.survey.data.PoleListItem("POLE-1", null, null, null, "unknown")
        var skipped: String? = null
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state = PoleListUiState.Success(listOf(pole().copy(identification = item))),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                    onSkipPole = { _, reason -> skipped = reason },
                )
            }
        }
        composeRule.onNodeWithText("Cột chưa có vị trí").assertExists().performClick()
        composeRule.onNodeWithText("Cột chưa có vị trí GPS. Hãy bỏ qua cột này.").assertExists()
        composeRule.onNodeWithText("Chụp ảnh").assertDoesNotExist()
        composeRule.onNodeWithText("Bỏ qua cột này").performClick()
        composeRule.onAllNodesWithText("Cột chưa có vị trí").onLast().performClick()
        assertEquals("Cột chưa có vị trí", skipped)
    }

    @Test
    fun a_pole_can_be_skipped_with_a_typed_reason() {
        var skipped: String? = null
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state = PoleListUiState.Success(listOf(pole())),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                    onSkipPole = { _, reason -> skipped = reason },
                )
            }
        }
        composeRule.onNodeWithText("POLE-1").performClick()
        composeRule.onNodeWithText("Bỏ qua cột này").performScrollTo().performClick()
        composeRule.onNodeWithTag("skip_reason_other").performScrollTo().performClick()
        composeRule.onNodeWithTag("skip_reason_other_confirm").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("skip_reason_other_input").performTextInput("  Đèn bị dây điện che  ")
        composeRule.onNodeWithTag("skip_reason_other_confirm").performScrollTo().assertIsEnabled().performClick()
        assertEquals("Đèn bị dây điện che", skipped)
    }

    @Test
    fun a_survey_that_failed_to_send_offers_to_reopen_it() {
        var reopened = false
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state = PoleListUiState.Success(listOf(pole()), submissionStatus = SurveySubmissionStatus.FAILED),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                    onReopen = { reopened = true },
                )
            }
        }
        composeRule.onNodeWithText("Đã gửi khảo sát").assertDoesNotExist()
        composeRule.onNodeWithText("Mở lại").performClick()
        assertTrue(reopened)
    }

    @Test
    fun the_progress_strip_counts_done_poles_and_flags_uploads_that_need_attention() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state =
                        PoleListUiState.Success(
                            poles =
                                listOf(
                                    pole(poleId = "POLE-1", syncStatus = SyncStatus.DONE)
                                        .copy(observation = Observation.ON),
                                    pole(poleId = "POLE-2", position = 2, syncStatus = SyncStatus.FAILED)
                                        .copy(observation = Observation.OFF),
                                    pole(poleId = "POLE-3", position = 3, syncStatus = SyncStatus.QUEUED_ONLINE)
                                        .copy(observation = Observation.OFF),
                                    pole(poleId = "POLE-4", position = 4).copy(skipReason = "Bị che"),
                                ),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("Xong 3/4 cột").assertExists()
        composeRule.onNodeWithTag("route_progress").assertExists()
        composeRule.onNodeWithText("1 bỏ qua").assertExists()
        composeRule.onNodeWithText("1 gửi lỗi").assertExists()
        composeRule.onNodeWithText("1 chờ gửi").assertExists()
        composeRule.onNodeWithTag("overview_on", useUnmergedTree = true).assert(hasAnyDescendant(hasText("1")))
        composeRule.onNodeWithTag("overview_off", useUnmergedTree = true).assert(hasAnyDescendant(hasText("2")))
        composeRule.onNodeWithTag("overview_unsure", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun the_first_pole_left_is_marked_next_and_the_others_are_not_yet_photographed() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state =
                        PoleListUiState.Success(
                            poles =
                                listOf(
                                    pole(poleId = "POLE-1").copy(observation = Observation.ON),
                                    pole(poleId = "POLE-2", position = 2),
                                    pole(poleId = "POLE-3", position = 3),
                                ),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("Tiếp theo").assertExists()
        assertEquals(1, composeRule.onAllNodesWithText("Chưa chụp").fetchSemanticsNodes().size)
    }

    @Test
    fun a_just_saved_pole_is_announced_without_a_shortcut_to_the_next_one() {
        var shown = false
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state =
                        PoleListUiState.Success(
                            poles =
                                listOf(
                                    pole(poleId = "POLE-1").copy(observation = Observation.ON),
                                    pole(poleId = "POLE-2", position = 2),
                                ),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                    justSavedPoleId = "POLE-1",
                    onJustSavedShown = { shown = true },
                )
            }
        }
        composeRule.onNodeWithText("Đã lưu POLE-1").assertIsDisplayed()
        assertTrue(shown)

        composeRule.onNodeWithText("Chụp POLE-2").assertDoesNotExist()
    }

    @Test
    fun next_capture_reuses_the_method_only_after_an_explicit_tap() {
        var captures = 0
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state = PoleListUiState.Success(listOf(pole())),
                    onCapturePole = { _, _ -> captures++ },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("Đổi cách khảo sát").assertDoesNotExist()
        composeRule.onNodeWithTag("capture_next_pole").performClick()
        composeRule.onNodeWithText("Chụp ảnh").performClick()
        assertEquals(1, captures)
        composeRule.onNodeWithTag("report_method_sheet").assertDoesNotExist()
        composeRule.onNodeWithTag("capture_next_pole").performClick()
        assertEquals(2, captures)
        composeRule.onNodeWithTag("report_method_sheet").assertDoesNotExist()
        composeRule.onNodeWithText("Đổi cách khảo sát").performClick()
        composeRule.onNodeWithTag("report_method_sheet").assertIsDisplayed()
    }

    @Test
    fun tapping_existing_evidence_opens_it_before_offering_a_retake() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state =
                        PoleListUiState.Success(
                            listOf(pole().copy(filePath = "/data/photo.jpg", observation = Observation.ON)),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.onNode(hasText("POLE-1") and hasClickAction()).performClick()
        composeRule.onNodeWithText("Bằng chứng cột POLE-1").assertExists()
        composeRule.onNodeWithText("Lúc chụp: Sáng").assertExists()
        composeRule.onNodeWithText("Chụp lại ảnh").performClick()
        composeRule.onNodeWithTag("report_method_sheet").assertExists()
    }

    @Test
    fun a_long_route_only_builds_the_rows_on_screen() {
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-1",
                    state = PoleListUiState.Success(poles = (1..120).map { pole(poleId = "POLE-$it", position = it) }),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("POLE-120").assertDoesNotExist()
        composeRule
            .onNode(hasScrollToKeyAction() and !hasTestTag("pole_filter_chips"))
            .performScrollToKey("POLE-120")
        composeRule.onNodeWithText("POLE-120").assertExists()
    }

    @Test
    fun the_chip_of_a_route_picked_by_the_app_is_scrolled_into_view() {
        val done = { id: String, segment: Int ->
            routed(id, 1, "SEG-$segment", "Tuyến số $segment")
                .copy(serverPhotoId = "PH-$id", syncStatus = SyncStatus.DONE, observation = Observation.ON)
        }
        composeRule.setContent {
            LuxMapTheme {
                PoleListScreen(
                    workOrderId = "WO-9",
                    state =
                        PoleListUiState.Success(
                            poles = (1..8).map { done("P$it", it) } + routed("P9", 1, "SEG-9", "Tuyến số 9"),
                        ),
                    onCapturePole = { _, _ -> },
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Tuyến số 9 0/1").assertIsSelected().assertIsDisplayed()
    }
}
