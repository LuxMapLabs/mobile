package com.luxmap.feature.workorder.ui.detail.sections

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.feature.workorder.data.FeederRepair
import com.luxmap.feature.workorder.ui.detail.FeederChoice
import com.luxmap.feature.workorder.ui.detail.FeederRepairAction
import com.luxmap.feature.workorder.ui.detail.FeederRepairAvailability
import com.luxmap.feature.workorder.ui.detail.FeederRepairUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FeederRepairSectionTest {
    @get:Rule val rule = createComposeRule()

    private val calls = mutableListOf<String>()
    private val open = FeederRepair("FDR-1", "2026-11-27T03:00:00Z", null)
    private val done = FeederRepair("FDR-2", "2026-11-27T03:00:00Z", "2026-11-27T03:30:00Z")

    private fun show(
        state: FeederRepairUiState = FeederRepairUiState(),
        availability: FeederRepairAvailability = FeederRepairAvailability.AVAILABLE,
    ) = rule.setContent {
        LuxMapTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FeederRepairSection(
                    state = state,
                    availability = availability,
                    onStart = { calls += "start:$it" },
                    onFinish = { calls += "finish:$it" },
                    onStartAnother = { calls += "another" },
                    onFeederChosen = { calls += "chosen:$it" },
                    onDismissChoice = { calls += "dismiss" },
                )
            }
        }
    }

    @Test
    fun start_lets_the_server_pick_the_feeder() {
        show()
        rule.onNodeWithText("Báo bắt đầu sửa chữa").performClick()
        assertEquals(listOf("start:null"), calls)
    }

    @Test
    fun a_hidden_section_draws_nothing() {
        show(availability = FeederRepairAvailability.HIDDEN)
        rule.onNodeWithText("Thông báo sửa chữa").assertDoesNotExist()
    }

    @Test
    fun offline_locks_the_button_and_says_why() {
        show(availability = FeederRepairAvailability.NEEDS_CONNECTION)
        rule.onNodeWithText("Báo bắt đầu sửa chữa").assertIsNotEnabled()
        rule.onNodeWithText("Cần có mạng", substring = true).assertExists()
    }

    @Test
    fun sending_locks_the_button() {
        show(FeederRepairUiState(isSending = true))
        rule.onNodeWithText("Đang gửi…").assertIsNotEnabled()
    }

    @Test
    fun finish_asks_before_sending() {
        show(FeederRepairUiState(repairs = listOf(open)))
        rule.onNodeWithText("Đang sửa chữa").assertExists()
        rule.onNodeWithText("Báo bắt đầu sửa chữa").assertDoesNotExist()
        rule.onNodeWithText("Báo sửa xong").performScrollTo().performClick()
        assertEquals(emptyList<String>(), calls)
        rule.onNodeWithText("Chưa xong").performClick()
        rule.onNodeWithText("Báo sửa xong?").assertDoesNotExist()
        rule.onNodeWithText("Báo sửa xong").performClick()
        rule.onNodeWithText("Báo sửa xong?").assertExists()
        rule.onNodeWithText("Chưa xong").assertIsEnabled()
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun a_finished_feeder_can_be_repaired_again_and_others_offered() {
        show(FeederRepairUiState(repairs = listOf(done), options = listOf("FDR-2", "FDR-3")))
        rule.onNodeWithText("Đã sửa xong").assertExists()
        rule.onNodeWithText("Báo sửa lại").performScrollTo().performClick()
        rule.onNodeWithText("Báo sửa chữa mạch khác").performScrollTo().performClick()
        assertEquals(listOf("start:FDR-2", "another"), calls)
    }

    @Test
    fun a_choice_lists_the_feeders() {
        show(FeederRepairUiState(choice = FeederChoice(FeederRepairAction.START, listOf("FDR-1", "FDR-2"))))
        rule.onNodeWithText("Chọn mạch để báo sửa chữa").assertExists()
        rule.onNodeWithText("Mạch FDR-2").performClick()
        assertEquals(listOf("chosen:FDR-2"), calls)
    }

    @Test
    fun an_error_is_shown_and_the_button_stays_usable() {
        show(FeederRepairUiState(error = "Mạch này đang được sửa trong một lệnh khác."))
        rule.onNodeWithText("Mạch này đang được sửa trong một lệnh khác.").assertExists()
        rule.onNodeWithText("Báo bắt đầu sửa chữa").assertIsEnabled()
    }
}
