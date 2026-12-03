package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.luxmap.core.theme.LuxMapTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CaptureReviewScaffoldTest {
    @get:Rule val composeRule = createComposeRule()

    private fun show(
        isSaving: Boolean = false,
        onRetake: () -> Unit = {},
        onExpand: (() -> Unit)? = null,
        stageWarning: String? = null,
    ) {
        composeRule.setContent {
            LuxMapTheme(forceDark = true) {
                CaptureReviewScaffold(
                    poleLabel = "LB-008",
                    overline = captureOverline(RouteProgress(index = 5, total = 11), "Tuyến ĐX-03"),
                    progress = RouteProgress(index = 5, total = 11).fraction(),
                    chip = CaptureMediaChip(Icons.Rounded.PhotoCamera, "Ảnh · 21:47"),
                    isSaving = isSaving,
                    retakeLabel = "Chụp lại ảnh",
                    onRetake = onRetake,
                    onClose = {},
                    onExpand = onExpand,
                    stageWarning = stageWarning,
                    media = { Box(Modifier.fillMaxSize().testTag("stage")) },
                    panel = { Text("Đèn đang thế nào?") },
                )
            }
        }
    }

    @Test
    fun the_header_says_where_the_pole_sits_on_the_route() {
        show()

        composeRule.onNodeWithText("Cột 5/11 · Tuyến ĐX-03").assertExists()
        composeRule.onNodeWithText("LB-008").assertExists()
        composeRule.onNodeWithTag("capture_route_progress").assertExists()
        composeRule.onNodeWithText("Ảnh · 21:47").assertExists()
    }

    @Test
    fun the_media_takes_most_of_the_screen() {
        show()

        val stage = composeRule.onNodeWithTag("stage").fetchSemanticsNode().size.height
        val root = composeRule.onRoot().fetchSemanticsNode().size.height
        assertTrue(stage.toFloat() / root > 0.5f)
    }

    @Test
    fun retaking_is_reported_from_the_top_bar() {
        var retaken = false
        show(onRetake = { retaken = true })

        composeRule.onNodeWithTag("capture_retake").performClick()

        assertTrue(retaken)
    }

    @Test
    fun saving_locks_retake_and_close() {
        show(isSaving = true)

        composeRule.onNodeWithTag("capture_retake").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Đóng").assertIsNotEnabled()
    }

    @Test
    fun the_full_screen_button_only_shows_when_offered() {
        show()
        composeRule.onNodeWithContentDescription("Xem ảnh toàn màn hình").assertDoesNotExist()
    }

    @Test
    fun the_full_screen_button_reports_a_tap() {
        var expanded = false
        show(onExpand = { expanded = true })

        composeRule.onNodeWithContentDescription("Xem ảnh toàn màn hình").performClick()

        assertTrue(expanded)
    }

    @Test
    fun a_clip_problem_is_shown_inside_the_stage() {
        show(stageWarning = "Clip quá ngắn hoặc quá dài (cần 3–30 giây). Bấm Quay lại video.")

        composeRule.onNodeWithTag("capture_stage_warning").assertExists()
    }

    private fun showPanel(withLux: Boolean) {
        composeRule.setContent {
            LuxMapTheme(forceDark = true) {
                CaptureReviewPanel(
                    luxStep = if (withLux) ({ Text("Đo lux (tuỳ chọn)") }) else null,
                    notices = if (withLux) null else ({ Text("Ảnh từ thư viện không đo lux được") }),
                    choices = { step -> ObservationActions(isSaving = false, onObserve = {}, stepNumber = step) },
                )
            }
        }
    }

    @Test
    fun a_live_capture_numbers_the_lux_and_label_steps() {
        showPanel(withLux = true)

        composeRule.onNodeWithTag("capture_step_1", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("capture_step_2", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Đèn đang thế nào?").assertExists()
    }

    @Test
    fun a_gallery_pick_shows_its_notices_without_step_numbers() {
        showPanel(withLux = false)

        composeRule.onNodeWithText("Ảnh từ thư viện không đo lux được").assertExists()
        composeRule.onNodeWithTag("capture_step_1", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("capture_step_2", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("observe_on").assertExists()
    }
}
