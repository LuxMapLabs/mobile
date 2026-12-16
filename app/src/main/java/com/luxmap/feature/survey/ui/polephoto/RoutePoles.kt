package com.luxmap.feature.survey.ui.polephoto

import com.luxmap.feature.survey.data.PoleListItem

const val OFF_ROUTE_LABEL = "Ngoài tuyến"

data class RouteSegment<T>(
    val segmentId: String?,
    val label: String,
    val items: List<T>,
)

fun <T> groupBySegment(
    items: List<T>,
    poleOf: (T) -> PoleListItem?,
): List<RouteSegment<T>> {
    val groups = LinkedHashMap<String?, MutableList<T>>()
    for (item in items) groups.getOrPut(poleOf(item)?.segmentId) { mutableListOf() } += item
    return groups.map { (segmentId, members) ->
        val label = members.firstNotNullOfOrNull { poleOf(it)?.segmentLabel } ?: segmentId ?: OFF_ROUTE_LABEL
        RouteSegment(segmentId, label, members)
    }
}

fun isMultiSegment(poles: List<PoleListItem?>): Boolean = poles.map { it?.segmentId }.distinct().size > 1

fun routeTitle(poles: List<PoleListItem?>): String? {
    val segments = poles.map { it?.segmentId }.distinct()
    return if (segments.size > 1) {
        "${segments.size} tuyến"
    } else {
        poles.firstNotNullOfOrNull { it?.segmentLabel }
    }
}

fun <T> segmentProgressOf(
    items: List<T>,
    poleOf: (T) -> PoleListItem?,
    matches: (T) -> Boolean,
): RouteProgress? {
    val target = items.firstOrNull(matches) ?: return null
    val segmentId = poleOf(target)?.segmentId
    val segment = items.filter { poleOf(it)?.segmentId == segmentId }
    return RouteProgress(segment.indexOf(target) + 1, segment.size)
}

fun poleReference(
    position: Int?,
    displayCode: String,
    segmentLabel: String?,
): String = listOfNotNull(position?.let { "Cột $it" }, displayCode, segmentLabel).joinToString(" · ")

internal fun routeProgressOf(
    poles: List<PoleListItem>,
    poleId: String,
): Pair<RouteProgress, PoleListItem>? {
    val item = poles.firstOrNull { it.poleId == poleId } ?: return null
    val progress = segmentProgressOf(poles, { it }) { it.poleId == poleId } ?: return null
    return progress to item
}

fun PoleListUiState.Success.routeLabelOf(row: PoleListRowState): String? =
    row.identification?.segmentLabel?.takeIf { isMultiSegment }

fun overviewTitle(state: PoleListUiState.Success): String =
    if (state.isMultiSegment) {
        "Cả ${state.routeTitle} · ${state.poles.size} cột"
    } else {
        "Toàn tuyến · ${state.poles.size} cột"
    }
