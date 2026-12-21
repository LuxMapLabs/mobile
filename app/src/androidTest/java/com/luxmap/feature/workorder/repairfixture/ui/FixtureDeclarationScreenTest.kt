package com.luxmap.feature.workorder.repairfixture.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.feature.survey.data.PoleListItem
import com.luxmap.feature.workorder.data.EvidenceKind
import com.luxmap.feature.workorder.repairfixture.data.FixtureChangeAction
import com.luxmap.feature.workorder.repairfixture.data.FixtureContext
import com.luxmap.feature.workorder.repairfixture.data.FixtureDeclaration
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class FixtureDeclarationScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 11)
    private val saved = mutableListOf<FixtureDeclaration>()
    private var dismissed = 0
    private val captured = mutableListOf<EvidenceKind>()
    private val fittedPole =
        PoleListItem("P-1", 1, null, null, "out", lampWatt = 100, lampCount = 1, fixtureId = "FX-1")

    private fun show(pole: PoleListItem? = fittedPole) {
        rule.setContent {
            LuxMapTheme {
                FixtureDeclarationScreen(
                    poleId = "P-1",
                    poleLabel = "Cột 01",
                    initial = null,
                    pole = pole,
                    today = today,
                    contextFor = {
                        FixtureContext(
                            today,
                            null,
                            hasFixture = null,
                            hasLabelPhoto = true,
                            hasAfterPhoto = true,
                        )
                    },
                    labelPhotos = emptyList(),
                    beforePhotos = emptyList(),
                    afterPhotos = emptyList(),
                    onCapture = { kind, _ -> captured += kind },
                    onRemovePhoto = {},
                    onSave = { saved += it },
                    onDismiss = { dismissed++ },
                )
            }
        }
    }

    @Test
    fun choosingReplacedShowsTheDateAndHidesTheKnownLampSpecs() {
        show()
        rule.onNodeWithText(INSTALL_OPTION_LABEL).performClick()
        rule.onNodeWithText("Ngày thay *").assertIsDisplayed()
        rule.onNodeWithText("Hôm nay, 11/12/2026").assertIsDisplayed()
        rule.onNodeWithText("Công suất (W) *").assertDoesNotExist()
        rule.onNodeWithText("Số bóng *").assertDoesNotExist()
    }

    @Test
    fun aReplacementSavesWithOnlyTheRequiredFields() {
        show()
        rule.onNodeWithText(INSTALL_OPTION_LABEL).performClick()
        rule.onNodeWithText("Lưu khai báo").performClick()
        assertEquals("", saved.single().manufacturer)
        assertEquals(100, saved.single().lampWatt)
        assertEquals(1, saved.single().lampCount)
        assertEquals(1, dismissed)
    }

    @Test
    fun savingWithoutAWattShowsTheErrorAndKeepsTheScreenOpen() {
        show(PoleListItem("P-1", 1, null, null, "out"))
        rule.onNodeWithText(INSTALL_OPTION_LABEL).performClick()
        rule.onNodeWithText("Công suất (W) *").assertExists()
        rule.onNodeWithText("Lưu khai báo").performClick()
        rule.onNodeWithText("Công suất từ 1 đến 10000 W").performScrollTo().assertIsDisplayed()
        assertEquals(1, saved.size)
        assertEquals(0, dismissed)
    }

    @Test
    fun theOptionalFieldsStayFoldedUntilOpened() {
        show()
        rule.onNodeWithText(INSTALL_OPTION_LABEL).performClick()
        rule.onNodeWithText("Hãng sản xuất").assertDoesNotExist()
        rule.onNodeWithText("Thông tin thêm").performScrollTo().performClick()
        rule.onNodeWithText("Hãng sản xuất").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun anOldFixtureUnderWarrantyShowsTheReminder() {
        show(fittedPole.copy(warrantyExpiry = "2027-01-01"))
        rule.onNodeWithText(INSTALL_OPTION_LABEL).performClick()
        rule.onNode(hasText("Mang bộ cũ về", substring = true)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun leavingTheScreenKeepsTheDraft() {
        show()
        rule.onNodeWithText("Sửa tại chỗ").performClick()
        rule.onNodeWithContentDescription("Quay lại").performClick()
        rule.waitForIdle()
        assertEquals("repaired_in_place", saved.single().action.wireValue)
        assertEquals(1, dismissed)
    }

    @Test
    fun theLabelPhotoIsOptionalWithoutAReasonBox() {
        show()
        rule.onNodeWithText(INSTALL_OPTION_LABEL).performClick()
        rule.onNodeWithText("Ảnh tem nhãn").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Không chụp được tem nhãn").assertDoesNotExist()
    }

    @Test
    fun aRepairedPoleTakesBeforeAndAfterPhotosOfItsOwn() {
        show()
        rule.onNodeWithText("Sửa tại chỗ").performClick()
        rule.onNodeWithContentDescription("Ảnh sau sửa chữa, bắt buộc").performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithText("Thêm ảnh")[0].performScrollTo().performClick()
        rule.onAllNodesWithText("Thêm ảnh")[1].performScrollTo().performClick()
        assertEquals(listOf(EvidenceKind.BEFORE, EvidenceKind.AFTER), captured)
    }

    @Test
    fun theFourActionsShowAsThreeOptions() {
        show()
        rule.onNodeWithText("Sửa tại chỗ").assertExists()
        rule.onNodeWithText(INSTALL_OPTION_LABEL).assertExists()
        rule.onNodeWithText("Chưa sửa được").assertExists()
        rule.onNodeWithText("Thay bộ đèn").assertDoesNotExist()
        rule.onNodeWithText("Lắp mới").assertDoesNotExist()
    }

    @Test
    fun aPoleWithAFixtureIsSavedAsAReplacement() {
        show()
        rule.onNodeWithText("Thay bộ đèn hiện tại", substring = true).assertDoesNotExist()
        rule.onNodeWithText(INSTALL_OPTION_LABEL).performClick()
        rule.onNodeWithText("Cột này đang có bộ đèn không?").assertDoesNotExist()
        rule.onNodeWithText("Lưu khai báo").performClick()
        assertEquals(FixtureChangeAction.REPLACED, saved.last().action)
    }

    @Test
    fun aPoleWithoutAFixtureIsSavedAsANewInstall() {
        show(fittedPole.copy(fixtureId = null))
        rule.onNodeWithText(INSTALL_OPTION_LABEL).performClick()
        rule.onNodeWithText("Lưu khai báo").performClick()
        assertEquals(FixtureChangeAction.INSTALLED_NEW, saved.last().action)
    }

    @Test
    fun aPoleOfUnknownFixtureAsksBeforeSaving() {
        show(pole = null)
        rule.onNodeWithText("Sửa tại chỗ").performClick()
        rule.onNodeWithText(INSTALL_OPTION_LABEL).performClick()
        rule.onNodeWithText("Cột này đang có bộ đèn không?").assertIsDisplayed()
        rule.onNodeWithText("Lưu khai báo").performClick()
        rule.onNodeWithText("Chọn cột này đang có bộ đèn hay chưa").assertIsDisplayed()
        assertEquals(0, saved.size)
        rule.onNodeWithText("Chưa có đèn").performClick()
        rule.onNodeWithText("Lưu khai báo").performClick()
        assertEquals(FixtureChangeAction.INSTALLED_NEW, saved.last().action)
    }

    @Test
    fun aPoleNotFixedHasNoAfterPhoto() {
        show()
        rule.onNodeWithText("Chưa sửa được").performClick()
        rule.onNodeWithContentDescription("Ảnh trước sửa chữa").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Ảnh sau sửa chữa, bắt buộc").assertDoesNotExist()
    }
}
