package com.luxmap.core.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.LuxTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test

class PrimaryButtonBrandedTest {
    @get:Rule val composeRule = createComposeRule()

    private fun ImageBitmap.edgePixel(): Color {
        val map = toPixelMap()
        return map[map.width / 10, map.height / 2]
    }

    @Test
    fun an_enabled_primary_button_is_filled_with_navy_primary() {
        var primary = Color.Unspecified
        var lumen = Color.Unspecified
        composeRule.setContent {
            LuxMapTheme {
                primary = MaterialTheme.colorScheme.primary
                lumen = LuxTheme.brand.lumen
                PrimaryButton(text = "Lưu báo cáo", onClick = {})
            }
        }
        val pixel = composeRule.onNodeWithText("Lưu báo cáo").captureToImage().edgePixel()
        assertNotEquals(lumen.toArgb(), pixel.toArgb())
        assertEquals(primary.toArgb(), pixel.toArgb())
    }

    @Test
    fun a_locked_primary_button_stays_grey() {
        var primary = Color.Unspecified
        var disabled = Color.Unspecified
        composeRule.setContent {
            LuxMapTheme {
                primary = MaterialTheme.colorScheme.primary
                disabled = LuxTheme.colors.disabledContainer
                PrimaryButton(text = "Lưu báo cáo", onClick = {}, enabled = false)
            }
        }
        val pixel = composeRule.onNodeWithText("Lưu báo cáo").captureToImage().edgePixel()
        assertNotEquals(primary.toArgb(), pixel.toArgb())
        assertEquals(disabled.toArgb(), pixel.toArgb())
    }

    @Test
    fun a_loading_primary_button_shows_loading_text_and_keeps_primary_colour() {
        var primary = Color.Unspecified
        composeRule.setContent {
            LuxMapTheme {
                primary = MaterialTheme.colorScheme.primary
                PrimaryButton(
                    text = "Gửi khảo sát",
                    loadingText = "Đang gửi khảo sát…",
                    onClick = {},
                    isLoading = true,
                )
            }
        }
        val pixel = composeRule.onNodeWithText("Đang gửi khảo sát…").captureToImage().edgePixel()
        assertEquals(primary.toArgb(), pixel.toArgb())
    }
}
