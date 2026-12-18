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

        composeRule.onNodeWithText("Không đọc được vị trí chụp của ảnh này", substring = true).assertIsDisplayed()
        composeRule
            .onNodeWithText("Chỉ dùng nếu trạng thái đèn vẫn như lúc chụp.", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun a_file_without_a_capture_time_shows_the_missing_time_warning_only() {
        show(locationMissing = false, timeNotice = GalleryTimeNotice.Missing)

        composeRule.onNodeWithText("Không đọc được thời điểm chụp của ảnh này", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Không đọc được vị trí chụp", substring = true).assertDoesNotExist()
    }
}
