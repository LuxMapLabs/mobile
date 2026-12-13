package com.luxmap.feature.workorder.maintenance.data

import java.time.Instant

enum class MaintenanceAssetKind { CABINET, IOT_NODE, OTHER }

data class MaintenanceAsset(
    val position: Int,
    val kind: MaintenanceAssetKind,
    val assetId: String,
    val cabinetId: String?,
    val cabinetName: String?,
    val lat: Double?,
    val lng: Double?,
    val installDate: String? = null,
    val maintenanceIntervalMonths: Int? = null,
    val lastMaintainedAt: String?,
    val nextMaintenanceDue: String?,
    val maintenanceStatus: String,
    val isRemoved: Boolean,
)

sealed interface MaintenanceAssetsResult {
    data class Loaded(
        val assets: List<MaintenanceAsset>,
        val isStale: Boolean = false,
        val fetchedAt: Instant? = null,
    ) : MaintenanceAssetsResult

    data class Unavailable(val isNetworkError: Boolean) : MaintenanceAssetsResult
}

interface MaintenanceAssetRepository {
    suspend fun load(workOrderId: String): MaintenanceAssetsResult

    suspend fun prefetch(workOrderIds: List<String>)

    suspend fun history(
        assetKind: String,
        assetId: String,
    ): MaintenanceHistoryResult
}
