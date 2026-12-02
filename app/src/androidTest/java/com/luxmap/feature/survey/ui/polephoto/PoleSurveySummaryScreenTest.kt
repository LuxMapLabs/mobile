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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.luxmap.core.theme.LuxMapTheme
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
        composeRule.onNodeWithText("Báo cáo đang chờ gửi").assertExists()
        composeRule.onNodeWithText("Đã nộp báo cáo").assertDoesNotExist()
        assertEquals(0, acknowledged)
        composeRule.onNodeWithTag("submitted_dialog_confirm").performClick()
        assertEquals(1, acknowledged)
    }

    @Test
    fun the_submitted_dialog_updates_in_place_and_stays_closed_once_acknowledged() {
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
        composeRule.onNodeWithText("Báo cáo đang chờ gửi").assertExists()

        status.value = SurveySubmissionStatus.SYNCED
        composeRule.onAllNodesWithTag("submitted_dialog").assertCountEquals(1)
        composeRule.onNodeWithText("Báo cáo đang chờ gửi").assertDoesNotExist()
        composeRule.onNodeWithText("Đã nộp báo cáo").assertExists()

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
    fun synced_dialog_confirms_delivery() {
        show(
            listOf(labelled("POLE-1", Observation.ON, cvState = "on")),
            submissionStatus = SurveySubmissionStatus.SYNCED,
        )
        composeRule.onNodeWithText("Đã nộp báo cáo").assertExists()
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
        composeRule.onNodeWithTag("pole_survey_summary").performScrollToNode(hasText("Cần đối chiếu · 1 cột"))
        composeRule.onNodeWithTag("pole_survey_summary").performScrollToNode(hasTestTag("confirm_card_POLE-1"))
        composeRule.onNodeWithText("Lúc chụp: Tắt").assertExists()
        composeRule.onNodeWithText("AI: Đèn sáng (87%)").assertExists()

        composeRule.onNodeWithText("Chụp lại").performScrollTo().performClick()
        assertEquals("POLE-1", retaken)

        composeRule.onNode(hasText("Sáng") and hasClickAction()).performScrollTo().performClick()
        composeRule.onNodeWithText("Xác nhận").performScrollTo().performClick()
        composeRule.onNodeWithText("Đã xác nhận: Sáng").assertExists()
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

        composeRule.onNodeWithText("Đổi lại").performScrollTo().performClick()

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

        composeRule.onNodeWithTag("confirm_note_POLE-1").performScrollTo().performTextInput("Cây che một phần")
        composeRule.onNode(hasText("Tắt") and hasClickAction()).performScrollTo().performClick()
        composeRule.onNodeWithText("Xác nhận").performScrollTo().performClick()

        composeRule.onNodeWithText("Đã xác nhận: Tắt").assertExists()
        assertEquals(listOf<String?>("Cây che một phần"), notes)
        composeRule.onNodeWithText("Gửi khảo sát").assertIsEnabled()
    }

    @Test
    fun poles_that_agree_with_the_ai_are_folded_away() {
        show(
            listOf(
                labelled("POLE-1", Observation.ON, cvState = "on"),
                labelled("POLE-2", Observation.OFF, cvState = "off"),
            ),
        )
        composeRule.onNodeWithText("Khớp AI · 2 cột").assertExists()
        composeRule.onNodeWithTag("matching_poles").assertDoesNotExist()

        composeRule.onNodeWithText("Xem").performScrollTo().performClick()

        composeRule.onNodeWithTag("matching_poles").assertExists()
        composeRule.onNodeWithText("POLE-2 · Tắt").assertExists()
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
        composeRule.onNodeWithText("Cần đối chiếu", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Khớp AI", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Gửi khảo sát").assertExists()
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
}
