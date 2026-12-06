package com.luxmap.feature.map.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AssetPolePageDto(val total: Int, val items: List<AssetPoleItemDto>)

@Serializable
data class AssetPoleItemDto(
    @SerialName("pole_id") val poleId: String,
    @SerialName("external_ref") val externalRef: String? = null,
)

@Serializable
data class AssetSegmentPageDto(val total: Int, val items: List<AssetSegmentItemDto>)

@Serializable
data class AssetSegmentItemDto(
    @SerialName("segment_id") val segmentId: String,
    @SerialName("external_ref") val externalRef: String? = null,
)

@Serializable
data class AssetCabinetPageDto(val total: Int, val items: List<AssetCabinetItemDto>)

@Serializable
data class AssetCabinetItemDto(
    @SerialName("cabinet_id") val cabinetId: String,
    @SerialName("external_ref") val externalRef: String? = null,
)

@Serializable
data class AssetFeederPageDto(val total: Int, val items: List<AssetFeederItemDto>)

@Serializable
data class AssetFeederItemDto(
    @SerialName("feeder_id") val feederId: String,
    @SerialName("external_ref") val externalRef: String? = null,
    @SerialName("power_state") val healthState: String? = null,
    @SerialName("lamp_state") val lampState: String? = null,
)

@Serializable
data class AssetPoleDetailDto(val pole: AssetPoleSummaryDto)

@Serializable
data class AssetPoleSummaryDto(
    @SerialName("external_ref") val externalRef: String? = null,
    @SerialName("near_sensitive_poi") val nearSensitivePoi: Boolean = false,
)
