package com.luxmap.feature.workorder.data

import com.luxmap.core.network.ApiErrorBody
import com.luxmap.core.network.WorkOrdersApi
import com.luxmap.core.network.errorBodyOrNull
import com.luxmap.core.offline.LocalOfflineSnapshotEntity
import com.luxmap.core.offline.OfflineSnapshotDao
import com.luxmap.feature.workorder.data.dto.FeederRepairDto
import com.luxmap.feature.workorder.data.dto.FeederRepairRequestDto
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import retrofit2.HttpException
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RealFeederRepairRepository
    @Inject
    constructor(
        private val api: WorkOrdersApi,
        private val snapshots: OfflineSnapshotDao,
    ) : FeederRepairRepository {
        private val mutex = Mutex()

        override suspend fun known(workOrderId: String): List<FeederRepair> = read(workOrderId).map { it.toDomain() }

        override suspend fun options(workOrderId: String): List<String> =
            snapshots.get(optionsKey(workOrderId))
                ?.let { runCatching { Json.decodeFromString<List<String>>(it.json) }.getOrNull() }
                .orEmpty()

        override suspend fun start(
            workOrderId: String,
            feederId: String?,
        ): FeederRepairOutcome = send(workOrderId, "start", feederId)

        override suspend fun finish(
            workOrderId: String,
            feederId: String?,
        ): FeederRepairOutcome = send(workOrderId, "finish", feederId)

        override suspend fun forgetOpen(workOrderId: String) =
            update(workOrderId) { rows -> rows.filter { it.endedAt != null } }

        private suspend fun send(
            workOrderId: String,
            action: String,
            feederId: String?,
        ): FeederRepairOutcome =
            try {
                val result = api.repairFeeder(workOrderId, FeederRepairRequestDto(action, feederId))
                update(workOrderId) { rows -> rows.filter { it.feederId != result.feederId } + result }
                FeederRepairOutcome.Saved(result.toDomain())
            } catch (_: IOException) {
                FeederRepairOutcome.Failed(FeederRepairError.NO_CONNECTION)
            } catch (_: SerializationException) {
                FeederRepairOutcome.Failed(FeederRepairError.UNKNOWN)
            } catch (e: HttpException) {
                val outcome = outcomeOf(e.code(), e.errorBodyOrNull())
                if (outcome == FeederRepairOutcome.Failed(FeederRepairError.NOT_STARTED)) {
                    update(workOrderId) { rows ->
                        rows.filter { it.endedAt != null || (feederId != null && it.feederId != feederId) }
                    }
                }
                if (action == "start" && outcome is FeederRepairOutcome.SelectFeeder && known(workOrderId).isEmpty()) {
                    val json = Json.encodeToString(outcome.feederIds)
                    snapshots.put(LocalOfflineSnapshotEntity(optionsKey(workOrderId), json, Instant.now()))
                }
                outcome
            }

        private suspend fun update(
            workOrderId: String,
            change: (List<FeederRepairDto>) -> List<FeederRepairDto>,
        ) = mutex.withLock {
            val current = read(workOrderId)
            val next = change(current)
            if (next != current) {
                snapshots.put(LocalOfflineSnapshotEntity(key(workOrderId), Json.encodeToString(next), Instant.now()))
            }
        }

        private suspend fun read(workOrderId: String): List<FeederRepairDto> =
            snapshots.get(key(workOrderId))
                ?.let { runCatching { Json.decodeFromString<List<FeederRepairDto>>(it.json) }.getOrNull() }
                .orEmpty()

        private fun optionsKey(workOrderId: String) = "feeder_options:$workOrderId"

        private fun key(workOrderId: String) = "feeder_repair:$workOrderId"
    }

private fun FeederRepairDto.toDomain() = FeederRepair(feederId, startedAt, endedAt)

private fun outcomeOf(
    httpCode: Int,
    body: ApiErrorBody?,
): FeederRepairOutcome {
    val feederIds = body?.feederIds().orEmpty()
    if (body?.code == "WORK_ORDER_FEEDER_SELECTION_REQUIRED" && feederIds.isNotEmpty()) {
        return FeederRepairOutcome.SelectFeeder(feederIds)
    }
    val error =
        when (body?.code) {
            "WORK_ORDER_FEEDER_NOT_FOUND" -> FeederRepairError.NO_FEEDER
            "FEEDER_ALREADY_REPAIRING" -> FeederRepairError.ALREADY_REPAIRING
            "FEEDER_REPAIR_NOT_STARTED" -> FeederRepairError.NOT_STARTED
            "INVALID_STATE_TRANSITION" -> FeederRepairError.NOT_IN_PROGRESS
            "WORK_ORDER_NOT_FOUND", "ROLE_FORBIDDEN" -> FeederRepairError.NO_ACCESS
            else -> if (httpCode == 403) FeederRepairError.NO_ACCESS else FeederRepairError.UNKNOWN
        }
    return FeederRepairOutcome.Failed(error)
}

private fun ApiErrorBody.feederIds(): List<String> =
    ((details as? JsonObject)?.get("feeder_ids") as? JsonArray)
        ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        .orEmpty()
