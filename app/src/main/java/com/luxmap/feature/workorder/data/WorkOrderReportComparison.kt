package com.luxmap.feature.workorder.data

import com.luxmap.feature.workorder.data.dto.WorkOrderDetailDto
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.sync.FaultOutcome
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal fun WorkOrderDetailDto.holdsReportOf(completion: LocalWorkOrderCompletionEntity): Boolean {
    if (reportNote?.trim() != completion.reportNote.trim() ||
        materialsUsed.orEmpty().trim() != completion.materialsUsed.orEmpty().trim()
    ) {
        return false
    }
    if (taskKind != "inspection") return true
    val expected =
        try {
            completion.faultOutcomesJson?.let { Json.decodeFromString<List<FaultOutcome>>(it) }.orEmpty()
        } catch (_: SerializationException) {
            return false
        }
    return expected.size == faults.size && expected.map { it.faultId }.distinct().size == expected.size &&
        expected.associate { it.faultId to it.outcome } == faults.associate { it.faultId to it.inspectionOutcome }
}
