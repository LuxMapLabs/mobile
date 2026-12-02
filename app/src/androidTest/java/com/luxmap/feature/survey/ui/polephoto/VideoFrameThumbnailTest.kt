package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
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

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_frame_fallback").assertExists()
        composeRule.onNodeWithTag("video_frame").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Video cột TB-047").assertExists()
    }
}
