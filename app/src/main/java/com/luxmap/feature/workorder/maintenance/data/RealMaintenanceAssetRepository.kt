package com.luxmap.feature.workorder.maintenance.data

import com.luxmap.core.network.AssetsApi
import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.offline.LocalOfflineSnapshotEntity
import com.luxmap.core.offline.OfflineSnapshotDao
import com.luxmap.feature.workorder.data.dto.MaintenanceAssetDto
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RealMaintenanceAssetRepository
    @Inject
    constructor(
        private val api: WorkOrdersApi,
        private val assetsApi: AssetsApi,
        private val snapshots: OfflineSnapshotDao,
    ) : MaintenanceAssetRepository {
        override suspend fun load(workOrderId: String): MaintenanceAssetsResult =
            try {
                MaintenanceAssetsResult.Loaded(fetch(workOrderId).map { it.toDomain() })
            } catch (_: IOException) {
                cached(workOrderId) ?: MaintenanceAssetsResult.Unavailable(isNetworkError = true)
            } catch (e: HttpException) {
                if (e.code() == HTTP_NOT_FOUND || e.code() == HTTP_FORBIDDEN) snapshots.remove(key(workOrderId))
                MaintenanceAssetsResult.Unavailable(isNetworkError = false)
            } catch (_: SerializationException) {
                MaintenanceAssetsResult.Unavailable(isNetworkError = false)
            }

        override suspend fun prefetch(workOrderIds: List<String>) {
            for (id in workOrderIds) {
                try {
                    fetch(id)
                } catch (_: IOException) {
                    return
                } catch (_: HttpException) {
                } catch (_: SerializationException) {
                }
            }
        }

        private suspend fun fetch(workOrderId: String): List<MaintenanceAssetDto> {
            val items = mutableListOf<MaintenanceAssetDto>()
            var page = 1
            do {
                val result = api.assets(workOrderId, page = page, pageSize = PAGE_SIZE)
                items += result.items
                page++
            } while (result.items.isNotEmpty() && items.size < result.total)
            val sorted = items.sortedBy { it.position }
            snapshots.put(LocalOfflineSnapshotEntity(key(workOrderId), json.encodeToString(sorted), Instant.now()))
            return sorted
        }

        private suspend fun cached(workOrderId: String): MaintenanceAssetsResult.Loaded? {
            val saved = snapshots.get(key(workOrderId)) ?: return null
            val items =
                runCatching { json.decodeFromString<List<MaintenanceAssetDto>>(saved.json) }.getOrNull()
                    ?: return null
            return MaintenanceAssetsResult.Loaded(
                items.map { it.toDomain() },
                isStale = true,
                fetchedAt = saved.fetchedAt,
            )
        }

        override suspend fun history(
            assetKind: String,
            assetId: String,
        ): MaintenanceHistoryResult {
            val key = "maintenance_history:$assetKind:$assetId"
            return try {
                val items = assetsApi.maintenanceHistory(assetKind, assetId, page = 1, pageSize = HISTORY_SIZE).items
                snapshots.put(LocalOfflineSnapshotEntity(key, json.encodeToString(items), Instant.now()))
                MaintenanceHistoryResult.Loaded(items.map { it.toDomain() })
            } catch (_: IOException) {
                cachedHistory(key) ?: MaintenanceHistoryResult.Unavailable(isNetworkError = true)
            } catch (e: HttpException) {
                if (e.code() == HTTP_NOT_FOUND || e.code() == HTTP_FORBIDDEN) snapshots.remove(key)
                MaintenanceHistoryResult.Unavailable(isNetworkError = false)
            } catch (_: SerializationException) {
                MaintenanceHistoryResult.Unavailable(isNetworkError = false)
            }
        }

        private suspend fun cachedHistory(key: String): MaintenanceHistoryResult.Loaded? {
            val saved = snapshots.get(key) ?: return null
            val items =
                runCatching { json.decodeFromString<List<MaintenanceRecordDto>>(saved.json) }.getOrNull()
                    ?: return null
            return MaintenanceHistoryResult.Loaded(
                items.map { it.toDomain() },
                isStale = true,
                fetchedAt = saved.fetchedAt,
            )
        }

        private fun key(workOrderId: String) = "maintenance_assets:$workOrderId"

        private companion object {
            const val PAGE_SIZE = 200
            const val HISTORY_SIZE = 20
            const val HTTP_FORBIDDEN = 403
            const val HTTP_NOT_FOUND = 404
            val json = Json { ignoreUnknownKeys = true }
        }
    }

internal fun MaintenanceAssetDto.toDomain() =
    MaintenanceAsset(
        position = position,
        kind =
            when (assetKind) {
                "cabinet" -> MaintenanceAssetKind.CABINET
                "iot_node" -> MaintenanceAssetKind.IOT_NODE
                else -> MaintenanceAssetKind.OTHER
            },
        assetId = assetId,
        cabinetId = cabinetId,
        cabinetName = cabinetName,
        lat = location?.lat,
        lng = location?.lng,
        installDate = installDate,
        maintenanceIntervalMonths = maintenanceIntervalMonths,
        lastMaintainedAt = lastMaintainedAt,
        nextMaintenanceDue = nextMaintenanceDue,
        maintenanceStatus = maintenanceStatus,
        isRemoved = deletedAt != null,
    )
