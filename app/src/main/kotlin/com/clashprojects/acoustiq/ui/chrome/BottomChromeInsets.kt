package com.clashprojects.acoustiq.ui.chrome

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.kyant.backdrop.backdrops.LayerBackdrop

object BottomChromeMetrics {
    val DOCK_HEIGHT = 64.dp
    val INLINE_CIRCLE_SIZE = 52.dp
    val MINI_PLAYER_HEIGHT = 56.dp
    val CHROME_GAP = 10.dp
    val HORIZONTAL_MARGIN = 16.dp
    val BOTTOM_BREATHING_ROOM = 16.dp
    val MAX_DOCK_ROW_WIDTH = 408.dp
    val MAX_CHROME_WIDTH = 428.dp
}

/**
 * Total bottom clearance required so scrolling lists clear the floating dock + mini-player
 * while still flowing edge-to-edge behind the translucent glass.
 */
val LocalBottomChromeInset = compositionLocalOf<Dp> { 0.dp }

/** Shared backdrop layer captured behind floating chrome on Liquid Glass mode. */
val LocalAppBackdrop = compositionLocalOf<LayerBackdrop?> { null }

/** Active glass rendering quality across floating chrome surfaces. */
val LocalGlassMode = compositionLocalOf { GlassMode.OPTICAL }

/** Enables single-pass glass optimization on mid-range GPUs without dropping refraction. */
val LocalGlassPerformanceMode = compositionLocalOf { false }

val bottomChromePadding: Dp
    @Composable
    @ReadOnlyComposable
    get() = LocalBottomChromeInset.current

/**
 * Pure dp calculation for bottom clearance (unit-testable on the JVM).
 */
fun computeBottomChromeInsetDp(
    navBarBottomDp: Float,
    dockHeightDp: Float = 64f,
    hasMiniPlayer: Boolean,
    miniPlayerHeightDp: Float = 56f,
    gapDp: Float = 10f,
    breathingRoomDp: Float = 16f,
): Float {
    val safeNav = navBarBottomDp.coerceAtLeast(0f)
    val miniTotal = if (hasMiniPlayer) miniPlayerHeightDp + gapDp else 0f
    return safeNav + dockHeightDp + miniTotal + gapDp + breathingRoomDp
}
