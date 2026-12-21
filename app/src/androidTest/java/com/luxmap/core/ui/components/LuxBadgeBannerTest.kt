package com.luxmap.core.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.SyncStatus
import com.luxmap.core.theme.badgeColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LuxBadgeBannerTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun a_status_badge_is_at_least_28dp_tall() {
        composeRule.setContent {
            LuxMapTheme {
                StatusBadge(text = "Đã đồng bộ", colors = SyncStatus.DONE.badgeColors(), icon = Icons.Rounded.CloudDone)
            }
        }
        composeRule.onNodeWithText("Đã đồng bộ").assertHeightIsAtLeast(28.dp)
    }

    @Test
    fun a_long_badge_label_wraps_instead_of_being_cut_at_200_percent() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2.0f)) {
                LuxMapTheme {
                    Box(Modifier.width(200.dp)) {
                        StatusBadge(
                            text = "Đã nộp, chờ đồng bộ",
                            colors = SyncStatus.QUEUED_ONLINE.badgeColors(),
                            icon = Icons.Rounded.CloudDone,
                        )
                    }
                }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule
            .onNodeWithText("Đã nộp, chờ đồng bộ", useUnmergedTree = true)
            .fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult]
            .action
            ?.invoke(layouts)
        val layout = layouts.single()
        assertTrue(layout.lineCount > 1)
        assertFalse(layout.hasVisualOverflow)
    }

    @Test
    fun a_banner_shows_its_title_and_message_and_fires_its_action() {
        var acted = false
        composeRule.setContent {
            LuxMapTheme {
                LuxBanner(
                    tone = LuxBannerTone.INFO,
                    title = "Dữ liệu đã lưu",
                    message = "Cập nhật lúc 21:45",
                    actionLabel = "Tải lại",
                    onAction = { acted = true },
                )
            }
        }
        composeRule.onNodeWithText("Dữ liệu đã lưu", substring = true).assertExists()
        composeRule.onNodeWithText("Cập nhật lúc 21:45", substring = true).assertExists()
        composeRule.onNodeWithText("Tải lại").assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(acted)
    }

    @Test
    fun a_banner_with_a_title_and_no_message_draws_only_the_title() {
        composeRule.setContent {
            LuxMapTheme {
                LuxBanner(tone = LuxBannerTone.INFO, title = "Đã gửi báo cáo chờ Quản lý duyệt", message = "")
            }
        }
        val texts =
            composeRule
                .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .map { it.text }
        assertEquals(listOf("Đã gửi báo cáo chờ Quản lý duyệt"), texts)
    }

    @Test
    fun an_error_banner_is_announced_assertively() {
        composeRule.setContent {
            LuxMapTheme { LuxBanner(tone = LuxBannerTone.ERROR, message = "Không nộp được báo cáo") }
        }
        composeRule
            .onNode(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive))
            .assertExists()
    }

    @Test
    fun a_non_error_banner_is_announced_politely() {
        composeRule.setContent {
            LuxMapTheme { LuxBanner(tone = LuxBannerTone.WARNING, message = "Hạn xử lý hôm nay") }
        }
        composeRule
            .onNode(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            .assertExists()
    }
}
