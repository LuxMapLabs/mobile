package com.luxmap.feature.survey.ui.polephoto.lux

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.luxmap.core.theme.LuxMapTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class LuxMeasureCardTest {
    @get:Rule val composeRule = createComposeRule()

    private fun show(
        state: LuxCardUiState,
        onExpand: () -> Unit = {},
        onCollapse: () -> Unit = {},
        onRecord: () -> Unit = {},
        onRemeasure: () -> Unit = {},
    ) {
        composeRule.setContent {
            LuxMapTheme(forceDark = true) {
                LuxMeasureCard(
                    state = state,
                    isEnabled = true,
                    onExpand = onExpand,
                    onCollapse = onCollapse,
                    onPair = {},
                    onRequestPermission = {},
                    onEnableBluetooth = {},
                    onRetryConnect = {},
                    onRecord = onRecord,
                    onRemeasure = onRemeasure,
                )
            }
        }
    }

    @Test
    fun a_collapsed_step_is_one_row_offering_to_measure() {
        var expanded = false
        show(LuxCardUiState.Collapsed, onExpand = { expanded = true })

        composeRule.onNodeWithText("Đo lux · tuỳ chọn").assertExists()
        composeRule.onNodeWithText("Đo").performClick()
        assertTrue(expanded)
    }

    @Test
    fun a_live_reading_can_only_be_recorded_once_stable() {
        show(LuxCardUiState.Live(latestLux = 0.83, sampleCount = 5, requiredSamples = 12, stableLux = null))

        composeRule.onNodeWithText("Giữ yên máy đo… (5/12)").assertExists()
        composeRule.onNodeWithText("Ghi nhận").assertIsNotEnabled()
        composeRule.onNodeWithText("Không đo").assertExists()
    }

    @Test
    fun a_stable_live_reading_can_be_recorded() {
        var recorded = false
        show(
            LuxCardUiState.Live(latestLux = 0.83, sampleCount = 12, requiredSamples = 12, stableLux = 0.83),
            onRecord = { recorded = true },
        )

        composeRule.onNodeWithText("Ghi nhận").assertIsEnabled().performClick()
        assertTrue(recorded)
    }

    @Test
    fun a_recorded_reading_stays_relative_and_can_be_remeasured() {
        var remeasured = false
        show(LuxCardUiState.Recorded(lux = 12.4, measuredAt = Instant.now()), onRemeasure = { remeasured = true })

        composeRule.onNodeWithText("12,40 lux (tương đối)").assertExists()
        composeRule.onNodeWithText("Đo lại").performClick()
        assertTrue(remeasured)
    }
}
