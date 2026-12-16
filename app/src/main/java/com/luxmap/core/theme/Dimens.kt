package com.luxmap.core.theme

import androidx.compose.ui.unit.dp

// Spacing scale (mục 4.1 Design System v2.0)
object Spacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 40.dp
}

object LuxSpacing {
    val screen = Spacing.lg
    val sectionGap = Spacing.xl
    val cardGap = Spacing.md
    val cardPadding = Spacing.lg
}

// Radius / touch target (mục 4.2). Nút và mọi vùng chạm tối thiểu 48dp — một tay, có thể đeo găng tay.
object Dimens {
    val radiusSmall = 8.dp
    val radiusMedium = 12.dp
    val radiusLarge = 16.dp
    val radiusSheet = 28.dp
    val radiusPill = 999.dp
    val minTouchTarget = 48.dp
}

val PrimaryButtonHeight = 56.dp
