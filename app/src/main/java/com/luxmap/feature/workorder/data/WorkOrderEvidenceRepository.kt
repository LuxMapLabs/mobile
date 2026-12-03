package com.luxmap.feature.workorder.data

import com.luxmap.feature.workorder.data.dto.EvidenceItemDto

interface WorkOrderEvidenceRepository {
    suspend fun cached(workOrderId: String): List<EvidenceItemDto>

    suspend fun refresh(workOrderId: String): List<EvidenceItemDto>

    suspend fun invalidate(workOrderId: String)
}
