package com.luxmap.feature.survey.ui.polephoto

import com.luxmap.feature.survey.data.PoleListItem
import com.luxmap.feature.survey.data.PoleListRepository
import com.luxmap.feature.survey.data.PolePhotoRepository
import kotlinx.coroutines.flow.first

private val REJECTED_UPLOADS = setOf("failed", "conflict")

internal suspend fun PoleListRepository.routePoles(workOrderId: String): List<PoleListItem> =
    cachedPoles(workOrderId).ifEmpty { poles(workOrderId).getOrNull()?.poles.orEmpty() }

internal fun routeProgressOf(
    poles: List<PoleListItem>,
    poleId: String,
): Pair<RouteProgress, PoleListItem>? {
    val index = poles.indexOfFirst { it.poleId == poleId }
    return if (index >= 0) RouteProgress(index + 1, poles.size) to poles[index] else null
}

internal suspend fun PolePhotoRepository.nextPoleToCapture(
    workOrderId: String,
    poles: List<PoleListItem>,
    currentPoleId: String,
): String? {
    val latestByPole = observePhotos(workOrderId).first().distinctBy { it.poleId }
    val statuses = observeUploadStatuses(latestByPole.map { it.photoId }).first()
    val done =
        latestByPole
            .filterNot { it.serverPhotoId == null && statuses[it.photoId] in REJECTED_UPLOADS }
            .filter { it.engineerObservation != null || isConclusive(it.draftFinalCvState ?: it.finalCvState) }
            .map { it.poleId }
            .toSet() + observeSkips(workOrderId).first().map { it.poleId }
    val start = poles.indexOfFirst { it.poleId == currentPoleId } + 1
    return (poles.drop(start) + poles.take(start))
        .firstOrNull { it.poleId != currentPoleId && it.poleId !in done }
        ?.poleId
}
