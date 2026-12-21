package com.luxmap.feature.workorder.repairfixture.data

import com.luxmap.feature.workorder.data.WorkOrderFixtureChange
import com.luxmap.feature.workorder.data.dto.FixtureChangeRequestDto
import java.time.LocalDate

const val UNKNOWN_MANUFACTURER = "Không rõ"

enum class FixtureChangeAction(val wireValue: String) {
    REPAIRED_IN_PLACE("repaired_in_place"),
    REPLACED("replaced"),
    INSTALLED_NEW("installed_new"),
    NOT_FIXED("not_fixed"),
    ;

    val installsFixture: Boolean get() = this == REPLACED || this == INSTALLED_NEW

    companion object {
        fun fromWire(value: String?): FixtureChangeAction? = entries.firstOrNull { it.wireValue == value }
    }
}

data class FixtureDeclaration(
    val poleId: String,
    val action: FixtureChangeAction,
    val replacedOn: LocalDate? = null,
    val manufacturer: String = "",
    val lampModel: String = "",
    val lampCode: String = "",
    val lampWatt: Int? = null,
    val lampCount: Int? = null,
    val warrantyMonths: Int? = null,
    val labelPhotoMissingReason: String = "",
    val note: String = "",
    val serverErrorCode: String? = null,
)

enum class FixtureField {
    ACTION,
    REPLACED_ON,
    MANUFACTURER,
    LAMP_MODEL,
    LAMP_CODE,
    LAMP_WATT,
    LAMP_COUNT,
    WARRANTY,
    LABEL,
    AFTER_PHOTO,
    NOTE,
}

data class FixtureContext(
    val today: LocalDate,
    val assignedOn: LocalDate?,
    val hasFixture: Boolean?,
    val hasLabelPhoto: Boolean,
    val hasAfterPhoto: Boolean,
)

fun FixtureDeclaration.problems(context: FixtureContext): Set<FixtureField> =
    buildSet {
        if (note.trim().length > MAX_NOTE) add(FixtureField.NOTE)
        if (action == FixtureChangeAction.NOT_FIXED && note.isBlank()) add(FixtureField.NOTE)
        if (action != FixtureChangeAction.NOT_FIXED && !context.hasAfterPhoto) add(FixtureField.AFTER_PHOTO)
        if (!action.installsFixture) return@buildSet
        if (action == FixtureChangeAction.REPLACED && context.hasFixture == false) add(FixtureField.ACTION)
        if (action == FixtureChangeAction.INSTALLED_NEW && context.hasFixture == true) add(FixtureField.ACTION)
        val date = replacedOn
        if (date == null || date > context.today || context.assignedOn?.let { date < it } == true) {
            add(FixtureField.REPLACED_ON)
        }
        if (manufacturer.trim().length > MAX_NAME) add(FixtureField.MANUFACTURER)
        if (lampModel.trim().length > MAX_NAME) add(FixtureField.LAMP_MODEL)
        if (lampCode.trim().length > MAX_CODE) add(FixtureField.LAMP_CODE)
        if (lampWatt == null || lampWatt !in 1..MAX_WATT) add(FixtureField.LAMP_WATT)
        if (lampCount == null || lampCount !in 1..MAX_COUNT) add(FixtureField.LAMP_COUNT)
        if (warrantyMonths != null && warrantyMonths !in 0..MAX_WARRANTY_MONTHS) add(FixtureField.WARRANTY)
        if (labelPhotoMissingReason.trim().length > MAX_REASON) add(FixtureField.LABEL)
    }

const val NO_LABEL_PHOTO_REASON = "Không chụp tem nhãn"

fun FixtureDeclaration.withLabelFallback(hasLabelPhoto: Boolean): FixtureDeclaration =
    if (action.installsFixture && !hasLabelPhoto && labelPhotoMissingReason.isBlank()) {
        copy(labelPhotoMissingReason = NO_LABEL_PHOTO_REASON)
    } else {
        this
    }

fun FixtureDeclaration.toRequestDto(): FixtureChangeRequestDto {
    val trimmedNote = note.trim().ifEmpty { null }
    if (!action.installsFixture) {
        return FixtureChangeRequestDto(poleId = poleId, action = action.wireValue, note = trimmedNote)
    }
    return FixtureChangeRequestDto(
        poleId = poleId,
        action = action.wireValue,
        replacedOn = replacedOn?.toString(),
        manufacturer = manufacturer.trim().ifEmpty { null },
        lampModel = lampModel.trim().ifEmpty { null },
        lampCode = lampCode.trim().ifEmpty { null },
        lampWatt = lampWatt,
        lampCount = lampCount,
        warrantyMonths = warrantyMonths,
        labelPhotoMissingReason = labelPhotoMissingReason.trim().ifEmpty { null },
        note = trimmedNote,
    )
}

fun hasValidLampSpecs(
    lampWatt: Int?,
    lampCount: Int?,
): Boolean = lampWatt != null && lampWatt in 1..MAX_WATT && lampCount != null && lampCount in 1..MAX_COUNT

fun installAction(hasFixture: Boolean): FixtureChangeAction =
    if (hasFixture) FixtureChangeAction.REPLACED else FixtureChangeAction.INSTALLED_NEW

fun FixtureDeclaration.matchingFixture(hasFixture: Boolean?): FixtureDeclaration {
    if (!action.installsFixture || hasFixture == null) return this
    val expected = installAction(hasFixture)
    return if (action == expected) this else copy(action = expected)
}

fun FixtureDeclaration.oldFixtureStillUnderWarranty(warrantyExpiry: String?): Boolean {
    if (action != FixtureChangeAction.REPLACED) return false
    val expiry = warrantyExpiry?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return false
    val date = replacedOn ?: return false
    return !expiry.isBefore(date)
}

fun WorkOrderFixtureChange.toDeclaration(): FixtureDeclaration? {
    val parsed = FixtureChangeAction.fromWire(action) ?: return null
    return FixtureDeclaration(
        poleId = poleId,
        action = parsed,
        replacedOn = replacedOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        manufacturer = manufacturer.orEmpty(),
        lampModel = lampModel.orEmpty(),
        lampCode = lampCode.orEmpty(),
        lampWatt = lampWatt,
        lampCount = lampCount,
        warrantyMonths = warrantyMonths,
        labelPhotoMissingReason = labelPhotoMissingReason.orEmpty(),
        note = note.orEmpty(),
    )
}

private const val MAX_NAME = 128
private const val MAX_CODE = 64
private const val MAX_REASON = 500
private const val MAX_NOTE = 2000
private const val MAX_WATT = 10_000
private const val MAX_COUNT = 4
private const val MAX_WARRANTY_MONTHS = 120
