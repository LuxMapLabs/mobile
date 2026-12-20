package com.luxmap.feature.survey.ui.polephoto

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.luxmap.core.theme.LuxMapTheme
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class GalleryOriginNoticesTest {
    @get:Rule val composeRule = createComposeRule()

    private fun show(
        locationMissing: Boolean,
        timeNotice: GalleryTimeNotice?,
    ) {
        composeRule.setContent {
            LuxMapTheme(forceDark = true) {
                GalleryOriginNotices("ảnh", locationMissing, timeNotice)
            }
        }
    }

    @Test
    fun an_old_file_without_a_location_shows_both_warnings() {
        show(locationMissing = true, timeNotice = GalleryTimeNotice.Old(Instant.parse("2026-11-28T13:15:00Z")))

        composeRule.onNodeWithText("Ảnh này chưa có vị trí GPS.").assertIsDisplayed()
        composeRule.onNodeWithText("Ảnh chụp lúc", substring = true).assertIsDisplayed()
    }

    @Test
    fun a_file_without_a_capture_time_shows_the_missing_time_warning_only() {
        show(locationMissing = false, timeNotice = GalleryTimeNotice.Missing)

        composeRule.onNodeWithText("Ảnh này chưa có thời điểm chụp.").assertIsDisplayed()
        composeRule.onNodeWithText("vị trí GPS", substring = true).assertDoesNotExist()
    }

    @Test
    fun a_file_without_a_location_or_a_capture_time_shows_one_combined_warning() {
        show(locationMissing = true, timeNotice = GalleryTimeNotice.Missing)

        composeRule.onNodeWithText("Ảnh này chưa có vị trí GPS và thời điểm chụp.").assertIsDisplayed()
        composeRule.onNodeWithText("Ảnh này chưa có thời điểm chụp.").assertDoesNotExist()
    }
}
