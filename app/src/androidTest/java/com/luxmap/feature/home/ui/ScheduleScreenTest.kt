package com.luxmap.feature.home.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.ui.components.assertTouchTargetIsAtLeast
import com.luxmap.feature.home.data.HomeData
import com.luxmap.feature.home.data.HomeMetrics
import com.luxmap.feature.home.ui.schedule.ScheduleItem
import com.luxmap.feature.home.ui.schedule.buildSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

private val TODAY = LocalDate.of(2026, 12, 15)

private fun order(
    id: String,
    scheduled: String,
    kind: String = "repair",
    status: String = "assigned",
) = ScheduleItem(
    workOrderId = id,
    title = "Lệnh $id",
    taskKind = kind,
    woStatus = status,
    communeId = "COM-001",
    communeName = "Xã Tân Lập",
    scheduledDate = scheduled,
    dueDate = "2026-12-22",
    faultCount = 2,
)

private fun success(vararg open: ScheduleItem) =
    HomeUiState.Success(
        data = HomeData(metrics = HomeMetrics(0, 0, 0, null), clusters = emptyList()),
        schedule = buildSchedule(open = open.toList(), closed = emptyList(), today = TODAY),
    )

class ScheduleScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private val opened = mutableListOf<String>()
    private var retries = 0

    private fun show(
        state: HomeUiState,
        fontScale: Float? = null,
    ) {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale ?: density.fontScale)) {
                LuxMapTheme {
                    Box(modifier = if (fontScale != null) Modifier.width(360.dp) else Modifier) {
                        ScheduleScreen(
                            uiState = state,
                            onOpenWorkOrder = { id, _ -> opened += id },
                            onRetry = { retries++ },
                            unreadNotificationCount = 2,
                            onOpenNotifications = {},
                            today = TODAY,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun the_current_week_shows_its_orders_and_a_card_opens_the_order() {
        show(success(order("WO-1", "2026-12-15")))

        composeRule.onNodeWithText("Tuần này").assertIsDisplayed()
        composeRule.onNodeWithText("14/12 – 20/12/2026").assertIsDisplayed()
        composeRule.onNodeWithText("Lệnh WO-1").performClick()

        assertEquals(listOf("WO-1"), opened)
    }

    @Test
    fun tapping_a_day_scrolls_its_row_into_view() {
        show(
            success(
                order("WO-1", "2026-12-14"),
                order("WO-2", "2026-12-15"),
                order("WO-3", "2026-12-16"),
                order("WO-4", "2026-12-17"),
                order("WO-9", "2026-12-20"),
            ),
        )

        composeRule.onNodeWithContentDescription("Chủ nhật, 20/12/2026", substring = true).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Lệnh WO-9").assertIsDisplayed()
    }

    @Test
    fun tapping_monday_brings_its_row_to_the_top_past_the_banners() {
        show(
            success(
                order("WO-LATE", "2026-12-11"),
                order("WO-1", "2026-12-14"),
                order("WO-2", "2026-12-15"),
                order("WO-3", "2026-12-16"),
                order("WO-4", "2026-12-17"),
                order("WO-5", "2026-12-18"),
                order("WO-9", "2026-12-20"),
            ),
        )
        composeRule.onNodeWithContentDescription("Chủ nhật, 20/12/2026", substring = true).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Thứ Hai, 14/12/2026", substring = true).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Lệnh WO-1").assertIsDisplayed()
        composeRule.onNodeWithText("1 lệnh quá lịch từ các tuần trước").assertIsNotDisplayed()
    }

    @Test
    fun the_overdue_banner_jumps_back_to_the_late_order() {
        show(success(order("WO-LATE", "2026-12-11")))

        composeRule.onNodeWithText("1 lệnh quá lịch từ các tuần trước").assertIsDisplayed()
        composeRule.onNodeWithText("Xem ngày 11/12").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("07/12 – 13/12/2026").assertIsDisplayed()
        composeRule.onNodeWithText("Lệnh WO-LATE").assertIsDisplayed()
    }

    @Test
    fun the_today_button_brings_the_calendar_back_to_this_week() {
        show(success(order("WO-1", "2026-12-15")))

        composeRule.onNodeWithContentDescription("Tuần sau").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Tuần làm việc").assertIsDisplayed()

        composeRule.onNodeWithText("Hôm nay").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Tuần này").assertIsDisplayed()
    }

    @Test
    fun a_kind_chip_hides_other_kinds() {
        show(success(order("WO-R", "2026-12-15", kind = "repair"), order("WO-I", "2026-12-15", kind = "inspection")))

        composeRule.onNodeWithContentDescription("Kiểm tra").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Lệnh WO-I").assertIsDisplayed()
        composeRule.onNodeWithText("Lệnh WO-R").assertDoesNotExist()
    }

    @Test
    fun empty_days_have_no_text_but_are_described_for_screen_readers() {
        show(success(order("WO-1", "2026-12-15")))

        assertTrue(composeRule.onAllNodesWithContentDescription("Không có lệnh").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun day_cells_and_filter_chips_keep_48dp_targets() {
        show(success(order("WO-1", "2026-12-15")))

        composeRule
            .onNodeWithContentDescription("Thứ Hai, 14/12/2026", substring = true)
            .assertTouchTargetIsAtLeast(48.dp)
        composeRule.onNodeWithContentDescription("Tất cả").assertTouchTargetIsAtLeast(48.dp)
    }

    @Test
    fun the_week_header_survives_double_font_size_on_a_narrow_screen() {
        show(success(order("WO-1", "2026-12-15")), fontScale = 2f)

        composeRule.onNodeWithText("Tuần này").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Chủ nhật, 20/12/2026", substring = true).assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription("Chủ nhật, 20/12/2026", substring = true)
            .assertTouchTargetIsAtLeast(48.dp)
    }

    @Test
    fun a_new_day_moves_this_week_and_today_forward() {
        var today by mutableStateOf(LocalDate.of(2026, 12, 20))
        composeRule.setContent {
            LuxMapTheme {
                ScheduleScreen(
                    uiState = success(order("WO-NEXT", "2026-12-21")),
                    onOpenWorkOrder = { _, _ -> },
                    onRetry = {},
                    unreadNotificationCount = 0,
                    onOpenNotifications = {},
                    today = today,
                )
            }
        }
        composeRule.onNodeWithText("14/12 – 20/12/2026").assertIsDisplayed()

        today = LocalDate.of(2026, 12, 21)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Tuần này").assertIsDisplayed()
        composeRule.onNodeWithText("21/12 – 27/12/2026").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Thứ Hai, 21/12/2026, hôm nay", substring = true).assertIsSelected()
        composeRule.onNodeWithText("Lệnh WO-NEXT").assertIsDisplayed()
    }

    @Test
    fun loading_is_announced_as_one_region() {
        show(HomeUiState.Loading)

        composeRule.onNodeWithContentDescription("Đang tải lịch làm việc").assertIsDisplayed()
    }

    @Test
    fun empty_says_nothing_is_assigned_and_offers_refresh() {
        show(HomeUiState.Empty)

        composeRule.onNodeWithText("Chưa có lệnh nào được giao").assertIsDisplayed()
        composeRule.onNodeWithText("Làm mới").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun an_error_hides_the_today_button_and_retries() {
        show(HomeUiState.Error(message = "offline", isNetworkError = true))

        composeRule.onNodeWithText("Không tải được lịch").assertIsDisplayed()
        composeRule.onNodeWithText("Hôm nay").assertDoesNotExist()
        composeRule.onNodeWithText("Thử lại").performClick()
        assertEquals(1, retries)
    }
}
