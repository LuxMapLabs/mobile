package com.luxmap.feature.map.ui

import com.luxmap.feature.map.data.PoleMarker
import com.luxmap.feature.map.data.RoadSegmentLine

internal fun PoleMarker.refreshedFrom(
    latest: List<PoleMarker>,
    proposed: Boolean,
): PoleMarker {
    val current = latest.firstOrNull { it.poleId == poleId } ?: return this
    return if (proposed) copy(externalRef = current.externalRef ?: externalRef) else current
}

internal fun RoadSegmentLine.refreshedFrom(latest: List<RoadSegmentLine>): RoadSegmentLine =
    latest.firstOrNull { it.segmentId == segmentId } ?: this
