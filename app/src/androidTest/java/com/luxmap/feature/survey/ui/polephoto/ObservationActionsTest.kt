package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.luxmap.core.theme.LuxMapTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ObservationActionsTest {
    @get:Rule val composeRule = createComposeRule()

    private fun show(
        isSaving: Boolean = false,
        observeEnabled: Boolean = true,
        onObserve: (Observation) -> Unit = {},
    ) {
        composeRule.setContent {
            LuxMapTheme(forceDark = true) {
                ObservationActions(
                    isSaving = isSaving,
                    onObserve = onObserve,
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
    fun saving_locks_every_action() {
        show(isSaving = true)

        composeRule.onNodeWithText("Đang lưu…").assertExists()
        composeRule.onNodeWithTag("observe_on").assertIsNotEnabled()
        composeRule.onNodeWithTag("observe_off").assertIsNotEnabled()
        composeRule.onNodeWithTag("observe_unsure").assertIsNotEnabled()
    }

    @Test
    fun an_unusable_clip_locks_the_answers() {
        show(observeEnabled = false)

        composeRule.onNodeWithTag("observe_on").assertIsNotEnabled()
        composeRule.onNodeWithTag("observe_unsure").assertIsNotEnabled()
    }
}
