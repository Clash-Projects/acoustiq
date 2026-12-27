package com.clashprojects.acoustiq.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clashprojects.acoustiq.NativeAudioEngine
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.playback.ActiveAudioOutput
import com.clashprojects.acoustiq.playback.RepeatMode
import com.clashprojects.acoustiq.ui.chrome.TactileScrubber
import com.clashprojects.acoustiq.ui.chrome.formatTimeMmSs
import com.clashprojects.acoustiq.ui.chrome.playerGlassSurface
import com.clashprojects.acoustiq.ui.components.rememberLyricClock
import com.clashprojects.acoustiq.ui.theme.AcoustiQIcons
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.GlassMode
import java.util.Locale
import kotlinx.coroutines.flow.StateFlow

private val SpotHighlightDark = Color(0xFFFFC266)
private val SpotHighlightLight = Color(0xFFA66000)

/** Zero-shift spotlight wrapper: draw-layer outline, focus lift, and drag-on-release reorder. */
@Composable
internal fun PlayerEditableZone(
    zone: PlayerZone,
    isEditing: Boolean,
    selectedZone: PlayerZone?,
    movable: Boolean = false,
    fullWidthOutline: Boolean = false,
    onSelect: (PlayerZone) -> Unit,
    onZoneLayoutMeasured: ((LayoutCoordinates) -> Unit)? = null,
    onDragStart: ((PlayerZone) -> Unit)? = null,
    onDragOffset: ((PlayerZone, Float, Float) -> Unit)? = null,
    onDragEnd: ((PlayerZone, Float, Float) -> Unit)? = null,
    onDragCancel: ((PlayerZone) -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val isSelected = isEditing && selectedZone == zone
    val hasSelection = isEditing && selectedZone != null
    val isLight = LocalPlayerIsLightBg.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val ringColor = if (isLight) SpotHighlightLight else SpotHighlightDark
    var isDragging by remember { mutableStateOf(false) }
    val dragOffsetX = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }
    var dragAccumX by remember { mutableFloatStateOf(0f) }
    var dragAccumY by remember { mutableFloatStateOf(0f) }
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragOffset by rememberUpdatedState(onDragOffset)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val latestOnDragCancel by rememberUpdatedState(onDragCancel)

    val zoneAlphaState = animateFloatAsState(
        targetValue = if (!isEditing || !hasSelection || isSelected) 1f else 0.52f,
        animationSpec = tween(durationMillis = 160),
        label = "spotAlpha",
    )
    val zoneScaleState = animateFloatAsState(
        targetValue = when {
            isDragging -> if (fullWidthOutline) 1.02f else 1.04f
            isSelected && !fullWidthOutline -> 1.02f
            else -> 1.0f
        },
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
        label = "spotScale",
    )
    val ringAlphaState = animateFloatAsState(
        targetValue = if (isSelected || isDragging) 0.90f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "spotRingAlpha",
    )

    Box(
        modifier = modifier
            .then(if (isDragging) Modifier.zIndex(12f) else if (isSelected) Modifier.zIndex(4f) else Modifier)
            // Measure before graphicsLayer so parent gets un-dragged, un-scaled layout coordinates.
            .then(
                if (onZoneLayoutMeasured != null) {
                    Modifier.onGloballyPositioned { coords ->
                        onZoneLayoutMeasured(coords)
                    }
                } else {
                    Modifier
                },
            )
            .graphicsLayer {
                alpha = zoneAlphaState.value
                translationX = dragOffsetX.value
                translationY = dragOffsetY.value
                val s = zoneScaleState.value
                scaleX = s
                scaleY = s
            }
            .drawWithContent {
                drawContent()
                val rAlpha = ringAlphaState.value
                if (rAlpha > 0.01f) {
                    val padX = if (fullWidthOutline) 0.dp.toPx() else 4.dp.toPx()
                    val padY = if (fullWidthOutline) 2.dp.toPx() else 2.dp.toPx()
                    val radius = 12.dp.toPx()
                    drawRoundRect(
                        color = ringColor.copy(alpha = rAlpha),
                        topLeft = Offset(-padX, -padY),
                        size = Size(size.width + padX * 2f, size.height + padY * 2f),
                        cornerRadius = CornerRadius(radius, radius),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }
            },
    ) {
        content()

        // Intercept taps & long-press vertical drags above live controls while customizing.
        // Order only updates once on release so items never snap mid-drag.
        if (isEditing) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .zIndex(1f)
                    .pointerInput(zone, selectedZone, movable) {
                        if (selectedZone == null && movable) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    isDragging = true
                                    dragAccumX = 0f
                                    dragAccumY = 0f
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    latestOnDragStart?.invoke(zone)
                                },
                                onDragCancel = {
                                    isDragging = false
                                    dragAccumX = 0f
                                    dragAccumY = 0f
                                    latestOnDragCancel?.invoke(zone)
                                    scope.launch { dragOffsetX.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 420f)) }
                                    scope.launch { dragOffsetY.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 420f)) }
                                },
                                onDragEnd = {
                                    val finalDx = dragAccumX
                                    val finalDy = dragAccumY
                                    isDragging = false
                                    dragAccumX = 0f
                                    dragAccumY = 0f
                                    latestOnDragEnd?.invoke(zone, finalDx, finalDy)
                                    scope.launch { dragOffsetX.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 420f)) }
                                    scope.launch { dragOffsetY.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 420f)) }
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragAccumX += dragAmount.x
                                    dragAccumY += dragAmount.y
                                    scope.launch { dragOffsetX.snapTo(dragAccumX) }
                                    scope.launch { dragOffsetY.snapTo(dragAccumY) }
                                    latestOnDragOffset?.invoke(zone, dragAccumX, dragAccumY)
                                },
                            )
                        }
                    }
                    .pointerInput(zone) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val up = waitForUpOrCancellation(pass = PointerEventPass.Initial)
                            if (up != null && !isDragging) {
                                up.consume()
                                latestOnSelect(zone)
                            }
                        }
                    },
            )
        }
    }
}

@Composable
internal fun QualityBadgeView(
    badge: PlayerQualityBadge,
    track: AudioTrack,
    isBitPerfect: Boolean,
    style: PlayerBadgeStyle,
    glassMode: GlassMode,
    inlineCompact: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLight = LocalPlayerIsLightBg.current
    val warningColor = Color(0xFFFFB74D)
    val contentColor = when {
        badge.warningTint -> warningColor
        isLight -> Color(0xFF0F141C)
        else -> Color.White
    }
    val subColor = if (badge.warningTint) warningColor else OverArtSecondary

    val shortSpec = remember(track.id, track.format, track.sampleRate, track.bitDepth, track.bitrateKbps) {
        val rateStr = if (track.sampleRate > 0) {
            val khz = track.sampleRate / 1000.0
            if (khz % 1.0 == 0.0) "${khz.toInt()}" else String.format(Locale.US, "%.1f", khz)
        } else {
            null
        }
        when {
            track.format.isLossless && track.bitDepth > 0 && rateStr != null -> "${track.format.label} · ${track.bitDepth}/$rateStr"
            track.format.isLossless && rateStr != null -> "${track.format.label} · $rateStr kHz"
            track.bitrateKbps > 0 -> "${track.format.label} · ${track.bitrateKbps}k"
            else -> track.format.label
        }
    }
    val rateOnly = remember(track.id, track.sampleRate) {
        if (track.sampleRate > 0) {
            val khz = track.sampleRate / 1000.0
            if (khz % 1.0 == 0.0) "${khz.toInt()} kHz" else String.format(Locale.US, "%.1f kHz", khz)
        } else {
            track.format.label
        }
    }
    val fontSize = if (inlineCompact) 10.sp else 11.sp

    when (style) {
        PlayerBadgeStyle.PLAIN_TEXT -> {
            Text(
                text = badge.label,
                style = AcoustiQTypography.MonoBadge.copy(fontSize = fontSize),
                color = subColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = modifier.clickable(onClick = onClick),
            )
        }

        PlayerBadgeStyle.MINIMAL_DOT -> {
            Row(
                modifier = modifier.clickable(onClick = onClick),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isBitPerfect) Color(0xFF00E676) else if (badge.warningTint) warningColor else OverArtMuted),
                )
                Text(
                    text = rateOnly,
                    style = AcoustiQTypography.MonoBadge.copy(fontSize = fontSize),
                    color = subColor,
                    maxLines = 1,
                )
            }
        }

        PlayerBadgeStyle.SPEC_PILL, PlayerBadgeStyle.COMPACT_PILL -> {
            // Default SPEC_PILL restores the legacy rounded rectangle with its quality glyph.
            val isClassic = style == PlayerBadgeStyle.SPEC_PILL
            val shape = if (isClassic) RoundedCornerShape(8.dp) else CircleShape
            val text = if (style == PlayerBadgeStyle.COMPACT_PILL) shortSpec else badge.label
            Row(
                modifier = modifier
                    .playerGlassSurface(
                        shape = shape,
                        glassMode = glassMode,
                        tintColor = if (isLight) Color(0xFF0F141C).copy(alpha = 0.06f) else Color.White.copy(alpha = 0.12f),
                        flatColor = if (isLight) Color(0xFF0F141C).copy(alpha = 0.07f) else Color(0xFF17181C).copy(alpha = 0.74f),
                        borderColor = if (badge.warningTint) {
                            warningColor.copy(alpha = 0.55f)
                        } else if (isLight) {
                            Color(0xFF0F141C).copy(alpha = 0.14f)
                        } else {
                            Color.White.copy(alpha = 0.18f)
                        },
                    )
                    .clip(shape)
                    .clickable(onClick = onClick)
                    .padding(horizontal = if (inlineCompact) 8.dp else 11.dp, vertical = if (inlineCompact) 3.dp else 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isClassic) 7.dp else 6.dp),
            ) {
                if (isClassic && isBitPerfect) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF00E676)),
                    )
                }
                if (isClassic) {
                    Icon(
                        imageVector = badge.glyph,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(if (inlineCompact) 14.dp else 18.dp),
                    )
                }
                Text(
                    text = text,
                    style = AcoustiQTypography.PlayerSpec.copy(fontSize = fontSize),
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun CustomSeekbarRow(
    snapshotFlow: StateFlow<NativeAudioEngine.PlaybackSnapshot>,
    pendingRestoreFlow: StateFlow<Long>,
    fallbackDurationMs: Long,
    seekbarStyle: PlayerSeekbarStyle,
    enabled: Boolean = true,
    onSeek: (Long) -> Unit,
) {
    val snapshot by snapshotFlow.collectAsStateWithLifecycle()
    val scrubberClock = rememberLyricClock(
        trackKey = "scrubber_custom",
        snapshotFlow = snapshotFlow,
        pendingRestorePositionMs = pendingRestoreFlow,
        lyricsOffsetMs = 0L,
        active = true,
    )
    val durationMs = snapshot.durationMs.takeIf { it > 0L } ?: fallbackDurationMs
    val idleHeight = when (seekbarStyle) {
        PlayerSeekbarStyle.SLIM -> 3.dp
        PlayerSeekbarStyle.TICK -> 4.dp
        PlayerSeekbarStyle.THICK -> 8.dp
    }
    val activeHeight = when (seekbarStyle) {
        PlayerSeekbarStyle.THICK -> 12.dp
        else -> 8.dp
    }
    TactileScrubber(
        durationMs = durationMs,
        onSeek = onSeek,
        positionProvider = { scrubberClock.longValue },
        showTimestamps = false,
        showThumb = seekbarStyle == PlayerSeekbarStyle.TICK,
        enabled = enabled,
        trackAreaHeight = 22.dp,
        idleTrackHeight = idleHeight,
        activeTrackHeight = activeHeight,
        activeTrackColor = OverArtPrimary,
        inactiveTrackColor = OverArtTrackInactive,
        thumbColor = OverArtPrimary,
    )
}

@Composable
internal fun CustomTimestampsRow(
    snapshotFlow: StateFlow<NativeAudioEngine.PlaybackSnapshot>,
    pendingRestoreFlow: StateFlow<Long>,
    fallbackDurationMs: Long,
    timeMode: PlayerTimeMode,
    modifier: Modifier = Modifier,
) {
    if (timeMode == PlayerTimeMode.HIDDEN) return
    val snapshot by snapshotFlow.collectAsStateWithLifecycle()
    val clock = rememberLyricClock(
        trackKey = "timestamps_custom",
        snapshotFlow = snapshotFlow,
        pendingRestorePositionMs = pendingRestoreFlow,
        lyricsOffsetMs = 0L,
        active = true,
    )
    val durationMs = snapshot.durationMs.takeIf { it > 0L } ?: fallbackDurationMs
    val posSecMs = (clock.longValue / 1000L).coerceAtLeast(0L) * 1000L
    val rightText = if (durationMs <= 0L) {
        "--:--"
    } else if (timeMode == PlayerTimeMode.REMAINING) {
        "-${formatTimeMmSs((durationMs - posSecMs).coerceAtLeast(0L))}"
    } else {
        formatTimeMmSs(durationMs)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = formatTimeMmSs(posSecMs),
            style = AcoustiQTypography.PlayerTimer,
            color = OverArtSecondary,
            maxLines = 1,
        )
        Text(
            text = rightText,
            style = AcoustiQTypography.PlayerTimer,
            color = OverArtSecondary,
            maxLines = 1,
        )
    }
}

@Composable
internal fun CustomTransportRow(
    isPlaying: Boolean,
    playStyle: PlayerPlayStyle,
    transportLayout: PlayerTransportLayout,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    glassMode: GlassMode,
    enabled: Boolean,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onSkipBack10: () -> Unit,
    onSkipForward10: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
) {
    val gap = if (transportLayout == PlayerTransportLayout.THREE) 26.dp else 14.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (transportLayout == PlayerTransportLayout.FIVE) {
            SmallTransportIcon(
                icon = AcoustiQIcons.Shuffle,
                label = "Shuffle",
                tint = if (shuffleEnabled) OverArtPrimary else OverArtMuted,
                enabled = enabled,
                onClick = onToggleShuffle,
            )
        } else if (transportLayout == PlayerTransportLayout.SKIP_10) {
            SmallTransportIcon(
                icon = Icons.Rounded.Replay10,
                label = "Back 10 seconds",
                tint = OverArtSecondary,
                enabled = enabled,
                onClick = onSkipBack10,
            )
        }

        SkipButton(AcoustiQIcons.SkipPrevious, "Previous", onPrevious, buttonSize = 50.dp, iconSize = 32.dp, enabled = enabled)

        PlayPauseButton(
            isPlaying = isPlaying,
            onClick = onTogglePlayPause,
            width = if (playStyle == PlayerPlayStyle.BOX) 80.dp else 64.dp,
            height = if (playStyle == PlayerPlayStyle.BOX) 56.dp else 60.dp,
            iconSize = when (playStyle) {
                PlayerPlayStyle.FILLED, PlayerPlayStyle.OUTLINE -> 40.dp
                else -> 32.dp
            },
            playStyle = playStyle,
            glassMode = glassMode,
            enabled = enabled,
        )

        SkipButton(AcoustiQIcons.SkipNext, "Next", onNext, buttonSize = 50.dp, iconSize = 32.dp, enabled = enabled)

        if (transportLayout == PlayerTransportLayout.FIVE) {
            val repeatActive = repeatMode != RepeatMode.OFF
            SmallTransportIcon(
                icon = if (repeatMode == RepeatMode.ONE) AcoustiQIcons.RepeatOne else AcoustiQIcons.Repeat,
                label = "Repeat",
                tint = if (repeatActive) OverArtPrimary else OverArtMuted,
                enabled = enabled,
                onClick = onCycleRepeat,
            )
        } else if (transportLayout == PlayerTransportLayout.SKIP_10) {
            SmallTransportIcon(
                icon = Icons.Rounded.Forward10,
                label = "Forward 10 seconds",
                tint = OverArtSecondary,
                enabled = enabled,
                onClick = onSkipForward10,
            )
        }
    }
}

@Composable
private fun SmallTransportIcon(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
    }
}

@Composable
internal fun CustomBottomBar(
    style: PlayerBottomBarStyle,
    activeOutput: ActiveAudioOutput,
    outputCaption: String,
    showOutputLabel: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    glassMode: GlassMode,
    enabled: Boolean,
    onToggleShuffle: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenQueueSheet: () -> Unit,
    onCycleRepeat: () -> Unit,
) {
    if (style == PlayerBottomBarStyle.HIDDEN) return

    if (style == PlayerBottomBarStyle.CONNECTED) {
        BalancedPlayerFooter(
            activeOutput = activeOutput,
            outputCaption = outputCaption,
            shuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode,
            glassMode = glassMode,
            showCaption = showOutputLabel,
            onToggleShuffle = onToggleShuffle,
            onOpenAudioOutput = onOpenAudioOutput,
            onOpenQueueSheet = onOpenQueueSheet,
            onCycleRepeat = onCycleRepeat,
        )
        return
    }

    val isLight = LocalPlayerIsLightBg.current
    val outputIcon = remember(activeOutput.route, activeOutput.label) { outputIconFor(activeOutput) }
    val repeatActive = repeatMode != RepeatMode.OFF
    val repeatIcon = if (repeatMode == RepeatMode.ONE) AcoustiQIcons.RepeatOne else AcoustiQIcons.Repeat
    val pillTint = if (isLight) Color(0xFF0F141C).copy(alpha = 0.06f) else Color.White.copy(alpha = 0.11f)
    val flatFill = if (isLight) Color(0xFF0F141C).copy(alpha = 0.07f) else Color(0xFF17181C).copy(alpha = 0.72f)
    val borderColor = if (isLight) Color(0xFF0F141C).copy(alpha = 0.12f) else Color.White.copy(alpha = 0.13f)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (style == PlayerBottomBarStyle.BARE) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SmallTransportIcon(
                    icon = AcoustiQIcons.Shuffle,
                    label = "Shuffle",
                    tint = if (shuffleEnabled) OverArtPrimary else OverArtMuted,
                    enabled = enabled,
                    onClick = onToggleShuffle,
                )
                SmallTransportIcon(
                    icon = outputIcon,
                    label = "Audio Output: $outputCaption",
                    tint = OverArtSecondary,
                    enabled = enabled,
                    onClick = onOpenAudioOutput,
                )
                SmallTransportIcon(
                    icon = AcoustiQIcons.Queue,
                    label = "Queue",
                    tint = OverArtSecondary,
                    enabled = enabled,
                    onClick = onOpenQueueSheet,
                )
                SmallTransportIcon(
                    icon = repeatIcon,
                    label = "Repeat",
                    tint = if (repeatActive) OverArtPrimary else OverArtMuted,
                    enabled = enabled,
                    onClick = onCycleRepeat,
                )
            }
        } else {
            // Default calm FLOATING_PILL layout
            val shuffleTint by animateColorAsState(
                targetValue = if (shuffleEnabled) {
                    if (isLight) Color(0xFF0F141C).copy(alpha = 0.15f) else Color.White.copy(alpha = 0.22f)
                } else {
                    pillTint
                },
                label = "pillShuffleBg",
            )
            val repeatTint by animateColorAsState(
                targetValue = if (repeatActive) {
                    if (isLight) Color(0xFF0F141C).copy(alpha = 0.15f) else Color.White.copy(alpha = 0.22f)
                } else {
                    pillTint
                },
                label = "pillRepeatBg",
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerGlassCircleButton(
                    onClick = onToggleShuffle,
                    glassMode = glassMode,
                    enabled = enabled,
                    tintColor = shuffleTint,
                    flatColor = flatFill,
                    borderColor = borderColor,
                ) {
                    Icon(
                        imageVector = AcoustiQIcons.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (shuffleEnabled) OverArtPrimary else OverArtSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }

                Row(
                    modifier = Modifier
                        .height(40.dp)
                        .playerGlassSurface(
                            shape = CircleShape,
                            glassMode = glassMode,
                            tintColor = pillTint,
                            flatColor = flatFill,
                            borderColor = borderColor,
                        )
                        .clip(CircleShape)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 48.dp, height = 40.dp)
                            .clickable(enabled = enabled, onClick = onOpenAudioOutput),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = outputIcon,
                            contentDescription = "Audio Output: $outputCaption",
                            tint = OverArtPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(0.75.dp)
                            .height(18.dp)
                            .background(borderColor),
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 48.dp, height = 40.dp)
                            .clickable(enabled = enabled, onClick = onOpenQueueSheet),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = AcoustiQIcons.Queue,
                            contentDescription = "Open Queue",
                            tint = OverArtPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }

                PlayerGlassCircleButton(
                    onClick = onCycleRepeat,
                    glassMode = glassMode,
                    enabled = enabled,
                    tintColor = repeatTint,
                    flatColor = flatFill,
                    borderColor = borderColor,
                ) {
                    Icon(
                        imageVector = repeatIcon,
                        contentDescription = "Repeat",
                        tint = if (repeatActive) OverArtPrimary else OverArtSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }

        if (showOutputLabel) {
            Text(
                text = outputCaption,
                style = AcoustiQTypography.PlayerSpec,
                color = OverArtMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

internal fun quickActionIcon(
    action: PlayerQuickAction,
    isLiked: Boolean,
    activeOutput: ActiveAudioOutput,
    repeatMode: RepeatMode,
): ImageVector? = when (action) {
    PlayerQuickAction.HEART -> if (isLiked) AcoustiQIcons.HeartFilled else AcoustiQIcons.HeartOutline
    PlayerQuickAction.LYRICS -> AcoustiQIcons.Quote
    PlayerQuickAction.QUEUE -> AcoustiQIcons.Queue
    PlayerQuickAction.OUTPUT -> outputIconFor(activeOutput)
    PlayerQuickAction.SIGNAL -> Icons.Rounded.GraphicEq
    PlayerQuickAction.SLEEP -> Icons.Rounded.Bedtime
    PlayerQuickAction.SHUFFLE -> AcoustiQIcons.Shuffle
    PlayerQuickAction.REPEAT -> if (repeatMode == RepeatMode.ONE) AcoustiQIcons.RepeatOne else AcoustiQIcons.Repeat
    PlayerQuickAction.NONE -> null
}
