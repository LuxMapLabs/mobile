package com.luxmap.feature.workorder.polegps.ui

import com.luxmap.feature.workorder.polegps.data.CorridorCheck
import com.luxmap.feature.workorder.polegps.data.POLE_SHIFT_WARNING_METRES
import com.luxmap.feature.workorder.polegps.data.ROUTE_CORRIDOR_METRES
import java.util.Locale

fun corridorListLabel(check: CorridorCheck): String? =
    when (check) {
        is CorridorCheck.Inside -> "Cách tuyến ${metres(check.distanceM)} / ${metres(ROUTE_CORRIDOR_METRES)}"
        is CorridorCheck.Outside ->
            "Ngoài hành lang tuyến, cách tuyến ${metres(check.distanceM)} / ${metres(ROUTE_CORRIDOR_METRES)}"
        CorridorCheck.Unknown -> null
    }

fun corridorPreviewLabel(check: CorridorCheck): String =
    corridorListLabel(check) ?: "Chưa kiểm tra được hành lang tuyến"

fun outsideCorridorLabel(
    poleCode: String,
    distanceM: Double,
): String = "$poleCode · cách tuyến ${metres(distanceM)}"

fun previousDistanceLabel(distanceM: Double?): String? = distanceM?.let { "Lệch vị trí cũ ${metres(it)}" }

fun poleShiftLabel(shiftM: Double): String = "Dời ${metres(shiftM)} so với vị trí hiện có"

fun poleShiftWarning(shiftM: Double): String =
    "Cột dời ${metres(shiftM)} so với vị trí hiện có, quá ${metres(POLE_SHIFT_WARNING_METRES)}. " +
        "Kiểm tra đã chụp đúng cột chưa."

private fun metres(value: Double): String = "%.1f m".format(Locale.ROOT, value)
