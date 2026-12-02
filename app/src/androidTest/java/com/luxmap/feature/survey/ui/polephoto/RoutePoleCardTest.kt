package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.feature.survey.data.PoleListItem
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class RoutePoleCardTest {
    @get:Rule val composeRule = createComposeRule()

    private val located =
        PoleListItem(
            poleId = "POLE-8",
            position = 5,
            lat = 10.97,
            lng = 106.49,
            fixtureStatus = "normal",
            segmentId = "LB-SEG",
            note = "Cạnh quán tạp hoá",
            fixtureType = "led_road_lamp",
            lampWatt = 100,
            lampCount = 1,
            fixtureCount = 1,
        )

    private fun show(
        pole: PoleListItem? = located,
        previous: RouteHandoff? = null,
        cameraWasClosed: Boolean = false,
        onCapture: () -> Unit = {},
        onRecordVideo: () -> Unit = {},
        onSkip: () -> Unit = {},
        onStop: () -> Unit = {},
        onOpenMap: () -> Unit = {},
    ) {
        composeRule.setContent {
            LuxMapTheme(forceDark = true) {
                RoutePoleCard(
                    poleId = "POLE-8",
                    poleLabel = "LB-008",
                    progress = RouteProgress(5, 11),
                    pole = pole,
                    previous = previous,
                    previousLabel = "LB-007",
                    cameraWasClosed = cameraWasClosed,
                    onCapture = onCapture,
                    onRecordVideo = onRecordVideo,
                    onSkip = onSkip,
                    onStop = onStop,
                    onOpenMap = onOpenMap,
                )
            }
        }
    }

    @Test
    fun the_card_names_the_pole_and_how_to_recognise_it() {
        show()

        composeRule.onNodeWithText("Cột 5/11").assertIsDisplayed()
        composeRule.onNodeWithText("Cột tiếp theo").assertIsDisplayed()
        composeRule.onNodeWithText("LB-008").assertIsDisplayed()
        composeRule.onNodeWithText("Cột số 5, LB-SEG").assertIsDisplayed()
        composeRule.onNodeWithText("Cạnh quán tạp hoá").assertIsDisplayed()
    }

    @Test
    fun the_three_actions_and_the_two_top_actions_call_back() {
        val calls = mutableListOf<String>()
        show(
            onCapture = { calls += "capture" },
            onRecordVideo = { calls += "video" },
            onSkip = { calls += "skip" },
            onStop = { calls += "stop" },
            onOpenMap = { calls += "map" },
        )

        composeRule.onNodeWithTag("route_capture").performClick()
        composeRule.onNodeWithTag("route_record_video").performClick()
        composeRule.onNodeWithTag("route_skip").performClick()
        composeRule.onNodeWithContentDescription("Dừng, về danh sách cột").performClick()
        composeRule.onNodeWithContentDescription("Xem trên bản đồ").performClick()

        assertEquals(listOf("capture", "video", "skip", "stop", "map"), calls)
    }

    @Test
    fun a_pole_without_a_location_can_only_be_skipped() {
        show(pole = located.copy(lat = null, lng = null))

        composeRule.onNodeWithTag("route_capture").assertDoesNotExist()
        composeRule.onNodeWithTag("route_record_video").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Xem trên bản đồ").assertDoesNotExist()
        composeRule.onNodeWithText("Cột chưa có vị trí", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("route_skip").assertIsDisplayed()
    }

    @Test
    fun coming_back_from_a_closed_camera_says_the_pole_has_no_photo_yet() {
        show(cameraWasClosed = true, previous = RouteHandoff("POLE-7", "on"))

        composeRule.onNodeWithText("Chưa có ảnh cho cột này").assertIsDisplayed()
        composeRule.onNodeWithTag("route_previous").assertDoesNotExist()
    }

    @Test
    fun the_previous_pole_is_confirmed_when_the_route_moves_on() {
        show(previous = RouteHandoff("POLE-7", "on"))

        composeRule.onNodeWithTag("route_previous").assertIsDisplayed()
        composeRule.onNodeWithText("Đã lưu LB-007: Sáng").assertIsDisplayed()
    }
}
