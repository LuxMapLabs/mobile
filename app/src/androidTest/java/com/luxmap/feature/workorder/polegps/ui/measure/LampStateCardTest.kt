package com.luxmap.feature.workorder.polegps.ui.measure

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.feature.workorder.polegps.data.ObservedLampState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.io.File

class LampStateCardTest {
    @get:Rule val rule = createComposeRule()
    private val selected = mutableStateOf<ObservedLampState?>(null)

    private fun show(accepts: Boolean) =
        rule.setContent {
            LuxMapTheme {
                PhotoPreview(
                    file = File("p.jpg"),
                    poleLabel = "Cột 1",
                    isSaving = false,
                    fix = null,
                    onConfirm = {},
                    onRetake = {},
                    onClose = {},
                    acceptsLampState = accepts,
                    lampState = selected.value,
                    onLampStateSelected = { selected.value = it },
                )
            }
        }

    @Test
    fun label_defaults_to_not_recorded_and_can_be_chosen_and_cleared() {
        show(accepts = true)
        rule.onNodeWithText("Không rõ").assertDoesNotExist()
        rule.onNodeWithText("Đèn sáng").performScrollTo().assertIsNotSelected()
        rule.onNodeWithText("Đèn tắt").performScrollTo().assertIsNotSelected()
        rule.onNodeWithText("Bỏ chọn").assertDoesNotExist()
        rule.onNodeWithText("Đèn tắt").performClick()
        rule.runOnIdle { assertEquals(ObservedLampState.OFF, selected.value) }
        rule.onNodeWithText("Đèn tắt").assertIsSelected()
        rule.onNodeWithText("Bỏ chọn").performScrollTo().performClick()
        rule.runOnIdle { assertNull(selected.value) }
        rule.onNodeWithText("Bỏ chọn").assertDoesNotExist()
    }

    @Test
    fun a_kept_position_requires_a_state_and_offers_no_clear() {
        selected.value = ObservedLampState.ON
        rule.setContent {
            LuxMapTheme {
                LampStateCard(
                    selected = selected.value,
                    onSelect = { selected.value = it },
                    enabled = true,
                    required = true,
                )
            }
        }
        rule.onNodeWithText("Trạng thái đèn khi chụp (bắt buộc)").assertExists()
        rule.onNodeWithText("Đèn sáng").assertIsSelected()
        rule.onNodeWithText("Bỏ chọn").assertDoesNotExist()
    }

    @Test
    fun a_pole_with_a_position_is_not_asked_about_its_lamp() {
        show(accepts = false)
        rule.onNodeWithText("Đèn tắt").assertDoesNotExist()
    }
}
