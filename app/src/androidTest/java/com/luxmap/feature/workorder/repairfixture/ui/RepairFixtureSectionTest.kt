package com.luxmap.feature.workorder.repairfixture.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.feature.workorder.repairfixture.data.FixtureChangeAction
import com.luxmap.feature.workorder.repairfixture.data.FixtureDeclaration
import com.luxmap.feature.workorder.repairfixture.data.FixtureField
import org.junit.Rule
import org.junit.Test

class RepairFixtureSectionTest {
    @get:Rule val composeRule = createComposeRule()

    private fun show(
        declaration: FixtureDeclaration?,
        problems: Set<FixtureField> = emptySet(),
        hasAfterPhoto: Boolean = false,
    ) {
        composeRule.setContent {
            LuxMapTheme {
                RepairFixtureSection(
                    poleIds = listOf("P-1"),
                    poleLabel = { "cot-1" },
                    declarations = listOfNotNull(declaration),
                    problemsOf = { problems },
                    hasAfterPhoto = { hasAfterPhoto },
                    locked = false,
                    onOpen = {},
                )
            }
        }
    }

    @Test
    fun an_undeclared_pole_says_what_is_missing() {
        show(declaration = null)

        composeRule.onNodeWithText("Cột cần sửa").assertExists()
        composeRule.onNodeWithText("Chưa khai báo").assertExists()
        composeRule.onNodeWithText("Chưa có ảnh sau").assertExists()
    }

    @Test
    fun a_declared_pole_without_an_after_photo_only_asks_for_the_photo() {
        show(
            declaration = FixtureDeclaration("P-1", FixtureChangeAction.REPAIRED_IN_PLACE),
            problems = setOf(FixtureField.AFTER_PHOTO),
        )

        composeRule.onNodeWithText("Đã khai báo").assertExists()
        composeRule.onNodeWithText("Chưa có ảnh sau").assertExists()
    }

    @Test
    fun a_pole_that_was_not_fixed_owes_no_after_photo() {
        show(declaration = FixtureDeclaration("P-1", FixtureChangeAction.NOT_FIXED, note = "Thiếu xe nâng"))

        composeRule.onNodeWithText("Đã khai báo").assertExists()
        composeRule.onNodeWithText("Chưa có ảnh sau").assertDoesNotExist()
        composeRule.onNodeWithText("Có ảnh sau").assertDoesNotExist()
    }

    @Test
    fun a_finished_pole_shows_both_steps_done() {
        show(declaration = FixtureDeclaration("P-1", FixtureChangeAction.REPAIRED_IN_PLACE), hasAfterPhoto = true)

        composeRule.onNodeWithText("Đã khai báo").assertExists()
        composeRule.onNodeWithText("Có ảnh sau").assertExists()
        composeRule.onNodeWithText("1/1 cột").assertExists()
    }
}
