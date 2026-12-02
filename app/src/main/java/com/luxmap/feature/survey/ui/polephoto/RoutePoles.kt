package com.luxmap.feature.survey.ui.polephoto

import com.luxmap.feature.survey.data.PoleListItem

internal fun routeProgressOf(
    poles: List<PoleListItem>,
    poleId: String,
): Pair<RouteProgress, PoleListItem>? {
    val index = poles.indexOfFirst { it.poleId == poleId }
    return if (index >= 0) RouteProgress(index + 1, poles.size) to poles[index] else null
}
