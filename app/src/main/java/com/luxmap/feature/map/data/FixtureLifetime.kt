package com.luxmap.feature.map.data

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val LIFETIME_LOW_RATIO = 0.1

fun fixtureLifetimeAlert(
    ratedHours: Double?,
    onHours: Double?,
    remainingHours: Double?,
): String? {
    val rated = ratedHours?.takeIf { it.isFinite() && it > 0 } ?: return null
    onHours?.takeIf { it.isFinite() } ?: return null
    val remaining = remainingHours?.takeIf { it.isFinite() } ?: return null
    return when {
        remaining < 0 -> "Quá tuổi thọ ${formatHours(-remaining)} giờ"
        remaining / rated < LIFETIME_LOW_RATIO ->
            "Còn ${formatHours(remaining)} giờ (${(remaining / rated * 100).roundToInt()}%)"
        else -> null
    }
}

private fun formatHours(hours: Double): String =
    NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(hours.roundToLong())
