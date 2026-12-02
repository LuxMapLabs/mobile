package com.luxmap.core.sync

internal const val DEPENDENCY_FAILED = "Dependency op failed"
internal const val SYNC_ATTEMPTS_EXHAUSTED = "Exceeded retry attempts"

interface SyncOpHandler {
    val opType: String

    suspend fun handle(payloadJson: String): SyncOpResult
}

sealed interface SyncOpResult {
    data object Done : SyncOpResult

    data object RetryLater : SyncOpResult

    data object Unavailable : SyncOpResult

    data object WaitingForDependency : SyncOpResult

    data class Failed(val message: String) : SyncOpResult

    data class Conflict(val message: String) : SyncOpResult
}
