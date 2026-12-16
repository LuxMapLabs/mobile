package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.luxmap.core.theme.LuxMapTheme
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.io.File

class VideoFrameThumbnailTest {
    @get:Rule val composeRule = createComposeRule()

    private fun notAVideo(): File =
        File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "not-a-video.mp4")
            .apply { writeText("this is not a video") }

    @Test
    fun a_file_that_is_not_a_video_has_no_frame() {
        assertNull(readVideoFrame(notAVideo().absolutePath))
        assertNull(readVideoFrame("/data/missing/clip.mp4"))
    }

    @Test
    fun a_clip_without_a_readable_frame_falls_back_to_the_camera_icon() {
        val path = notAVideo().absolutePath
        composeRule.setContent {
            LuxMapTheme {
                VideoFrameThumbnail(
                    path = path,
                    contentDescription = "Video cột TB-047",
                    modifier = Modifier.size(88.dp),
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("video_frame_fallback").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("video_frame_fallback").assertExists()
        composeRule.onNodeWithTag("video_frame").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Video cột TB-047").assertExists()
    }

    private fun showPlayer(
        path: String,
        videoUrl: String?,
    ) {
        composeRule.setContent {
            LuxMapTheme {
                PoleVideoPlayerDialog(
                    path = path,
                    videoUrl = videoUrl,
                    title = "TB-047",
                    onRequestAuthorizationHeader = { null },
                    onDismiss = {},
                )
            }
        }
    }

    private fun waitForPlayerError() {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("video_player_error").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun a_clip_gone_from_the_phone_with_no_server_copy_says_it_cannot_play() {
        showPlayer(path = "/data/missing/clip.mp4", videoUrl = null)

        waitForPlayerError()
        composeRule.onNodeWithTag("video_player_error").assertExists()
    }

    @Test
    fun a_clip_the_player_cannot_decode_says_it_cannot_play() {
        showPlayer(path = notAVideo().absolutePath, videoUrl = null)

        waitForPlayerError()
        composeRule.onNodeWithTag("video_player_error").assertExists()
    }

    private fun videoRow(
        path: String,
        cvState: String,
    ) = PoleListRowState(
        poleId = "POLE-1",
        position = 1,
        fixtureStatus = "normal",
        serverPhotoId = "PPH-1",
        syncStatus = null,
        observation = Observation.ON,
        filePath = path,
        aiStatus = "available",
        cvState = cvState,
        mediaType = "video",
        localMediaId = "PH-1",
    )

    @Test
    fun tapping_a_video_on_a_card_to_confirm_plays_it_and_closing_returns_to_the_card() {
        val row = videoRow(notAVideo().absolutePath, cvState = "off")
        composeRule.setContent {
            LuxMapTheme {
                SurveyConfirmationCard(row = row, canEdit = true, onConfirm = { _, _ -> }, onChange = {}, onRetake = {})
            }
        }
        composeRule.onNodeWithTag("video_player_dialog").assertDoesNotExist()

        composeRule.onNodeWithContentDescription("Xem video cột POLE-1").assertHasClickAction().performClick()

        composeRule.onNodeWithTag("video_player_dialog").assertExists()
        composeRule.onNode(hasText("POLE-1") and hasAnyAncestor(hasTestTag("video_player_dialog"))).assertExists()
        composeRule.onNodeWithContentDescription("Đóng").performClick()
        composeRule.onNodeWithTag("video_player_dialog").assertDoesNotExist()
    }

    @Test
    fun a_video_on_a_row_that_agrees_with_the_ai_cannot_be_played() {
        val row = videoRow(notAVideo().absolutePath, cvState = "on")
        composeRule.setContent {
            LuxMapTheme { SurveyMatchRow(row) }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("video_frame_fallback").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithContentDescription("Video cột POLE-1").assertHasNoClickAction()
        composeRule.onNodeWithTag("video_play_badge").assertDoesNotExist()
    }
}
