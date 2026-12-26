package com.clashprojects.acoustiq.ui.chrome

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import java.util.Locale

/**
 * Custom Canvas tactile playback scrubber:
 * expands smoothly (`5dp -> 10dp`) during active touch dragging with tabular timestamps.
 */
@Composable
fun TactileScrubber(
    positionMs: Long = 0L,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    positionProvider: (() -> Long)? = null,
    showTimestamps: Boolean = true,
    showThumb: Boolean = true,
    enabled: Boolean = true,
    trackAreaHeight: Dp = 34.dp,
    idleTrackHeight: Dp = 5.dp,
    activeTrackHeight: Dp = 10.dp,
    activeTrackColor: Color? = null,
    inactiveTrackColor: Color? = null,
    thumbColor: Color? = null,
    timestampColor: Color? = null,
    timestampStyle: TextStyle = AcoustiQTypography.MonoTelemetry,
) {
    val colors = LocalAcoustiQColors.current
    val haptic = LocalHapticFeedback.current
    val resolvedActiveTrack = activeTrackColor ?: colors.accent
    val resolvedInactiveTrack = inactiveTrackColor ?: colors.surfaceElevated
    val resolvedThumb = thumbColor ?: colors.textPrimary
    val resolvedTimestamp = timestampColor ?: colors.textSecondary

    val safeDuration = durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val shownSecondMs by remember(positionProvider, positionMs, safeDuration, durationMs) {
        derivedStateOf {
            val ms = if (isDragging) {
                (dragFraction * safeDuration).toLong()
            } else {
                positionProvider?.invoke() ?: positionMs
            }
            (ms / 1000L).coerceAtLeast(0L) * 1000L
        }
    }

    val animatedHeight by animateDpAsState(
        targetValue = if (isDragging) activeTrackHeight else idleTrackHeight,
        animationSpec = tween(durationMillis = 120),
        label = "scrubberHeight",
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackAreaHeight)
                .then(
                    if (enabled && durationMs > 0L) {
                        Modifier.pointerInput(durationMs) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                val w = size.width.toFloat()
                                if (w <= 0f) return@awaitEachGesture

                                isDragging = true
                                dragFraction = (down.position.x / w).coerceIn(0f, 1f)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                                val pointerId = down.id
                                drag(pointerId) { change ->
                                    change.consume()
                                    dragFraction = (change.position.x / w).coerceIn(0f, 1f)
                                }

                                onSeek((dragFraction * durationMs).toLong().coerceIn(0L, durationMs))
                                isDragging = false
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(trackAreaHeight)) {
                val trackH = animatedHeight.toPx()
                val cy = size.height / 2f
                val trackTop = cy - (trackH / 2f)
                val corner = CornerRadius(trackH / 2f, trackH / 2f)

                drawRoundRect(
                    color = resolvedInactiveTrack,
                    topLeft = Offset(0f, trackTop),
                    size = Size(size.width, trackH),
                    cornerRadius = corner,
                )

                val liveFraction = if (isDragging) {
                    dragFraction
                } else if (durationMs > 0L) {
                    val livePos = positionProvider?.invoke() ?: positionMs
                    (livePos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }

                val activeWidth = (size.width * liveFraction).coerceIn(0f, size.width)
                if (activeWidth > 0f) {
                    drawRoundRect(
                        color = resolvedActiveTrack,
                        topLeft = Offset(0f, trackTop),
                        size = Size(activeWidth, trackH),
                        cornerRadius = corner,
                    )
                }

                if (showThumb || isDragging) {
                    val thumbWidth = if (isDragging) 6.dp.toPx() else 4.dp.toPx()
                    val thumbHeight = if (isDragging) 20.dp.toPx() else 13.dp.toPx()
                    val thumbX = (activeWidth - thumbWidth / 2f).coerceIn(0f, size.width - thumbWidth)
                    drawRoundRect(
                        color = resolvedThumb,
                        topLeft = Offset(thumbX, cy - thumbHeight / 2f),
                        size = Size(thumbWidth, thumbHeight),
                        cornerRadius = CornerRadius(thumbWidth / 2f, thumbWidth / 2f),
                    )
                }
            }
        }

        if (showTimestamps) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatTimeMmSs(shownSecondMs),
                    style = timestampStyle,
                    color = if (isDragging) resolvedActiveTrack else resolvedTimestamp,
                )
                Text(
                    text = if (durationMs > 0L) formatTimeMmSs(durationMs) else "--:--",
                    style = timestampStyle,
                    color = resolvedTimestamp,
                )
            }
        }
    }
}

/** "3:24", or "1:02:09" from an hour up. */
fun formatTimeMmSs(ms: Long): String {
    val totalSec = ms.coerceAtLeast(0L) / 1000L
    val hours = totalSec / 3600L
    val min = totalSec / 60L % 60L
    val sec = totalSec % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, min, sec)
    } else {
        String.format(Locale.US, "%d:%02d", min, sec)
    }
}

/** Length of a list in words, such as "58 min" or "3 hr 12 min". */
fun formatTotalTime(ms: Long): String {
    val minutes = (ms.coerceAtLeast(0L) + 30_000L) / 60_000L
    val hours = minutes / 60L
    return when {
        ms in 1L until 30_000L -> "Under 1 min"
        hours == 0L -> "$minutes min"
        minutes % 60L == 0L -> "$hours hr"
        else -> "$hours hr ${minutes % 60L} min"
    }
}
