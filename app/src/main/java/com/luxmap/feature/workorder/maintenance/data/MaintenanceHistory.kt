package com.luxmap.feature.workorder.maintenance.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
data class MaintenanceRecordDto(
    @SerialName("maintenance_id") val maintenanceId: String,
    @SerialName("performed_at") val performedAt: String,
    @SerialName("performed_by_name") val performedByName: String? = null,
    val note: String? = null,
    @SerialName("work_order_id") val workOrderId: String? = null,
)

@Serializable
data class MaintenanceRecordPageDto(
    val items: List<MaintenanceRecordDto> = emptyList(),
    val total: Int = 0,
)

data class MaintenanceRecord(
    val maintenanceId: String,
    val performedAt: String,
    val performedByName: String?,
    val note: String?,
    val workOrderId: String?,
)

sealed interface MaintenanceHistoryResult {
    data class Loaded(
        val records: List<MaintenanceRecord>,
        val isStale: Boolean = false,
        val fetchedAt: Instant? = null,
    ) : MaintenanceHistoryResult

    data class Unavailable(val isNetworkError: Boolean) : MaintenanceHistoryResult
}

internal fun MaintenanceRecordDto.toDomain() =
    MaintenanceRecord(
        maintenanceId = maintenanceId,
        performedAt = performedAt,
        performedByName = performedByName?.takeIf { it.isNotBlank() },
        note = note?.trim()?.takeIf { it.isNotEmpty() },
        workOrderId = workOrderId,
    )
