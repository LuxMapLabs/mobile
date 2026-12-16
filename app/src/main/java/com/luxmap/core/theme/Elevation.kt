package com.luxmap.core.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class LuxElevation(
    val summary: Dp,
)

internal val LightElevation = LuxElevation(summary = 2.dp)

internal val NightFieldElevation = LuxElevation(summary = 0.dp)

internal val LocalLuxElevation = staticCompositionLocalOf { LightElevation }
