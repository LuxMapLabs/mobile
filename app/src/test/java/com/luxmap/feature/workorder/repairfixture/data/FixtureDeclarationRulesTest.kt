package com.luxmap.feature.workorder.repairfixture.data

import com.luxmap.feature.workorder.data.WorkOrderFixtureChange
import com.luxmap.feature.workorder.data.dto.FixtureChangeRequestDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FixtureDeclarationRulesTest {
    private val today = LocalDate.of(2026, 12, 11)
    private val context =
        FixtureContext(
            today,
            assignedOn = LocalDate.of(2026, 12, 9),
            hasFixture = true,
            hasLabelPhoto = true,
            hasAfterPhoto = true,
        )

    private fun replaced() =
        FixtureDeclaration(
            poleId = "P-1",
            action = FixtureChangeAction.REPLACED,
            replacedOn = today,
            manufacturer = "Rạng Đông",
            lampWatt = 100,
            lampCount = 1,
            warrantyMonths = 24,
        )

    @Test
    fun `the merged install option follows whether the pole has a fixture`() {
        val installed = replaced().copy(action = FixtureChangeAction.INSTALLED_NEW)
        assertEquals(FixtureChangeAction.REPLACED, installed.matchingFixture(hasFixture = true).action)
        assertEquals(FixtureChangeAction.INSTALLED_NEW, replaced().matchingFixture(hasFixture = false).action)
        assertEquals(FixtureChangeAction.INSTALLED_NEW, installed.matchingFixture(hasFixture = null).action)
        val repaired = replaced().copy(action = FixtureChangeAction.REPAIRED_IN_PLACE)
        assertEquals(repaired, repaired.matchingFixture(hasFixture = false))
        assertEquals(replaced(), replaced().matchingFixture(hasFixture = true))
    }

    @Test
    fun `a complete replacement has no problems`() {
        assertEquals(emptySet<FixtureField>(), replaced().problems(context))
    }

    @Test
    fun `an installing action only needs date, watt and count`() {
        val blank = FixtureDeclaration("P-1", FixtureChangeAction.INSTALLED_NEW)
        assertEquals(
            setOf(
                FixtureField.REPLACED_ON,
                FixtureField.LAMP_WATT,
                FixtureField.LAMP_COUNT,
                FixtureField.ACTION,
            ),
            blank.problems(context.copy(hasLabelPhoto = false)),
        )
    }

    @Test
    fun `the replacement date must fall between the assignment day and today`() {
        assertTrue(FixtureField.REPLACED_ON in replaced().copy(replacedOn = today.plusDays(1)).problems(context))
        assertTrue(
            FixtureField.REPLACED_ON in replaced().copy(replacedOn = LocalDate.of(2026, 12, 8)).problems(context),
        )
        assertFalse(
            FixtureField.REPLACED_ON in replaced().copy(replacedOn = LocalDate.of(2026, 12, 9)).problems(context),
        )
        assertFalse(
            FixtureField.REPLACED_ON in
                replaced().copy(replacedOn = LocalDate.of(2020, 1, 1)).problems(context.copy(assignedOn = null)),
        )
    }

    @Test
    fun `numbers stay inside the server ranges`() {
        assertTrue(FixtureField.LAMP_WATT in replaced().copy(lampWatt = 0).problems(context))
        assertTrue(FixtureField.LAMP_WATT in replaced().copy(lampWatt = 10_001).problems(context))
        assertTrue(FixtureField.LAMP_COUNT in replaced().copy(lampCount = 5).problems(context))
        assertTrue(FixtureField.WARRANTY in replaced().copy(warrantyMonths = 121).problems(context))
        assertFalse(FixtureField.WARRANTY in replaced().copy(warrantyMonths = 0).problems(context))
        assertFalse(FixtureField.WARRANTY in replaced().copy(warrantyMonths = null).problems(context))
    }

    @Test
    fun `text lengths stay inside the server limits`() {
        assertTrue(FixtureField.MANUFACTURER in replaced().copy(manufacturer = "x".repeat(129)).problems(context))
        assertTrue(FixtureField.LAMP_MODEL in replaced().copy(lampModel = "x".repeat(129)).problems(context))
        assertTrue(FixtureField.LAMP_CODE in replaced().copy(lampCode = "x".repeat(65)).problems(context))
        assertTrue(FixtureField.NOTE in replaced().copy(note = "x".repeat(2001)).problems(context))
    }

    @Test
    fun `a missing label photo is not a problem`() {
        val noPhoto = context.copy(hasLabelPhoto = false)
        assertFalse(FixtureField.LABEL in replaced().problems(noPhoto))
        assertFalse(FixtureField.MANUFACTURER in replaced().copy(manufacturer = "").problems(noPhoto))
        assertTrue(
            FixtureField.LABEL in replaced().copy(labelPhotoMissingReason = "x".repeat(501)).problems(noPhoto),
        )
    }

    @Test
    fun `without a label photo the default reason is sent`() {
        assertEquals(NO_LABEL_PHOTO_REASON, replaced().withLabelFallback(hasLabelPhoto = false).labelPhotoMissingReason)
        assertEquals("", replaced().withLabelFallback(hasLabelPhoto = true).labelPhotoMissingReason)
        assertEquals(
            "Tem bị bong",
            replaced().copy(labelPhotoMissingReason = "Tem bị bong").withLabelFallback(false).labelPhotoMissingReason,
        )
        val repaired = replaced().copy(action = FixtureChangeAction.REPAIRED_IN_PLACE)
        assertEquals("", repaired.withLabelFallback(hasLabelPhoto = false).labelPhotoMissingReason)
    }

    @Test
    fun `replaced needs a fixture in service and installed new needs an empty pole`() {
        assertTrue(FixtureField.ACTION in replaced().problems(context.copy(hasFixture = false)))
        val installed = replaced().copy(action = FixtureChangeAction.INSTALLED_NEW)
        assertTrue(FixtureField.ACTION in installed.problems(context.copy(hasFixture = true)))
        assertFalse(FixtureField.ACTION in installed.problems(context.copy(hasFixture = false)))
    }

    @Test
    fun `unknown fixture presence allows both installing actions`() {
        val unknown = context.copy(hasFixture = null)
        assertEquals(emptySet<FixtureField>(), replaced().problems(unknown))
        assertEquals(
            emptySet<FixtureField>(),
            replaced().copy(action = FixtureChangeAction.INSTALLED_NEW).problems(unknown),
        )
    }

    @Test
    fun `every action but not fixed needs an after photo of the pole`() {
        val noAfter = context.copy(hasAfterPhoto = false)
        assertEquals(
            setOf(FixtureField.AFTER_PHOTO),
            FixtureDeclaration("P-1", FixtureChangeAction.REPAIRED_IN_PLACE).problems(noAfter),
        )
        assertTrue(FixtureField.AFTER_PHOTO in replaced().problems(noAfter))
        assertTrue(
            FixtureDeclaration(
                "P-1",
                FixtureChangeAction.NOT_FIXED,
                note = "Thiếu xe nâng",
            ).problems(noAfter).isEmpty(),
        )
    }

    @Test
    fun `not fixed needs a note, repaired in place does not`() {
        assertEquals(
            setOf(FixtureField.NOTE),
            FixtureDeclaration("P-1", FixtureChangeAction.NOT_FIXED).problems(context),
        )
        assertEquals(
            emptySet<FixtureField>(),
            FixtureDeclaration("P-1", FixtureChangeAction.REPAIRED_IN_PLACE).problems(context),
        )
    }

    @Test
    fun `an installing action sends trimmed lamp fields and blanks as null`() {
        val dto =
            replaced().copy(manufacturer = "  Rạng Đông ", lampModel = "  ", lampCode = " RD-01 ").toRequestDto()
        assertEquals(
            FixtureChangeRequestDto(
                poleId = "P-1",
                action = "replaced",
                replacedOn = "2026-12-11",
                manufacturer = "Rạng Đông",
                lampModel = null,
                lampCode = "RD-01",
                lampWatt = 100,
                lampCount = 1,
                warrantyMonths = 24,
                labelPhotoMissingReason = null,
                note = null,
            ),
            dto,
        )
    }

    @Test
    fun `a non-installing action sends only pole, action and note`() {
        val dto =
            replaced().copy(action = FixtureChangeAction.REPAIRED_IN_PLACE, note = " Siết đầu cốt ").toRequestDto()
        assertEquals(FixtureChangeRequestDto(poleId = "P-1", action = "repaired_in_place", note = "Siết đầu cốt"), dto)
    }

    @Test
    fun `the old fixture is still under warranty on or after the replacement day`() {
        assertTrue(replaced().oldFixtureStillUnderWarranty("2026-12-11"))
        assertTrue(replaced().oldFixtureStillUnderWarranty("2027-06-01"))
        assertFalse(replaced().oldFixtureStillUnderWarranty("2026-12-10"))
        assertFalse(replaced().oldFixtureStillUnderWarranty(null))
        assertFalse(
            replaced().copy(action = FixtureChangeAction.INSTALLED_NEW).oldFixtureStillUnderWarranty("2027-06-01"),
        )
    }

    @Test
    fun `a server report becomes an editable declaration`() {
        val report =
            WorkOrderFixtureChange(
                poleId = "P-1",
                action = "replaced",
                replacedOn = "2026-12-10",
                manufacturer = "Philips",
                lampModel = null,
                lampCode = null,
                lampWatt = 60,
                lampCount = 2,
                warrantyMonths = 0,
                labelPhotoMissingReason = null,
                note = null,
                newFixtureId = null,
                fixtureMissing = false,
            )
        val declaration = report.toDeclaration()!!
        assertEquals(LocalDate.of(2026, 12, 10), declaration.replacedOn)
        assertEquals("", declaration.lampModel)
        assertEquals(0, declaration.warrantyMonths)
        assertNull(report.copy(action = "unknown").toDeclaration())
    }

    @Test
    fun `lamp specs are known only when both are in range`() {
        assertTrue(hasValidLampSpecs(80, 1))
        assertFalse(hasValidLampSpecs(null, 1))
        assertFalse(hasValidLampSpecs(80, null))
        assertFalse(hasValidLampSpecs(0, 1))
        assertFalse(hasValidLampSpecs(80, 5))
    }
}
