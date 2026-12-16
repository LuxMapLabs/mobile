package com.luxmap.core.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.WorkOrderStatus
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.theme.label
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LuxSummaryCardTest {
    @get:Rule val composeRule = createComposeRule()

    private val longTitle =
        "Sửa đèn tuyến nhánh Đông, đoạn từ cầu Long Bình tới trạm biến áp số 3 và ngã ba chợ Phước Long"

    @Test
    fun a_long_title_wraps_without_being_cut() {
        composeRule.setContent {
            LuxMapTheme {
                LuxSummaryCard(
                    title = longTitle,
                    overline = "Sửa chữa",
                    overlineEnd = "WO-0012",
                    modifier = Modifier.width(240.dp),
                )
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule
            .onNodeWithText(longTitle)
            .assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult]
            .action
            ?.invoke(layouts)
        val layout = layouts.single()
        assertTrue(layout.lineCount > 2)
        assertFalse(layout.hasVisualOverflow)
    }

    @Test
    fun badges_and_content_are_shown() {
        composeRule.setContent {
            LuxMapTheme {
                LuxSummaryCard(
                    title = "Kiểm tra tuyến",
                    badges = {
                        StatusBadge(
                            text = WorkOrderStatus.ASSIGNED.label(),
                            colors = WorkOrderStatus.ASSIGNED.badgeColors(),
                        )
                    },
                ) {
                    Text("Hạn xử lý 18/12/2026")
                }
            }
        }
        composeRule.onNodeWithText(WorkOrderStatus.ASSIGNED.label()).assertIsDisplayed()
        composeRule.onNodeWithText("Hạn xử lý 18/12/2026").assertIsDisplayed()
    }

    @Test
    fun overlapping_the_top_bar_keeps_the_screen_gutter() {
        composeRule.setContent {
            LuxMapTheme {
                LuxSummaryCard(title = "Kiểm tra tuyến", overlapsTopBar = true, modifier = Modifier.width(360.dp))
            }
        }
        val title = composeRule.onNodeWithText("Kiểm tra tuyến").getUnclippedBoundsInRoot()
        title.left.assertIsEqualTo(32.dp, "gutter plus card padding")
        title.top.assertIsEqualTo(16.dp, "card padding from the top of the navy band")
    }
}
