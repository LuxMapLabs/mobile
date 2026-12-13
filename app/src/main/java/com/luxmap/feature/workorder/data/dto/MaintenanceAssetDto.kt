package com.luxmap.feature.workorder.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AssetTargetDto(
    @SerialName("asset_kind") val assetKind: String,
    @SerialName("asset_id") val assetId: String,
)

@Serializable
data class MaintenanceAssetDto(
    @SerialName("work_order_id") val workOrderId: String,
    val position: Int,
    @SerialName("asset_kind") val assetKind: String,
    @SerialName("asset_id") val assetId: String,
    @SerialName("cabinet_id") val cabinetId: String? = null,
    @SerialName("cabinet_name") val cabinetName: String? = null,
    val location: AssetLocationDto? = null,
    @SerialName("install_date") val installDate: String? = null,
    @SerialName("maintenance_interval_months") val maintenanceIntervalMonths: Int? = null,
    @SerialName("last_maintained_at") val lastMaintainedAt: String? = null,
    @SerialName("next_maintenance_due") val nextMaintenanceDue: String? = null,
    @SerialName("maintenance_status") val maintenanceStatus: String = "unknown",
    @SerialName("deleted_at") val deletedAt: String? = null,
)

@Serializable
data class AssetLocationDto(
    val lat: Double,
    val lng: Double,
)
