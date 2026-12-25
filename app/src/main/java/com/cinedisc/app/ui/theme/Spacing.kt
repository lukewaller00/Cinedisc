package com.cinedisc.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Semantic spacing tokens aligned to a strict 4dp/8dp base grid
 * (Atlassian space.*, Carbon $spacing-01..12, Fluent 2 optical micro-steps).
 */
object CinediscSpacing {
    // Micro / Component spacing
    val xxs: Dp = 2.dp      // Optical only (hairline badge vertical pad, icon nudge)
    val xs: Dp = 4.dp       // Tight inline stack, compact corner padding
    val optical: Dp = 6.dp  // Optical icon-to-label gap, tight chip pad
    val sm: Dp = 8.dp       // 1x base unit (chip gaps, compact row internals)
    val md: Dp = 12.dp      // Grid gutters, card list gaps, card element stack
    val lg: Dp = 16.dp      // Standard compact screen margin, card internal padding

    // Macro / Layout spacing
    val xl: Dp = 24.dp      // Section separation, sheet margins, medium outer margins
    val xxl: Dp = 32.dp     // Major empty states, expanded outer margins
    val xxxl: Dp = 48.dp    // Minimum interactive touch target dimension
    val bottomClearance: Dp = 96.dp // Single-FAB scroll clearance

    fun screenMargin(tier: WindowWidthTier): Dp = when (tier) {
        WindowWidthTier.COMPACT -> lg
        WindowWidthTier.MEDIUM -> xl
        WindowWidthTier.EXPANDED -> xxl
    }

    fun gridMinCell(tier: WindowWidthTier): Dp = when (tier) {
        WindowWidthTier.COMPACT -> 112.dp
        WindowWidthTier.MEDIUM -> 128.dp
        WindowWidthTier.EXPANDED -> 144.dp
    }
}

enum class WindowWidthTier { COMPACT, MEDIUM, EXPANDED }

@Composable
fun rememberWindowWidthTier(): WindowWidthTier {
    val widthDp = LocalConfiguration.current.screenWidthDp
    return when {
        widthDp >= 840 -> WindowWidthTier.EXPANDED
        widthDp >= 600 -> WindowWidthTier.MEDIUM
        else -> WindowWidthTier.COMPACT
    }
}
