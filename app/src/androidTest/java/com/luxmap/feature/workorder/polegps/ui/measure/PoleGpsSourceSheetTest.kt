package com.luxmap.feature.workorder.polegps.ui.measure

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.luxmap.core.theme.LuxMapTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PoleGpsSourceSheetTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(picked: MutableList<String>) {
        composeRule.setContent {
            LuxMapTheme {
                PoleGpsSourceSheet(
                    poleLabel = "LB-007",
                    onDismiss = { picked += "dismiss" },
                    onCamera = { picked += POLE_GPS_SOURCE_CAMERA },
                    onGallery = { picked += POLE_GPS_SOURCE_GALLERY },
                )
            }
        }
    }

    @Test
    fun the_sheet_names_the_pole_and_offers_camera_and_gallery() {
        show(mutableListOf())
        composeRule.onNodeWithText("Đo GPS cột LB-007").assertExists()
        composeRule.onNodeWithText("Chụp ảnh").assertExists()
        composeRule.onNodeWithText("Chọn từ thư viện").assertExists()
    }

    @Test
    fun each_choice_reports_its_source() {
        val picked = mutableListOf<String>()
        show(picked)
        composeRule.onNodeWithText("Chụp ảnh").performClick()
        composeRule.onNodeWithText("Chọn từ thư viện").performClick()
        assertEquals(listOf(POLE_GPS_SOURCE_CAMERA, POLE_GPS_SOURCE_GALLERY), picked)
    }
}
