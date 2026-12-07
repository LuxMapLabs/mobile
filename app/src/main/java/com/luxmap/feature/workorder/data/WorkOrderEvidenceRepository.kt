package com.luxmap.feature.workorder.data

import com.luxmap.feature.workorder.data.dto.EvidenceItemDto
import kotlinx.coroutines.flow.Flow

interface WorkOrderEvidenceRepository {
    suspend fun cached(workOrderId: String): List<EvidenceItemDto>

    suspend fun cachedSnapshot(workOrderId: String): List<EvidenceItemDto>?

    fun observeCachedSnapshot(workOrderId: String): Flow<List<EvidenceItemDto>?>

    suspend fun refreshFromServer(workOrderId: String): List<EvidenceItemDto>

    suspend fun refresh(workOrderId: String): List<EvidenceItemDto>

    suspend fun invalidate(workOrderId: String)
}
