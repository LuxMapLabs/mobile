package com.luxmap.core.ui.components

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.luxmap.core.theme.LuxMapTheme
import org.junit.Rule
import org.junit.Test

class RequirementListTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun renders_each_requirement_label_in_order() {
        composeRule.setContent {
            LuxMapTheme {
                RequirementList(
                    items =
                        listOf(
                            Requirement("Có ảnh sau sửa chữa", met = true),
                            Requirement("Đã ghi chú kết quả (≥ 10 ký tự)", met = false),
                        ),
                )
            }
        }
        composeRule.onNodeWithText("Có ảnh sau sửa chữa").assertExists()
        composeRule.onNodeWithText("Đã ghi chú kết quả (≥ 10 ký tự)").assertExists()
    }

    @Test
    fun counts_done_items_and_keeps_notes_out_of_the_count() {
        composeRule.setContent {
            LuxMapTheme {
                RequirementList(
                    items =
                        listOf(
                            Requirement("Đo GPS ít nhất 1 cột", met = true),
                            Requirement("Ghi chú kết quả tối thiểu 10 ký tự", met = false),
                        ),
                    notes = listOf("2 cột chưa đo, vẫn nộp được"),
                )
            }
        }
        composeRule
            .onNodeWithContentDescription("Cần xong để nộp, đã xong 1 trên 2")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        composeRule
            .onNodeWithText("Ghi chú kết quả tối thiểu 10 ký tự")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Chưa xong"))
        composeRule.onNodeWithText("2 cột chưa đo, vẫn nộp được").assertExists()
    }
}
