package com.luxmap.feature.workorder.polegps.data

import com.luxmap.feature.workorder.data.WorkOrderPoleLocation
import com.luxmap.feature.workorder.data.dto.EvidenceItemDto
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import java.io.File
import java.time.temporal.ChronoUnit

enum class PolePhotoStatus { RETAINED, NEW_MEASUREMENT, MISSING, UNVERIFIED }

internal fun List<EvidenceItemDto>.observationPoleIds(): Set<String> =
    filter { it.kind == "observation" }.mapNotNull { it.poleId }.toSet()

fun PoleMeasurement.isRetained(
    prior: WorkOrderPoleLocation?,
    evidence: List<LocalWorkOrderEvidenceEntity> = emptyList(),
): Boolean {
    if (source == MeasurementSource.SERVER) return true
    if (prior == null || hasNewPhoto || hasUnresolvedLinkedPhoto(evidence)) return false
    // A lamp-only report (PG-24) holds no position, so it matches only a measurement that keeps the stored position,
    // whatever the photo's own position; a positioned report matches only one that sends the same position.
    val samePosition =
        if (prior.lat == null) {
            keepPosition
        } else {
            !keepPosition && lat == prior.lat && lng == prior.lng && accuracyM == prior.accuracyM
        }
    return poleId == prior.poleId && samePosition &&
        capturedAt.truncatedTo(ChronoUnit.MICROS) == prior.capturedAt.truncatedTo(ChronoUnit.MICROS) &&
        observedLampState?.wire == prior.observedLampState
}

private fun PoleMeasurement.hasUnresolvedLinkedPhoto(evidence: List<LocalWorkOrderEvidenceEntity>): Boolean =
    evidenceClientOpId != null && evidence.any { it.clientOpId == evidenceClientOpId && it.uploadStatus != "synced" }

internal fun PoleMeasurement.matchingPhoto(
    evidence: List<LocalWorkOrderEvidenceEntity>,
): LocalWorkOrderEvidenceEntity? =
    evidence.filter {
        it.kind == "observation" && it.poleId == poleId && it.uploadStatus != "superseded" &&
            it.capturedAt == capturedAt && it.lat == lat && it.lng == lng &&
            (photoFilePath == null || it.filePath == photoFilePath)
    }.let { matching ->
        matching.firstOrNull { it.clientOpId == evidenceClientOpId } ?: matching.firstOrNull()
    }

internal fun PoleMeasurement.photoStatus(
    prior: WorkOrderPoleLocation?,
    serverObservationPoleIds: Set<String>?,
    evidence: List<LocalWorkOrderEvidenceEntity>,
): PolePhotoStatus {
    if (photoMissingOnServer || photoReplacementRequired) return PolePhotoStatus.MISSING
    if (isRetained(prior, evidence)) {
        if (serverObservationPoleIds?.contains(poleId) == true ||
            evidence.any { it.kind == "observation" && it.poleId == poleId && it.uploadStatus == "synced" }
        ) {
            return PolePhotoStatus.RETAINED
        }
        return if (serverObservationPoleIds == null) PolePhotoStatus.UNVERIFIED else PolePhotoStatus.MISSING
    }
    val matching = matchingPhoto(evidence)
    val usable =
        when (matching?.uploadStatus) {
            "synced" -> true
            "failed", "replaceable_error", "conflict" -> false
            else -> (photoFilePath ?: matching?.filePath)?.let { File(it).isFile } == true
        }
    return if (usable) PolePhotoStatus.NEW_MEASUREMENT else PolePhotoStatus.MISSING
}
