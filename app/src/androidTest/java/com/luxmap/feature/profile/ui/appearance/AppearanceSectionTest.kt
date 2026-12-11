package com.luxmap.feature.profile.ui.appearance

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AppearanceSectionTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun theRowShowsTheCurrentChoiceAndTheSheetStoresANewOne() {
        val chosen = mutableListOf<ThemeMode>()
        rule.setContent {
            LuxMapTheme { AppearanceSection(themeMode = ThemeMode.SYSTEM, onSelect = { chosen += it }) }
        }
        rule.onNodeWithText("Theo hệ thống").assertIsDisplayed()
        rule.onNodeWithText("Chế độ sáng/tối").performClick()
        rule.onNode(hasText("Tối") and isSelectable()).performClick()
        assertEquals(listOf(ThemeMode.DARK), chosen)
    }

    @Test
    fun theCurrentChoiceIsSelectedInTheSheet() {
        rule.setContent {
            LuxMapTheme { AppearanceSection(themeMode = ThemeMode.LIGHT, onSelect = {}) }
        }
        rule.onNodeWithText("Chế độ sáng/tối").performClick()
        rule.onNode(hasText("Sáng") and isSelectable()).assertIsSelected()
    }
}
