package com.luxmap.feature.workorder.data

sealed interface EvidenceReconciliation {
    data object Accepted : EvidenceReconciliation

    data class CanReopen(val clientOpId: String) : EvidenceReconciliation

    data class NeedsPhotoReplacement(
        val clientOpId: String,
        val poleIds: Set<String> = emptySet(),
    ) : EvidenceReconciliation

    data class Blocked(val message: String, val remote: WorkOrderDetail? = null) : EvidenceReconciliation

    data object Unavailable : EvidenceReconciliation
}
