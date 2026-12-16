package com.luxmap.core.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.LuxMapTheme
import org.junit.Rule
import org.junit.Test

class LuxCollapsibleSectionTest {
    @get:Rule val composeRule = createComposeRule()

    private fun state(value: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value)

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    @Test
    fun starts_collapsed_and_toggles_with_its_state_read_out() {
        composeRule.setContent {
            LuxMapTheme {
                LuxCollapsibleSection(title = "Ghi chú & lịch sử", summary = "2 ghi chú") {
                    Text("Nội dung ghi chú")
                }
            }
        }
        val header = composeRule.onNodeWithText("Ghi chú & lịch sử")
        header.assert(isButton).assert(state("Đã thu gọn")).assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Nội dung ghi chú").assertDoesNotExist()

        header.performClick()
        header.assert(state("Đã mở rộng"))
        composeRule.onNodeWithText("Nội dung ghi chú").assertExists()

        header.performClick()
        header.assert(state("Đã thu gọn"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Nội dung ghi chú").assertDoesNotExist()
    }

    @Test
    fun opens_on_its_own_when_something_needs_attention_later() {
        var failed by mutableStateOf(false)
        composeRule.setContent {
            LuxMapTheme {
                LuxCollapsibleSection(title = "Tệp đính kèm", summary = "1 tệp PDF", expandWhen = failed) {
                    Text("Tải lỗi. Chạm để thử lại.")
                }
            }
        }
        composeRule.onNodeWithText("Tải lỗi. Chạm để thử lại.").assertDoesNotExist()
        failed = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Tệp đính kèm").assert(state("Đã mở rộng"))
        composeRule.onNodeWithText("Tải lỗi. Chạm để thử lại.").assertExists()
    }
}
