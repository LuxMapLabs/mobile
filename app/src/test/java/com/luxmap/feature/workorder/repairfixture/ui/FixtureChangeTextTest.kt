package com.luxmap.feature.workorder.repairfixture.ui

import com.luxmap.feature.survey.data.PoleListItem
import com.luxmap.feature.workorder.repairfixture.data.FixtureChangeAction
import com.luxmap.feature.workorder.repairfixture.data.FixtureDeclaration
import com.luxmap.feature.workorder.repairfixture.data.FixtureField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FixtureChangeTextTest {
    private val today = LocalDate.of(2026, 12, 11)
    private val pole = PoleListItem("P-1", 1, null, null, "out", lampWatt = 100, lampCount = 2, fixtureId = "FX-1")

    @Test
    fun `labels match the agreed wording`() {
        assertEquals("Sửa tại chỗ", FixtureChangeAction.REPAIRED_IN_PLACE.label())
        assertEquals("Thay bộ đèn", FixtureChangeAction.REPLACED.label())
        assertEquals("Lắp mới", FixtureChangeAction.INSTALLED_NEW.label())
        assertEquals("Chưa sửa được", FixtureChangeAction.NOT_FIXED.label())
    }

    @Test
    fun `a new installing declaration starts today with the old lamp numbers`() {
        val declaration = newDeclaration("P-1", FixtureChangeAction.REPLACED, pole, today)
        assertEquals(today, declaration.replacedOn)
        assertEquals(100, declaration.lampWatt)
        assertEquals(2, declaration.lampCount)
        assertEquals("", declaration.manufacturer)
    }

    @Test
    fun `a non-installing declaration carries no lamp numbers`() {
        val declaration = newDeclaration("P-1", FixtureChangeAction.NOT_FIXED, pole, today)
        assertNull(declaration.replacedOn)
        assertNull(declaration.lampWatt)
    }

    @Test
    fun `every field and server error has a message`() {
        FixtureField.entries.forEach { assertTrue(it.message().isNotBlank()) }
        listOf(
            "FIXTURE_CHANGES_REQUIRED",
            "FIXTURE_NOT_IN_SERVICE",
            "FIXTURE_ALREADY_IN_SERVICE",
            "FIXTURE_LABEL_REQUIRED",
            "LAMP_CODE_TAKEN",
            "VALIDATION_FAILED",
            "SOMETHING_NEW",
        ).forEach { assertTrue(fixtureServerErrorMessage(it).isNotBlank()) }
    }

    @Test
    fun `summary names the action and the new lamp`() {
        val declaration =
            FixtureDeclaration(
                "P-1",
                FixtureChangeAction.REPLACED,
                today,
                manufacturer = "Philips",
                lampWatt = 60,
                lampCount = 2,
                warrantyMonths = 24,
            )
        assertEquals("Thay bộ đèn · Philips · 2 × 60W · BH 24 tháng", declaration.summary())
        assertEquals("Thay bộ đèn · Philips · 2 × 60W · Không bảo hành", declaration.copy(warrantyMonths = 0).summary())
        assertEquals("Sửa tại chỗ", FixtureDeclaration("P-1", FixtureChangeAction.REPAIRED_IN_PLACE).summary())
    }

    @Test
    fun `a validation error naming a field explains that field`() {
        assertEquals(FixtureField.REPLACED_ON.message(), fixtureServerErrorMessage("VALIDATION_FAILED:replaced_on"))
        assertEquals(FixtureField.LAMP_WATT.message(), fixtureServerErrorMessage("VALIDATION_FAILED:lamp_watt"))
        assertEquals(
            fixtureServerErrorMessage("VALIDATION_FAILED"),
            fixtureServerErrorMessage("VALIDATION_FAILED:fixture_changes"),
        )
    }
}
