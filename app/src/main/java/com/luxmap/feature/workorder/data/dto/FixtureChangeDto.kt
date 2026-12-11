package com.luxmap.feature.workorder.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FixtureChangeRequestDto(
    @SerialName("pole_id") val poleId: String,
    val action: String,
    @SerialName("replaced_on") val replacedOn: String? = null,
    val manufacturer: String? = null,
    @SerialName("lamp_model") val lampModel: String? = null,
    @SerialName("lamp_code") val lampCode: String? = null,
    @SerialName("lamp_watt") val lampWatt: Int? = null,
    @SerialName("lamp_count") val lampCount: Int? = null,
    @SerialName("warranty_months") val warrantyMonths: Int? = null,
    @SerialName("label_photo_missing_reason") val labelPhotoMissingReason: String? = null,
    val note: String? = null,
)

@Serializable
data class WorkOrderFixtureChangeDto(
    @SerialName("pole_id") val poleId: String,
    val action: String,
    @SerialName("replaced_on") val replacedOn: String? = null,
    val manufacturer: String? = null,
    @SerialName("lamp_model") val lampModel: String? = null,
    @SerialName("lamp_code") val lampCode: String? = null,
    @SerialName("lamp_watt") val lampWatt: Int? = null,
    @SerialName("lamp_count") val lampCount: Int? = null,
    @SerialName("warranty_months") val warrantyMonths: Int? = null,
    @SerialName("label_photo_missing_reason") val labelPhotoMissingReason: String? = null,
    val note: String? = null,
    @SerialName("old_fixture_id") val oldFixtureId: String? = null,
    @SerialName("new_fixture_id") val newFixtureId: String? = null,
    @SerialName("fixture_missing") val fixtureMissing: Boolean = false,
)

fun WorkOrderFixtureChangeDto.asRequest() =
    FixtureChangeRequestDto(
        poleId = poleId,
        action = action,
        replacedOn = replacedOn,
        manufacturer = manufacturer,
        lampModel = lampModel,
        lampCode = lampCode,
        lampWatt = lampWatt,
        lampCount = lampCount,
        warrantyMonths = warrantyMonths,
        labelPhotoMissingReason = labelPhotoMissingReason,
        note = note,
    )
