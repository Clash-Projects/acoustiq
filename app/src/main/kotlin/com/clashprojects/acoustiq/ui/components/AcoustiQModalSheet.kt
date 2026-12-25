package com.clashprojects.acoustiq.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.clashprojects.acoustiq.ui.chrome.frostedPopupSurface
import com.clashprojects.acoustiq.ui.theme.AccentPreset
import com.clashprojects.acoustiq.ui.theme.AcoustiQPaletteResolver
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.wallpaperAccent
import kotlinx.coroutines.launch

/** Driven open/close transition fraction (0 -> hidden, 1 -> resting) for active overlays. */
val LocalOverlayProgress = compositionLocalOf<Float?> { null }

/** False once an overlay begins closing so BackHandler stops intercepting during exit frames. */
val LocalOverlayActive = compositionLocalOf { true }

/**
 * Shared enter/exit progress driver: uses [LocalOverlayProgress] inside [AnimatedOverlayPresence]
 * or springs in cleanly when mounted standalone.
 */
@Composable
fun rememberOverlayProgress(): Float {
    val externalProgress = LocalOverlayProgress.current
    val internalProgress = remember { Animatable(if (externalProgress != null) 1f else 0f) }
    LaunchedEffect(externalProgress == null) {
        if (externalProgress == null) {
            internalProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 440f),
            )
        }
    }
    return externalProgress ?: internalProgress.value
}

/**
 * Keeps an overlay mounted until its close animation completes so menus and sheets animate out cleanly.
 */
@Composable
fun AnimatedOverlayPresence(
    visible: Boolean,
    content: @Composable () -> Unit,
) {
    val progress = remember { Animatable(0f) }
    var mounted by remember { mutableStateOf(visible) }

    LaunchedEffect(visible) {
        if (visible) {
            mounted = true
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 440f),
            )
        } else if (mounted) {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
            )
            mounted = false
        }
    }

    if (mounted) {
        CompositionLocalProvider(
            LocalOverlayProgress provides progress.value,
            LocalOverlayActive provides visible,
        ) {
            content()
        }
    }
}

/**
 * Animated mount helper for nullable modal state objects (selected item, held album, playlist, etc.).
 */
@Composable
fun <T> AnimatedNullableOverlay(
    value: T?,
    content: @Composable (T) -> Unit,
) {
    var cached by remember { mutableStateOf(value) }
    if (value != null) {
        cached = value
    }
    AnimatedOverlayPresence(visible = value != null) {
        cached?.let { content(it) }
    }
}

/**
 * Forces dark-over-art palette for overlays launched above Now Playing artwork.
 */
@Composable
fun ProvideOverArtPolarity(
    overNowPlaying: Boolean,
    accentPreset: AccentPreset,
    content: @Composable () -> Unit,
) {
    if (!overNowPlaying) {
        content()
        return
    }
    val wallpaperAccent = wallpaperAccent(isDark = true)
    val overArtColors = remember(accentPreset, wallpaperAccent) {
        AcoustiQPaletteResolver.resolveOverArt(accentPreset, wallpaperAccent)
    }
    CompositionLocalProvider(LocalAcoustiQColors provides overArtColors) {
        content()
    }
}

/**
 * Custom bottom sheet host replacing Material 3 ModalBottomSheet.
 * Only the top drag handle drags to dismiss, keeping inner LazyColumn scroll and row reordering conflict-free.
 */
@Composable
fun AcoustiQModalSheet(
    onDismiss: () -> Unit,
    maxWidth: Dp = 560.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val overlayActive = LocalOverlayActive.current
    val progress = rememberOverlayProgress().coerceIn(0f, 1.1f)
    val sheetAlpha = progress.coerceIn(0f, 1f)
    val dragOffsetY = remember { Animatable(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var liveDragY by remember { mutableFloatStateOf(0f) }
    val dismissThresholdPx = remember(density) { with(density) { 96.dp.toPx() } }
    val latestOnDismiss by rememberUpdatedState(onDismiss)

    BackHandler(enabled = overlayActive) {
        latestOnDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.50f * sheetAlpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (overlayActive) latestOnDismiss() },
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .statusBarsPadding()
                .graphicsLayer {
                    val hiddenTranslation = (1f - progress).coerceAtLeast(0f) *
                        (size.height.takeIf { it > 0f } ?: 1200f)
                    val dragY = if (isDragging) liveDragY else dragOffsetY.value
                    translationY = hiddenTranslation + dragY
                    alpha = sheetAlpha
                }
                .frostedPopupSurface(shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .navigationBarsPadding(),
        ) {
            // Top handle bar is the sole drag-to-dismiss target so nested lists never jump.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val velocityTracker = VelocityTracker()
                            var totalDrag = 0f
                            isDragging = true
                            liveDragY = dragOffsetY.value

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (!change.pressed) {
                                    break
                                }
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                val dy = change.position.y - change.previousPosition.y
                                totalDrag = (totalDrag + dy).coerceAtLeast(0f)
                                liveDragY = totalDrag
                            }

                            isDragging = false
                            val vy = velocityTracker.calculateVelocity().y
                            if (totalDrag > dismissThresholdPx || vy > 750f) {
                                latestOnDismiss()
                            } else {
                                scope.launch {
                                    dragOffsetY.snapTo(totalDrag)
                                    dragOffsetY.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = 460f,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    .padding(top = 10.dp, bottom = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colors.textSecondary.copy(alpha = 0.36f)),
                )
            }

            content()
        }
    }
}
