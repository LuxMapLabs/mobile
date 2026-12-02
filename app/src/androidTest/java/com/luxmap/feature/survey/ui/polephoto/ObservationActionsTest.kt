package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.luxmap.core.theme.LuxMapTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ObservationActionsTest {
    @get:Rule val composeRule = createComposeRule()

    private fun show(
        isSaving: Boolean = false,
        observeEnabled: Boolean = true,
        onObserve: (Observation) -> Unit = {},
        onRetake: () -> Unit = {},
    ) {
        composeRule.setContent {
            LuxMapTheme(forceDark = true) {
                ObservationActions(
                    isSaving = isSaving,
                    retakeLabel = "Chụp lại",
                    onObserve = onObserve,
                    onRetake = onRetake,
                    observeEnabled = observeEnabled,
                )
            }
        }
    }

    @Test
    fun the_question_and_the_three_answers_are_shown() {
        show()

        composeRule.onNodeWithText("Đèn đang thế nào?").assertExists()
        composeRule.onNodeWithTag("observe_on").assertExists()
        composeRule.onNodeWithTag("observe_off").assertExists()
        composeRule.onNodeWithTag("observe_unsure").assertExists()
        composeRule.onNodeWithText("Chụp lại").assertExists()
    }

    @Test
    fun each_answer_reports_the_matching_label() {
        val picked = mutableListOf<Observation>()
        show(onObserve = { picked += it })

        composeRule.onNodeWithTag("observe_on").performClick()
        composeRule.onNodeWithTag("observe_off").performClick()
        composeRule.onNodeWithTag("observe_unsure").performClick()

        assertEquals(listOf(Observation.ON, Observation.OFF, Observation.UNSURE), picked)
    }

    @Test
    fun retaking_is_reported() {
        var retaken = false
        show(onRetake = { retaken = true })

        composeRule.onNodeWithText("Chụp lại").performClick()

        assertTrue(retaken)
    }

    @Test
    fun saving_locks_every_action() {
        show(isSaving = true)

        composeRule.onNodeWithText("Đang lưu…").assertExists()
        composeRule.onNodeWithTag("observe_on").assertIsNotEnabled()
        composeRule.onNodeWithTag("observe_off").assertIsNotEnabled()
        composeRule.onNodeWithTag("observe_unsure").assertIsNotEnabled()
        composeRule.onNodeWithText("Chụp lại").assertIsNotEnabled()
    }

    @Test
    fun an_unusable_clip_locks_the_answers_but_still_allows_retaking() {
        show(observeEnabled = false)

        composeRule.onNodeWithTag("observe_on").assertIsNotEnabled()
        composeRule.onNodeWithTag("observe_unsure").assertIsNotEnabled()
        composeRule.onNodeWithText("Chụp lại").assertIsEnabled()
    }

    private fun stageHeightShare(fillStage: Boolean): Float {
        composeRule.setContent {
            LuxMapTheme(forceDark = true) {
                PoleMediaPreviewScaffold(
                    poleId = "Cột 5/11, LB-008",
                    isSaving = false,
                    onClose = {},
                    footer = { Text("Đo lux (tuỳ chọn)") },
                    fillStage = fillStage,
                    media = { Box(Modifier.fillMaxSize().testTag("stage")) },
                    actions = { Text("actions") },
                )
            }
        }
        val stage = composeRule.onNodeWithTag("stage").fetchSemanticsNode().size.height
        val root = composeRule.onRoot().fetchSemanticsNode().size.height
        return stage.toFloat() / root
    }

    @Test
    fun the_photo_takes_most_of_the_screen_when_the_stage_fills_the_space() {
        assertTrue(stageHeightShare(fillStage = true) > 0.5f)
    }
}
