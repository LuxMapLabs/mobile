package com.luxmap.feature.workorder.polegps.data

// A photo this far from the pole's stored position is flagged: the pole may have been moved, or the wrong pole shot.
// It only warns; the route corridor (ROUTE_CORRIDOR_METRES) is the check the server enforces.
const val POLE_SHIFT_WARNING_METRES = 25.0

// Metres from the pole's stored position to the measured one; null when either is missing.
fun poleShiftMetres(
    storedLat: Double?,
    storedLng: Double?,
    lat: Double?,
    lng: Double?,
): Double? {
    if (storedLat == null || storedLng == null || lat == null || lng == null) return null
    if (storedLat == 0.0 && storedLng == 0.0) return null
    return distanceMetres(storedLat, storedLng, lat, lng)
}
