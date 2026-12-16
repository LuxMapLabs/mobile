package com.luxmap.core.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.LuxMapTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LuxKeyValueGridTest {
    @get:Rule val composeRule = createComposeRule()

    private val longRoute = "LB-SEG, Phước Long, Long Bình, Long Thạnh Mỹ"
    private val items =
        listOf(
            LuxKeyValue("Tuyến", longRoute),
            LuxKeyValue("Hạn xử lý", "16/12/2026"),
            LuxKeyValue("Mã lệnh", "WO-0023"),
        )

    private fun show(fontScale: Float) {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                LuxMapTheme { LuxKeyValueGrid(items = items, modifier = Modifier.width(328.dp)) }
            }
        }
    }

    private fun top(text: String) =
        composeRule
            .onNodeWithText(text, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
            .top

    private fun layoutOf(text: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule
            .onNodeWithText(text, useUnmergedTree = true)
            .fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult]
            .action
            ?.invoke(layouts)
        return layouts.single()
    }

    @Test
    fun two_columns_at_130_percent() {
        show(1.3f)
        assertEquals(top("Tuyến"), top("Hạn xử lý"))
        assertNotEquals(top("Tuyến"), top("Mã lệnh"))
        assertEquals(1, layoutOf(longRoute).lineCount)
    }

    @Test
    fun one_column_at_200_percent_wraps_the_value_in_full() {
        show(2.0f)
        assertTrue(top("Tuyến") < top("Hạn xử lý"))
        assertTrue(top("Hạn xử lý") < top("Mã lệnh"))
        val route = layoutOf(longRoute)
        assertTrue(route.lineCount > 1)
        assertFalse(route.hasVisualOverflow)
    }

    @Test
    fun two_items_share_the_width_instead_of_leaving_a_third_column_empty() {
        composeRule.setContent {
            LuxMapTheme {
                LuxKeyValueGrid(
                    items = listOf(LuxKeyValue("Hạn xử lý", "15/12/2026"), LuxKeyValue("Lịch kiểm tra", "13/12/2026")),
                    modifier = Modifier.width(360.dp),
                )
            }
        }
        val left = composeRule.onNodeWithText("Lịch kiểm tra", useUnmergedTree = true).getUnclippedBoundsInRoot().left
        assertTrue(left >= 180.dp)
    }
}
