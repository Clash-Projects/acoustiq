package com.clashprojects.acoustiq.ui.chrome

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastFirstOrNull
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.playback.SignalPathVerdict
import com.clashprojects.acoustiq.ui.components.TrackArtworkLoader
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Slim 56dp full-capsule Mini-Player supporting both Expanded stacked mode and Inline compact
 * mode inside the scroll-folded dock row:
 * - Horizontal swipe: skip previous / next
 * - Swipe down: rubber-band dismiss & stop playback session cleanly
 * - Play/Pause button integrates a circular track progress halo around the transport icon.
 */
@Composable
fun AcoustiQMiniPlayer(
    controller: PlaybackController,
    isCompactInline: Boolean = false,
    glassMode: GlassMode = LocalGlassMode.current,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val imageLoader = remember(context) { TrackArtworkLoader.get(context) }

    val track by controller.currentTrack.collectAsStateWithLifecycle()
    val isPlaying by remember(controller) {
        controller.snapshot.map { it.isPlaying }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    val signalPath by controller.signalPath.collectAsStateWithLifecycle()
    val activeOutput by controller.activeOutput.collectAsStateWithLifecycle()

    val current = track ?: return

    val subtitleText = current.artist

    var dismissDragPx by remember(current.id) { mutableFloatStateOf(0f) }
    var isDismissing by remember(current.id) { mutableStateOf(false) }
    val dismissExitProgress = remember(current.id) { Animatable(0f) }
    val animatedDismissY by animateFloatAsState(
        targetValue = dismissDragPx,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
        label = "miniDismissY",
    )
    val dismissThresholdPx = with(density) { if (isCompactInline) 22.dp.toPx() else 32.dp.toPx() }
    val flickMinDistancePx = with(density) { 10.dp.toPx() }
    val flickVelocityThresholdPx = with(density) { 450.dp.toPx() }
    val dismissExitTravelPx = with(density) { 80.dp.toPx() }
    val skipThresholdPx = with(density) { if (isCompactInline) 42.dp.toPx() else 52.dp.toPx() }
    val dragFade = (1f - (animatedDismissY / (dismissThresholdPx * 2.4f))).coerceIn(0.45f, 1f)
    val exitFraction = dismissExitProgress.value

    // Outer static container captures gestures (`PointerEventPass.Initial`) so vertical
    // translation on the inner surface never feeds back into pointer coordinates.
    Box(
        modifier = modifier
            .then(
                if (isCompactInline) {
                    Modifier.fillMaxWidth()
                } else {
                    Modifier
                        .widthIn(max = BottomChromeMetrics.MAX_CHROME_WIDTH)
                        .fillMaxWidth()
                },
            )
            .height(BottomChromeMetrics.MINI_PLAYER_HEIGHT)
            .pointerInput(current.id, isDismissing, isCompactInline) {
                if (isDismissing) return@pointerInput
                val velocityTracker = VelocityTracker()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    velocityTracker.resetTracking()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    var lockedVertical = false
                    var lockedDirectionDown = false
                    var axisLocked = false
                    var accumX = 0f
                    var accumY = 0f
                    var lastPos = down.position
                    var cancelled = false

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.fastFirstOrNull { it.id == down.id }
                        if (change == null) {
                            cancelled = true
                            break
                        }
                        if (change.changedToUpIgnoreConsumed()) {
                            if (axisLocked) change.consume()
                            break
                        }
                        if (!change.pressed) {
                            cancelled = true
                            break
                        }

                        velocityTracker.addPosition(change.uptimeMillis, change.position)

                        if (!axisLocked) {
                            val moved = change.position - down.position
                            if (moved.getDistance() < viewConfiguration.touchSlop * 0.75f) {
                                lastPos = change.position
                                continue
                            }
                            if (abs(moved.y) > abs(moved.x) * 1.1f) {
                                lockedVertical = true
                                lockedDirectionDown = moved.y > 0f
                                axisLocked = true
                                change.consume()
                            } else if (abs(moved.x) >= abs(moved.y)) {
                                lockedVertical = false
                                axisLocked = true
                                change.consume()
                            } else {
                                return@awaitEachGesture
                            }
                        } else {
                            change.consume()
                        }

                        val delta = change.position - lastPos
                        lastPos = change.position
                        if (lockedVertical) {
                            if (lockedDirectionDown) {
                                accumY = (accumY + delta.y).coerceAtLeast(0f)
                                dismissDragPx = accumY * 0.82f
                            } else {
                                accumY += delta.y
                            }
                        } else {
                            accumX += delta.x
                        }
                    }

                    if (!axisLocked) return@awaitEachGesture

                    if (lockedVertical && !lockedDirectionDown) {
                        if (!cancelled && accumY <= -dismissThresholdPx) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenNowPlaying()
                        }
                        dismissDragPx = 0f
                    } else if (lockedVertical) {
                        val velocityY = velocityTracker.calculateVelocity().y
                        val shouldDismiss = !cancelled && (
                            dismissDragPx >= dismissThresholdPx ||
                                (dismissDragPx >= flickMinDistancePx && velocityY >= flickVelocityThresholdPx)
                            )
                        if (shouldDismiss) {
                            isDismissing = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            controller.pausePlayback(fromUser = true)
                            scope.launch {
                                dismissExitProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = 175, easing = FastOutLinearInEasing),
                                )
                                controller.clearSession()
                            }
                        } else {
                            dismissDragPx = 0f
                        }
                    } else if (!cancelled) {
                        if (accumX <= -skipThresholdPx) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            controller.skipNext(userSkipped = true)
                        } else if (accumX >= skipThresholdPx) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            controller.skipPrevious()
                        }
                    }
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = animatedDismissY + exitFraction * dismissExitTravelPx
                    val scale = 1f - exitFraction * 0.10f
                    scaleX = scale
                    scaleY = scale
                    alpha = dragFade * (1f - exitFraction)
                }
                .chromeSurface(shape = CircleShape, glassMode = glassMode)
                .clip(CircleShape)
                .clickable(enabled = !isDismissing, onClickLabel = "Open player", onClick = onOpenNowPlaying)
                .semantics { contentDescription = "Now Playing, ${current.title} by ${current.artist}" }
                .padding(start = 10.dp, end = if (isCompactInline) 6.dp else 8.dp),
            contentAlignment = Alignment.Center,
        ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceElevated),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
                AsyncImage(
                    model = current.toArtworkModel(),
                    imageLoader = imageLoader,
                    contentDescription = current.album,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = current.title,
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitleText,
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (!isCompactInline) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.skipPrevious()
                    },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isDismissing) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.togglePlayPause()
                    },
                contentAlignment = Alignment.Center,
            ) {
                MiniPlayerProgressRing(
                    controller = controller,
                    fallbackDurationMs = current.durationMs,
                    accentColor = colors.accent,
                    trackColor = colors.hairline,
                )
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }

            if (!isCompactInline) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.skipNext(userSkipped = true)
                    },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
        }
    }
}

/**
 * Isolated leaf progress ring so 100ms playback position updates only invalidate
 * this 32dp Canvas instead of recomposing the surrounding glass Mini-Player.
 */
@Composable
private fun MiniPlayerProgressRing(
    controller: PlaybackController,
    fallbackDurationMs: Long,
    accentColor: androidx.compose.ui.graphics.Color,
    trackColor: androidx.compose.ui.graphics.Color,
) {
    val snap by controller.snapshot.collectAsStateWithLifecycle()
    val pendingPosMs by controller.pendingRestorePositionMs.collectAsStateWithLifecycle()
    val posMs = if (snap.isPlaying || snap.isPaused) snap.positionMs else pendingPosMs
    val durMs = snap.durationMs.takeIf { it > 0L } ?: fallbackDurationMs
    val progress = if (durMs > 0L) (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) else 0f

    Canvas(modifier = Modifier.size(32.dp)) {
        val stroke = 2.dp.toPx()
        drawCircle(
            color = trackColor,
            style = Stroke(width = stroke),
        )
        if (progress > 0f) {
            drawArc(
                color = accentColor,
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}
