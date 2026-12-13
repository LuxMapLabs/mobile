package com.luxmap.feature.survey.data.dto

import com.luxmap.feature.workorder.data.dto.PoleCoordinateDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PoleListItemDto(
    @SerialName("pole_id") val poleId: String,
    val position: Int? = null,
    val location: PoleCoordinateDto? = null,
    @SerialName("fixture_status") val fixtureStatus: String,
    @SerialName("segment_id") val segmentId: String? = null,
    val note: String? = null,
    @SerialName("fixture_type") val fixtureType: String? = null,
    @SerialName("lamp_watt") val lampWatt: Int? = null,
    @SerialName("lamp_count") val lampCount: Int? = null,
    @SerialName("fixture_count") val fixtureCount: Int? = null,
    @SerialName("near_sensitive_poi") val nearSensitivePoi: Boolean? = null,
    @SerialName("external_ref") val externalRef: String? = null,
    @SerialName("segment_external_ref") val segmentExternalRef: String? = null,
    @SerialName("segment_name") val segmentName: String? = null,
    @SerialName("fixture_id") val fixtureId: String? = null,
    @SerialName("warranty_expiry") val warrantyExpiry: String? = null,
    val manufacturer: String? = null,
    @SerialName("lamp_model") val lampModel: String? = null,
)
