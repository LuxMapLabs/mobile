package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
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
                    onConfirmStatus = { id, status -> confirmed.value = confirmed.value + (id to status) },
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
    fun only_disagreements_are_listed_and_keeping_the_label_never_adopts_the_ai() {
        var retaken: String? = null
        show(
            listOf(
                labelled("POLE-1", Observation.OFF, cvState = "on"),
                labelled("POLE-2", Observation.ON, cvState = "on"),
            ),
            onRetake = { poleId, _ -> retaken = poleId },
        )
        composeRule.onNodeWithTag("pole_survey_summary")
            .performScrollToNode(hasText("Cần đối chiếu với AI · 1 cột"))
        composeRule.onNodeWithText("Cần đối chiếu với AI · 1 cột").assertExists()
        composeRule.onNodeWithTag("mismatch_POLE-2").assertDoesNotExist()
        composeRule.onNodeWithTag("pole_survey_summary").performScrollToNode(hasText("Chụp lại"))
        composeRule.onNodeWithText("Chụp lại").performScrollTo().performClick()
        assertEquals("POLE-1", retaken)
        composeRule.onNodeWithText("Xác nhận").performScrollTo().performClick()
        composeRule.onNodeWithText("Đã giữ nhãn của bạn").assertExists()
        composeRule.onNodeWithText("AI: Đèn sáng (87%)").assertExists()
        composeRule.onNodeWithText("Bạn: Tắt").assertExists()
    }

    @Test
    fun photos_the_ai_has_not_read_yet_do_not_block_sending() {
        var submitted = false
        show(
            listOf(labelled("POLE-1", Observation.ON, cvState = null, aiStatus = null)),
            onSubmit = { submitted = true },
        )
        // Nothing was read yet, so there is no agreement to claim.
        composeRule.onNodeWithText("AI trùng nhãn", substring = true).assertDoesNotExist()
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
        composeRule.onNodeWithText("AI trùng nhãn", substring = true).assertDoesNotExist()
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

        composeRule.onNodeWithTag("pole_survey_summary").performScrollToNode(hasText("Bạn: Sáng"))
        composeRule.onNodeWithText("Bạn: Sáng").assertExists()
        composeRule.onNodeWithText("AI không đọc được ảnh").assertExists()
    }
}
