package com.luxmap.feature.survey.ui.polephoto

import com.luxmap.core.location.LocationFix
import com.luxmap.core.location.LocationTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.maplibre.android.geometry.LatLng

internal class CaptureLocator(
    private val tracker: LocationTracker,
    private val scope: CoroutineScope,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private var fix: LatLng? = null
    private var fixAtMillis = 0L
    private var lastResult: LocationFix? = null
    private var pending: Job? = null

    fun prefetch() {
        if (freshFix() != null || pending?.isActive == true) return
        pending = scope.launch { search() }
    }

    suspend fun await(): LocationFix {
        freshFix()?.let { return LocationFix.Found(it) }
        val running = pending?.takeIf { it.isActive }
        if (running != null) {
            running.join()
            return freshFix()?.let { LocationFix.Found(it) } ?: lastResult ?: LocationFix.NoSignal
        }
        return search()
    }

    private suspend fun search(): LocationFix {
        val result = tracker.locate(SEARCH_TIMEOUT_MS)
        lastResult = result
        if (result is LocationFix.Found) {
            fix = result.latLng
            fixAtMillis = nowMillis()
        }
        return result
    }

    private fun freshFix(): LatLng? = fix?.takeIf { nowMillis() - fixAtMillis <= MAX_FIX_AGE_MS }

    companion object {
        const val SEARCH_TIMEOUT_MS = 30_000L
        const val MAX_FIX_AGE_MS = 60_000L
    }
}
