package com.luxmap.feature.workorder.data

data class FeederRepair(
    val feederId: String,
    val startedAt: String,
    val endedAt: String?,
) {
    val isRepairing: Boolean get() = endedAt == null
}

enum class FeederRepairError {
    NO_CONNECTION,
    NO_FEEDER,
    ALREADY_REPAIRING,
    NOT_STARTED,
    NOT_IN_PROGRESS,
    NO_ACCESS,
    UNKNOWN,
}

sealed interface FeederRepairOutcome {
    data class Saved(val repair: FeederRepair) : FeederRepairOutcome

    data class SelectFeeder(val feederIds: List<String>) : FeederRepairOutcome

    data class Failed(val error: FeederRepairError) : FeederRepairOutcome
}

interface FeederRepairRepository {
    suspend fun known(workOrderId: String): List<FeederRepair>

    suspend fun options(workOrderId: String): List<String>

    suspend fun start(
        workOrderId: String,
        feederId: String? = null,
    ): FeederRepairOutcome

    suspend fun finish(
        workOrderId: String,
        feederId: String? = null,
    ): FeederRepairOutcome

    suspend fun forgetOpen(workOrderId: String)
}
