package com.luxmap.feature.survey.ui.polephoto

import com.luxmap.feature.survey.data.entity.LocalPolePhotoEntity
import com.luxmap.feature.survey.data.entity.LocalSurveyPoleSkipEntity

data class SurveyProgress(
    val total: Int,
    val done: Int,
    val onCount: Int,
    val offCount: Int,
    val unsureCount: Int,
    val skippedCount: Int,
) {
    val hasStarted: Boolean get() = done > 0 || onCount + offCount + unsureCount > 0
}

fun surveyProgressOf(
    poleIds: List<String>,
    photos: List<LocalPolePhotoEntity>,
    skips: List<LocalSurveyPoleSkipEntity>,
    uploadStatuses: Map<String, String>,
): SurveyProgress {
    val latestByPole = photos.groupBy { it.poleId }.mapValues { it.value.first() }
    val skipped = skips.map { it.poleId }.toSet()
    var done = 0
    val counts = mutableMapOf<Observation, Int>()
    poleIds.forEach { poleId ->
        if (poleId in skipped) {
            done++
            return@forEach
        }
        val photo = latestByPole[poleId] ?: return@forEach
        val observation = Observation.fromWire(photo.engineerObservation)
        if (observation != null) counts[observation] = (counts[observation] ?: 0) + 1
        val status = uploadStatuses[photo.photoId]
        val finished = status == null || status == "done" || status == "failed" || status == "conflict"
        val rejected = photo.serverPhotoId == null && finished
        val uploaded = photo.serverPhotoId != null && (status == null || status == "done")
        val confirmed = isConclusive(photo.draftFinalCvState ?: photo.finalCvState) && uploaded
        if (!rejected && (observation != null || confirmed)) done++
    }
    return SurveyProgress(
        total = poleIds.size,
        done = done,
        onCount = counts[Observation.ON] ?: 0,
        offCount = counts[Observation.OFF] ?: 0,
        unsureCount = counts[Observation.UNSURE] ?: 0,
        skippedCount = poleIds.count { it in skipped },
    )
}
