package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.SyncStatus
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private fun labelled(
    poleId: String,
    observation: Observation,
    cvState: String?,
    aiStatus: String? = "available",
) = PoleListRowState(
    poleId = poleId,
    position = 1,
    fixtureStatus = "normal",
    serverPhotoId = null,
    syncStatus = null,
    observation = observation,
    filePath = "/data/$poleId.jpg",
    aiStatus = aiStatus,
    cvState = cvState,
    confidence = 0.87,
    localMediaId = poleId,
)

class PoleSurveySummaryScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private val notes = mutableListOf<String?>()

    private fun show(
        poles: List<PoleListRowState>,
        onRetake: (String, String) -> Unit = { _, _ -> },
        onSubmit: () -> Unit = {},
        onSubmittedAcknowledged: () -> Unit = {},
        submissionStatus: SurveySubmissionStatus = SurveySubmissionStatus.EDITING,
        onWaiveLux: (String, String) -> Unit = { _, _ -> },
    ) {
        val confirmed = mutableStateOf(emptyMap<String, Observation>())
        composeRule.setContent {
            LuxMapTheme {
                PoleSurveySummaryScreen(
                    state =
                        PoleListUiState.Success(
                            poles.map { row ->
                                confirmed.value[row.localMediaId]
                                    ?.let { row.copy(isAiComparisonAcknowledged = true, chosenStatus = it) }
                                    ?: row
                            },
                            submissionStatus = submissionStatus,
                        ),
                    onBack = {},
                    onRetake = onRetake,
                    onSubmit = onSubmit,
                    onConfirmStatus = { id, status, note ->
                        confirmed.value = confirmed.value + (id to status)
                        notes += note
                    },
                    onChangeStatus = { id -> confirmed.value = confirmed.value - id },
                    onSubmittedAcknowledged = onSubmittedAcknowledged,
                    onWaiveLux = onWaiveLux,
                )
            }
        }
    }

    @Test
    fun queued_dialog_leaves_the_summary_only_after_acknowledged() {
        var acknowledged = 0
        show(
            listOf(labelled("POLE-1", Observation.ON, cvState = "on")),
            onSubmittedAcknowledged = { acknowledged++ },
            submissionStatus = SurveySubmissionStatus.PENDING,
        )
        composeRule.onNodeWithText("Đã lưu báo cáo").assertExists()
        assertEquals(0, acknowledged)
        composeRule.onNodeWithTag("submitted_dialog_confirm").performClick()
        assertEquals(1, acknowledged)
    }

    @Test
    fun the_saved_dialog_keeps_its_wording_when_sync_finishes_and_stays_closed_once_read() {
        val status = mutableStateOf(SurveySubmissionStatus.PENDING)
        var acknowledged = 0
        composeRule.setContent {
            LuxMapTheme {
                PoleSurveySummaryScreen(
                    state =
                        PoleListUiState.Success(
                            listOf(labelled("POLE-1", Observation.ON, cvState = "on")),
                            submissionStatus = status.value,
                        ),
                    onBack = {},
                    onRetake = { _, _ -> },
                    onSubmit = {},
                    onConfirmStatus = { _, _, _ -> },
                    onChangeStatus = {},
                    onSubmittedAcknowledged = { acknowledged++ },
                )
            }
        }
        composeRule.onAllNodesWithTag("submitted_dialog").assertCountEquals(1)
        composeRule.onNodeWithText("Đã lưu báo cáo").assertExists()

        status.value = SurveySubmissionStatus.SYNCED
        composeRule.onAllNodesWithTag("submitted_dialog").assertCountEquals(1)
        composeRule.onNodeWithText("Đã lưu báo cáo").assertExists()
        composeRule.onNodeWithText("Đã nộp báo cáo").assertDoesNotExist()

        composeRule.onNodeWithTag("submitted_dialog_confirm").performClick()
        assertEquals(1, acknowledged)
        composeRule.onAllNodesWithTag("submitted_dialog").assertCountEquals(0)
    }

    @Test
    fun the_submitted_dialog_does_not_come_back_when_sync_finishes_after_acknowledging() {
        val status = mutableStateOf(SurveySubmissionStatus.PENDING)
        composeRule.setContent {
            LuxMapTheme {
                PoleSurveySummaryScreen(
                    state =
                        PoleListUiState.Success(
                            listOf(labelled("POLE-1", Observation.ON, cvState = "on")),
                            submissionStatus = status.value,
                        ),
                    onBack = {},
                    onRetake = { _, _ -> },
                    onSubmit = {},
                    onConfirmStatus = { _, _, _ -> },
                    onChangeStatus = {},
                )
            }
        }
        composeRule.onNodeWithTag("submitted_dialog_confirm").performClick()
        composeRule.onAllNodesWithTag("submitted_dialog").assertCountEquals(0)

        status.value = SurveySubmissionStatus.SYNCED

        composeRule.onAllNodesWithTag("submitted_dialog").assertCountEquals(0)
    }

    @Test
    fun a_survey_already_delivered_shows_the_same_saved_dialog() {
        show(
            listOf(labelled("POLE-1", Observation.ON, cvState = "on")),
            submissionStatus = SurveySubmissionStatus.SYNCED,
        )
        composeRule.onNodeWithText("Đã lưu báo cáo").assertExists()
    }

    @Test
    fun no_submitted_dialog_before_sending() {
        show(listOf(labelled("POLE-1", Observation.ON, cvState = "on")))
        composeRule.onNodeWithTag("submitted_dialog").assertDoesNotExist()
    }

    @Test
    fun a_disputed_pole_blocks_sending_until_its_status_is_confirmed() {
        var retaken: String? = null
        var submitted = false
        show(
            listOf(
                labelled("POLE-1", Observation.OFF, cvState = "on"),
                labelled("POLE-2", Observation.ON, cvState = "on"),
            ),
            onRetake = { poleId, _ -> retaken = poleId },
            onSubmit = { submitted = true },
        )
        composeRule.onNodeWithText("Còn 1 cột cần xác nhận").assertExists()
        composeRule.onNodeWithText("Gửi khảo sát").assertIsNotEnabled()
        composeRule.onNodeWithTag("confirm_card_POLE-2").assertDoesNotExist()
        composeRule.onNodeWithTag("pole_survey_summary").performScrollToNode(hasText("Cần xử lý · đã xác nhận 0/1"))
        composeRule.onNodeWithTag("pole_survey_summary").performScrollToNode(hasTestTag("confirm_card_POLE-1"))
        composeRule.onNodeWithText("Lúc chụp: Tắt").assertExists()
        composeRule.onNodeWithText("AI: Đèn sáng (87%)").assertExists()

        composeRule.onNodeWithText("Chụp lại ảnh").performScrollTo().performClick()
        assertEquals("POLE-1", retaken)

        composeRule.onNode(hasText("Sáng") and hasClickAction()).performScrollTo().performClick()
        composeRule.onNodeWithText("Xác nhận").performScrollTo().performClick()
        composeRule.onNodeWithText("Đã xác nhận: Sáng").assertExists()
        composeRule.onNodeWithText("Chụp lại ảnh").assertDoesNotExist()
        assertEquals(listOf<String?>(null), notes)
        composeRule.onNodeWithText("Còn 1 cột cần xác nhận").assertDoesNotExist()

        composeRule.onNodeWithText("Gửi khảo sát").performClick()
        composeRule.onNodeWithTag("confirm_survey_complete").performClick()
        assertEquals(true, submitted)
    }

    @Test
    fun a_confirmed_status_can_be_changed_back() {
        show(listOf(labelled("POLE-1", Observation.OFF, cvState = "on")))
        composeRule.onNodeWithTag("pole_survey_summary").performScrollToNode(hasTestTag("confirm_card_POLE-1"))
        composeRule.onNodeWithText("Xác nhận").performScrollTo().performClick()
        composeRule.onNodeWithText("Đã xác nhận: Tắt").assertExists()

        composeRule.onNodeWithText("Đổi").performScrollTo().performClick()

        composeRule.onNodeWithText("Đã xác nhận: Tắt").assertDoesNotExist()
        composeRule.onNodeWithText("Còn 1 cột cần xác nhận").assertExists()
    }

    @Test
    fun an_unsure_pole_must_be_settled_even_before_the_ai_has_read_it() {
        show(listOf(labelled("POLE-1", Observation.UNSURE, cvState = null, aiStatus = null)))
        composeRule.onNodeWithTag("pole_survey_summary").performScrollToNode(hasTestTag("confirm_card_POLE-1"))
        composeRule.onNodeWithText("AI chưa có kết quả").assertExists()
        composeRule.onNodeWithText("Xác nhận").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithText("Gửi khảo sát").assertIsNotEnabled()

        composeRule.onNodeWithTag("confirm_note_POLE-1").assertDoesNotExist()
        composeRule.onNodeWithTag("add_note_POLE-1").performScrollTo().performClick()
        composeRule.onNodeWithTag("confirm_note_POLE-1").performScrollTo().performTextInput("Cây che một phần")
        composeRule.onNode(hasText("Tắt") and hasClickAction()).performScrollTo().performClick()
        composeRule.onNodeWithText("Xác nhận").performScrollTo().performClick()

        composeRule.onNodeWithText("Đã xác nhận: Tắt").assertExists()
        assertEquals(listOf<String?>("Cây che một phần"), notes)
        composeRule.onNodeWithText("Gửi khảo sát").assertIsEnabled()
    }

    @Test
    fun poles_that_agree_with_the_ai_are_a_collapsed_list_without_actions() {
        show(
            listOf(
                labelled("POLE-1", Observation.ON, cvState = "on"),
                labelled("POLE-2", Observation.OFF, cvState = "off"),
            ),
        )
        composeRule.onNodeWithText("Khớp AI · 2 cột").assertExists()
        composeRule.onNodeWithTag("match_card_POLE-2").assertDoesNotExist()
        composeRule.onNodeWithTag("match_group_header").performClick()
        composeRule.onNodeWithTag("pole_survey_summary").performScrollToNode(hasTestTag("match_card_POLE-2"))
        composeRule.onNodeWithTag("match_card_POLE-2").assertExists()
        composeRule.onNodeWithText("Lúc chụp: Tắt").assertExists()
        composeRule.onNodeWithText("AI: Đèn tắt (87%)").assertExists()
        composeRule.onNodeWithText("Xác nhận").assertDoesNotExist()
        composeRule.onNodeWithText("Chụp lại ảnh").assertDoesNotExist()
        composeRule.onNodeWithText("Gửi khảo sát").assertIsEnabled()
    }

    @Test
    fun photos_the_ai_has_not_read_yet_do_not_block_sending() {
        var submitted = false
        show(
            listOf(labelled("POLE-1", Observation.ON, cvState = null, aiStatus = null)),
            onSubmit = { submitted = true },
        )
        // Nothing was read yet, so there is no agreement to claim.
        composeRule.onNodeWithText("Khớp AI", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Gửi khảo sát").performClick()
        composeRule.onNodeWithTag("confirm_survey_complete").performClick()
        assertEquals(true, submitted)
    }

    @Test
    fun a_route_with_every_pole_skipped_shows_no_ai_comparison() {
        show(
            listOf(
                PoleListRowState(
                    poleId = "POLE-1",
                    position = 1,
                    fixtureStatus = "normal",
                    serverPhotoId = null,
                    syncStatus = null,
                    skipReason = "Không tiếp cận được",
                ),
            ),
        )
        composeRule.onNodeWithText("Cần xử lý", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Khớp AI", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Gửi khảo sát").assertExists()
    }

    @Test
    fun a_multi_route_survey_names_the_route_of_each_pole_and_counts_the_routes() {
        fun onRoute(
            row: PoleListRowState,
            code: String,
            segmentId: String,
            route: String,
        ) = row.copy(
            identification =
                com.luxmap.feature.survey.data.PoleListItem(
                    row.poleId,
                    1,
                    10.0,
                    106.0,
                    "normal",
                    segmentId = segmentId,
                    externalRef = code,
                    segmentExternalRef = route,
                ),
        )
        show(
            listOf(
                onRoute(labelled("POLE-1", Observation.ON, cvState = "off"), "LB-001", "SEG-001", "QL-1A"),
                onRoute(labelled("POLE-2", Observation.ON, cvState = "on"), "LB-101", "SEG-003", "ĐT-742"),
            ),
        )

        composeRule.onNodeWithText("2 tuyến").assertExists()
        composeRule.onNodeWithText("Cột 1 · LB-001 · QL-1A").assertExists()
        composeRule.onNodeWithTag("pole_survey_summary").performScrollToNode(hasText("Cả 2 tuyến · 2 cột"))
        composeRule.onNodeWithText("Cả 2 tuyến · 2 cột").assertExists()
    }

    @Test
    fun the_summary_opens_with_the_same_overview_as_the_pole_list() {
        show(
            listOf(
                labelled("POLE-1", Observation.ON, cvState = "on"),
                labelled("POLE-2", Observation.OFF, cvState = "off"),
            ),
        )

        composeRule.onNodeWithText("Toàn tuyến · 2 cột").assertExists()
        composeRule.onNodeWithText("Xong 2/2 cột").assertExists()
        composeRule.onNodeWithTag("overview_on", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("overview_off", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("overview_unsure", useUnmergedTree = true).assertExists()
    }

    @Test
    fun a_photo_the_ai_could_not_read_is_listed_beside_the_engineers_label() {
        show(listOf(labelled("POLE-1", Observation.ON, cvState = null)))

        composeRule.onNodeWithTag("pole_survey_summary").performScrollToNode(hasText("Lúc chụp: Sáng"))
        composeRule.onNodeWithText("Lúc chụp: Sáng").assertExists()
        composeRule.onNodeWithText("AI không đọc được ảnh").assertExists()
    }

    @Test
    fun rejected_uploads_and_pending_ai_share_one_notice() {
        show(
            listOf(
                labelled("POLE-1", Observation.ON, cvState = null, aiStatus = null)
                    .copy(syncStatus = SyncStatus.FAILED),
                labelled("POLE-2", Observation.OFF, cvState = null, aiStatus = null),
            ),
        )

        composeRule.onNodeWithTag("summary_notes").assertExists()
        composeRule.onNodeWithText("Lưu ý").assertExists()
        composeRule.onNodeWithText("Máy chủ chưa nhận", substring = true).assertExists()
        composeRule.onNodeWithText("Chờ AI · 1 cột", substring = true).assertExists()
    }

    @Test
    fun only_one_disputed_pole_exposes_choices_until_the_next_is_confirmed() {
        show(
            listOf(
                labelled("POLE-1", Observation.OFF, cvState = "on"),
                labelled("POLE-2", Observation.OFF, cvState = "on"),
            ),
        )
        composeRule.onNodeWithText("Xác nhận").assertExists()
        composeRule.onNodeWithText("Xác nhận").performScrollTo().performClick()
        composeRule.onNodeWithTag("pole_survey_summary")
            .performScrollToNode(hasTestTag("confirm_card_POLE-2"))
        composeRule.onNodeWithContentDescription("Xem ảnh cột POLE-2").assertExists()
        composeRule.onNodeWithText("Xác nhận").assertExists()
    }

    @Test
    fun the_photo_can_be_opened_at_full_size_before_confirming() {
        show(listOf(labelled("POLE-1", Observation.OFF, cvState = "on")))
        composeRule.onNodeWithContentDescription("Xem ảnh cột POLE-1").performScrollTo().performClick()
        composeRule.onNodeWithTag("photo_viewer").assertExists()
        composeRule.onNodeWithContentDescription("Đóng ảnh").performClick()
        composeRule.onNodeWithText("Xác nhận").assertExists()
    }

    @Test
    fun a_failed_lux_requires_a_reason_before_sending_without_the_reading() {
        var waived: Pair<String, String>? = null
        show(
            listOf(labelled("POLE-1", Observation.ON, cvState = "on").copy(lux = PoleLuxInfo(12.0, true))),
            onWaiveLux = { id, reason -> waived = id to reason },
        )
        composeRule.onNodeWithText("Gửi thiếu số đo").performScrollTo().performClick()
        composeRule.onNodeWithText("Xác nhận lý do").assertIsNotEnabled()
        composeRule.onNodeWithText("Lý do (ít nhất 10 ký tự)").performTextInput("Máy đo lỗi khi đồng bộ")
        composeRule.onNodeWithText("Xác nhận lý do").performClick()
        assertEquals("POLE-1" to "Máy đo lỗi khi đồng bộ", waived)
    }
}
