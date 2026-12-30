package com.clashprojects.acoustiq.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clashprojects.acoustiq.online.MediaOverrideStore
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.playback.ActiveAudioOutput
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.playback.RepeatMode
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.GlassMode

/**
 * Edge-to-edge artwork backdrop using an alpha mask so the cover dissolves seamlessly into any
 * player background (Artwork mesh glow, Black, or White) with zero hard band or seam.
 */
@Composable
internal fun FullBleedArtworkBackdrop(
    track: AudioTrack,
    imageLoader: ImageLoader,
    isLightBg: Boolean,
    fadeStyle: PlayerFullBleedFade = PlayerFullBleedFade.SOFT_DARK,
    fadeStrength: Float = 0.55f,
    tintColor: Color = Color.Black,
    artScaleProvider: () -> Float = { 1f },
    imageTranslationYProvider: () -> Float = { 0f },
    alphaProvider: () -> Float = { 1f },
    modifier: Modifier = Modifier,
) {
    val coverRevs by MediaOverrideStore.coverRevisions.collectAsStateWithLifecycle()
    val coverRev = coverRevs[track.id] ?: 0
    val artworkModel = remember(track.id, track.filePath, track.artworkUri, coverRev) {
        track.toArtworkModel().copy(revision = coverRev)
    }
    var artState by remember(track.id, coverRev) { mutableStateOf<Boolean?>(null) }
    val fallbackAlpha = animateFloatAsState(
        targetValue = if (artState == false) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "fullBleedFallbackAlpha",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = alphaProvider() },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxSize(0.70f)
                .align(Alignment.TopCenter)
                .clipToBounds()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Black,
                            0.50f to Color.Black,
                            0.78f to Color.Black.copy(alpha = 0.48f),
                            1.0f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            if (fallbackAlpha.value > 0.01f) {
                // Calm full-bleed disc stage when a song has no embedded cover art.
                val stageTint = if (isLightBg) Color(0xFF0F141C).copy(alpha = 0.07f) else Color.White.copy(alpha = 0.06f)
                val discTint = if (isLightBg) Color(0xFF0F141C).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.26f)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(stageTint)
                        .graphicsLayer { alpha = fallbackAlpha.value },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Album,
                        contentDescription = null,
                        tint = discTint,
                        modifier = Modifier
                            .size(116.dp)
                            .graphicsLayer {
                                val s = artScaleProvider() * 0.96f
                                scaleX = s
                                scaleY = s
                                translationY = imageTranslationYProvider()
                            },
                    )
                }
            }
            AsyncImage(
                model = artworkModel,
                imageLoader = imageLoader,
                contentDescription = track.album,
                contentScale = ContentScale.Crop,
                onSuccess = { artState = true },
                onError = { artState = false },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = artScaleProvider()
                        scaleX = s
                        scaleY = s
                        translationY = imageTranslationYProvider()
                    },
            )
        }
        // Continuous full-height scrim so header icons and bottom controls stay crisp over bright covers.
        val strength = fadeStrength.coerceIn(0.15f, 1.0f)
        val (topScrim, midScrim, bottomScrim, midStop) = when (fadeStyle) {
            PlayerFullBleedFade.NONE -> Quad(Color.Transparent, Color.Transparent, Color.Transparent, 0.52f)
            PlayerFullBleedFade.SOFT_DARK -> {
                val base = (strength / 0.55f).coerceIn(0.25f, 1.6f)
                Quad(
                    Color.Black.copy(alpha = (if (isLightBg) 0.28f else 0.38f * base).coerceIn(0f, 0.82f)),
                    Color.Transparent,
                    if (isLightBg) Color.Transparent else Color.Black.copy(alpha = (0.46f * base).coerceIn(0f, 0.85f)),
                    0.52f,
                )
            }
            PlayerFullBleedFade.STRONG -> {
                Quad(
                    Color.Black.copy(alpha = (0.35f + 0.42f * strength).coerceIn(0f, 0.88f)),
                    Color.Black.copy(alpha = (0.14f + 0.22f * strength).coerceIn(0f, 0.52f)),
                    if (isLightBg) Color.Black.copy(alpha = (0.28f * strength).coerceIn(0f, 0.45f)) else Color.Black.copy(alpha = (0.50f + 0.42f * strength).coerceIn(0f, 0.94f)),
                    0.46f,
                )
            }
            PlayerFullBleedFade.COVER_TINT -> {
                val deepTint = lerp(tintColor, Color.Black, if (isLightBg) 0.42f else 0.72f)
                Quad(
                    deepTint.copy(alpha = (0.26f + 0.38f * strength).coerceIn(0f, 0.78f)),
                    Color.Transparent,
                    if (isLightBg) Color.Transparent else deepTint.copy(alpha = (0.36f + 0.50f * strength).coerceIn(0f, 0.90f)),
                    0.48f,
                )
            }
        }
        if (fadeStyle != PlayerFullBleedFade.NONE) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to topScrim,
                            0.20f to Color.Transparent,
                            midStop to midScrim,
                            1.0f to bottomScrim,
                        ),
                    ),
            )
        }
    }
}

private data class Quad(val top: Color, val mid: Color, val bottom: Color, val midStop: Float)


/** Renders a single editable zone row inside [CustomNowPlayingPortraitBody]. */
@Composable
internal fun CustomNowPlayingZone(
    zone: PlayerZone,
    controller: PlaybackController,
    current: AudioTrack,
    config: PlayerLayoutConfig,
    qualityBadge: PlayerQualityBadge,
    activeOutput: ActiveAudioOutput,
    routeCaption: String,
    isBitPerfect: Boolean,
    isPlaying: Boolean,
    durationMs: Long,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    glassMode: GlassMode,
    showZoneEdit: Boolean,
    selectedZone: PlayerZone?,
    controlsInteractive: Boolean,
    fadeOutForLyrics: Float,
    haptic: HapticFeedback,
    rowDragModifier: (PlayerZone) -> Modifier,
    onSelectZone: (PlayerZone) -> Unit,
    reportZoneLayout: (PlayerZone, LayoutCoordinates) -> Unit,
    handleDragStart: (PlayerZone) -> Unit,
    handleDragOffset: (PlayerZone, Float) -> Unit,
    handleDragEnd: (PlayerZone, Float) -> Unit,
    handleDragCancel: (PlayerZone) -> Unit,
    onOpenSignalPath: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenQueueSheet: () -> Unit,
    renderTitleContent: @Composable (Modifier, PlayerTitleAlign) -> Unit,
    renderInlineBadge: @Composable () -> Unit,
    renderIconsContent: @Composable (Boolean) -> Unit,
) {
    when (zone) {
        PlayerZone.TITLE -> {
            if (fadeOutForLyrics <= 0.01f && !showZoneEdit) return
            val align = config.titleAlign
            val titleAlphaMod = rowDragModifier(PlayerZone.TITLE)
                .graphicsLayer { alpha *= if (showZoneEdit) 1f else fadeOutForLyrics }
            val rowHoriz = when (align) {
                PlayerTitleAlign.LEFT -> Arrangement.spacedBy(10.dp, Alignment.Start)
                PlayerTitleAlign.CENTER -> Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                PlayerTitleAlign.RIGHT -> Arrangement.spacedBy(10.dp, Alignment.End)
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = if (align == PlayerTitleAlign.CENTER) 4.dp else 2.dp).then(titleAlphaMod),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = rowHoriz,
            ) {
                if (align == PlayerTitleAlign.RIGHT) {
                    renderInlineBadge()
                    renderTitleContent(Modifier.weight(1f, fill = false), align)
                } else {
                    renderTitleContent(Modifier.weight(1f, fill = align == PlayerTitleAlign.LEFT), align)
                    renderInlineBadge()
                }
            }
        }

        PlayerZone.ACTIONS -> {
            if (fadeOutForLyrics <= 0.01f && !showZoneEdit) return
            val align = when (config.actionsAlign) {
                PlayerZoneAlign.LEFT -> Alignment.CenterStart
                PlayerZoneAlign.CENTER -> Alignment.Center
                PlayerZoneAlign.RIGHT -> Alignment.CenterEnd
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(rowDragModifier(PlayerZone.ACTIONS))
                    .graphicsLayer { alpha *= if (showZoneEdit) 1f else fadeOutForLyrics },
                contentAlignment = align,
            ) {
                renderIconsContent(true)
            }
        }

        PlayerZone.BADGE -> {
            if (fadeOutForLyrics <= 0.01f && !showZoneEdit) return
            val align = when (config.badgeAlign) {
                PlayerZoneAlign.LEFT -> Alignment.CenterStart
                PlayerZoneAlign.CENTER -> Alignment.Center
                PlayerZoneAlign.RIGHT -> Alignment.CenterEnd
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(rowDragModifier(PlayerZone.BADGE)),
                contentAlignment = align,
            ) {
                PlayerEditableZone(
                    zone = PlayerZone.BADGE,
                    isEditing = showZoneEdit,
                    selectedZone = selectedZone,
                    movable = true,
                    onSelect = onSelectZone,
                    onZoneLayoutMeasured = { reportZoneLayout(PlayerZone.BADGE, it) },
                    onDragStart = handleDragStart,
                    onDragOffset = handleDragOffset,
                    onDragEnd = handleDragEnd,
                    onDragCancel = handleDragCancel,
                    modifier = Modifier.graphicsLayer { alpha = if (showZoneEdit) 1f else fadeOutForLyrics },
                ) {
                    QualityBadgeView(
                        badge = qualityBadge,
                        track = current,
                        isBitPerfect = isBitPerfect,
                        style = config.badgeStyle,
                        glassMode = glassMode,
                        onClick = { if (showZoneEdit) onSelectZone(PlayerZone.BADGE) else onOpenSignalPath() },
                    )
                }
            }
        }

        PlayerZone.SEEKBAR -> {
            PlayerEditableZone(
                zone = PlayerZone.SEEKBAR,
                isEditing = showZoneEdit,
                selectedZone = selectedZone,
                movable = true,
                fullWidthOutline = true,
                onSelect = onSelectZone,
                onZoneLayoutMeasured = { reportZoneLayout(PlayerZone.SEEKBAR, it) },
                onDragStart = handleDragStart,
                onDragOffset = handleDragOffset,
                onDragEnd = handleDragEnd,
                onDragCancel = handleDragCancel,
                modifier = Modifier.fillMaxWidth().then(rowDragModifier(PlayerZone.SEEKBAR)),
            ) {
                CustomSeekbarRow(
                    snapshotFlow = controller.snapshot,
                    pendingRestoreFlow = controller.pendingRestorePositionMs,
                    fallbackDurationMs = durationMs,
                    seekbarStyle = config.seekbarStyle,
                    enabled = controlsInteractive,
                    onSeek = { if (controlsInteractive) controller.seekTo(it) },
                )
            }
        }

        PlayerZone.TIMESTAMPS -> {
            PlayerEditableZone(
                zone = PlayerZone.TIMESTAMPS,
                isEditing = showZoneEdit,
                selectedZone = selectedZone,
                movable = true,
                fullWidthOutline = true,
                onSelect = onSelectZone,
                onZoneLayoutMeasured = { reportZoneLayout(PlayerZone.TIMESTAMPS, it) },
                onDragStart = handleDragStart,
                onDragOffset = handleDragOffset,
                onDragEnd = handleDragEnd,
                onDragCancel = handleDragCancel,
                modifier = Modifier.fillMaxWidth().then(rowDragModifier(PlayerZone.TIMESTAMPS)),
            ) {
                CustomTimestampsRow(
                    snapshotFlow = controller.snapshot,
                    pendingRestoreFlow = controller.pendingRestorePositionMs,
                    fallbackDurationMs = durationMs,
                    timeMode = config.timeMode,
                )
            }
        }

        PlayerZone.TRANSPORT -> {
            PlayerEditableZone(
                zone = PlayerZone.TRANSPORT,
                isEditing = showZoneEdit,
                selectedZone = selectedZone,
                movable = true,
                fullWidthOutline = true,
                onSelect = onSelectZone,
                onZoneLayoutMeasured = { reportZoneLayout(PlayerZone.TRANSPORT, it) },
                onDragStart = handleDragStart,
                onDragOffset = handleDragOffset,
                onDragEnd = handleDragEnd,
                onDragCancel = handleDragCancel,
                modifier = Modifier.fillMaxWidth().then(rowDragModifier(PlayerZone.TRANSPORT)),
            ) {
                CustomTransportRow(
                    isPlaying = isPlaying,
                    playStyle = config.playStyle,
                    transportLayout = config.transportLayout,
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode,
                    glassMode = glassMode,
                    enabled = controlsInteractive,
                    onPrevious = onPrevious,
                    onTogglePlayPause = onTogglePlayPause,
                    onNext = onNext,
                    onSkipBack10 = {
                        val pos = controller.snapshot.value.positionMs
                        controller.seekTo((pos - 10_000L).coerceAtLeast(0L))
                    },
                    onSkipForward10 = {
                        val pos = controller.snapshot.value.positionMs
                        controller.seekTo((pos + 10_000L).coerceAtMost(durationMs))
                    },
                    onToggleShuffle = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.toggleShuffle()
                    },
                    onCycleRepeat = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.cycleRepeatMode()
                    },
                )
            }
        }

        PlayerZone.BOTTOM -> {
            PlayerEditableZone(
                zone = PlayerZone.BOTTOM,
                isEditing = showZoneEdit,
                selectedZone = selectedZone,
                movable = true,
                fullWidthOutline = true,
                onSelect = onSelectZone,
                onZoneLayoutMeasured = { reportZoneLayout(PlayerZone.BOTTOM, it) },
                onDragStart = handleDragStart,
                onDragOffset = handleDragOffset,
                onDragEnd = handleDragEnd,
                onDragCancel = handleDragCancel,
                modifier = Modifier.fillMaxWidth().then(rowDragModifier(PlayerZone.BOTTOM)),
            ) {
                CustomBottomBar(
                    style = config.bottomBarStyle,
                    activeOutput = activeOutput,
                    outputCaption = routeCaption,
                    showOutputLabel = config.showOutputLabel,
                    outputLabelAbove = config.outputLabelAbove,
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode,
                    glassMode = glassMode,
                    enabled = controlsInteractive,
                    onToggleShuffle = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.toggleShuffle()
                    },
                    onOpenAudioOutput = onOpenAudioOutput,
                    onOpenQueueSheet = onOpenQueueSheet,
                    onCycleRepeat = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        controller.cycleRepeatMode()
                    },
                )
            }
        }

        PlayerZone.ARTWORK -> Unit
    }
}

@Composable
internal fun LyricsActionButtons(
    glassMode: GlassMode,
    enabled: Boolean,
    onEnterFullscreen: () -> Unit,
    onOpenLyricsOptions: () -> Unit,
) {
    PlayerGlassCircleButton(onClick = onEnterFullscreen, glassMode = glassMode, enabled = enabled) {
        Icon(
            imageVector = Icons.Rounded.Fullscreen,
            contentDescription = "Fullscreen Lyrics",
            tint = OverArtPrimary,
            modifier = Modifier.size(20.dp),
        )
    }
    PlayerGlassCircleButton(onClick = onOpenLyricsOptions, glassMode = glassMode, enabled = enabled) {
        Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = "Lyrics Options",
            tint = OverArtPrimary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TitleTextBlock(
    current: AudioTrack,
    config: PlayerLayoutConfig,
    titleAlign: PlayerTitleAlign,
    interactive: Boolean,
    onOpenAlbum: () -> Unit,
    onOpenArtist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = when (titleAlign) {
            PlayerTitleAlign.LEFT -> Alignment.Start
            PlayerTitleAlign.CENTER -> Alignment.CenterHorizontally
            PlayerTitleAlign.RIGHT -> Alignment.End
        },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = current.title,
            style = AcoustiQTypography.PlayerTitle.copy(fontSize = 22.sp),
            color = OverArtPrimary,
            maxLines = 1,
            modifier = Modifier
                .clickable(interactionSource = null, indication = null, enabled = interactive) { onOpenAlbum() }
                .basicMarquee(initialDelayMillis = 2_500, repeatDelayMillis = 4_000),
        )
        val subtitle = if (config.showAlbum && current.album.isNotBlank()) {
            "${current.artist} · ${current.album}"
        } else {
            current.artist
        }
        Text(
            text = subtitle,
            style = AcoustiQTypography.PlayerSubtitle.copy(fontSize = 14.5.sp),
            color = OverArtSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable(interactionSource = null, indication = null, enabled = interactive) { onOpenArtist() },
        )
    }
}

@Composable
internal fun QuickIconsPair(
    slot1: PlayerQuickAction,
    slot2: PlayerQuickAction,
    current: AudioTrack,
    activeOutput: ActiveAudioOutput,
    repeatMode: RepeatMode,
    shuffleEnabled: Boolean,
    glassMode: GlassMode,
    isEditing: Boolean,
    selectedZone: PlayerZone?,
    spacingDp: Int = 8,
    onSelectActionsZone: () -> Unit,
    onZoneLayoutMeasured: (LayoutCoordinates) -> Unit,
    onDragStart: (PlayerZone) -> Unit,
    onDragOffset: (PlayerZone, Float) -> Unit,
    onDragEnd: (PlayerZone, Float) -> Unit,
    onDragCancel: (PlayerZone) -> Unit,
    onTrigger: (PlayerQuickAction) -> Unit,
) {
    PlayerEditableZone(
        zone = PlayerZone.ACTIONS,
        isEditing = isEditing,
        selectedZone = selectedZone,
        movable = true,
        onSelect = { onSelectActionsZone() },
        onZoneLayoutMeasured = onZoneLayoutMeasured,
        onDragStart = onDragStart,
        onDragOffset = onDragOffset,
        onDragEnd = onDragEnd,
        onDragCancel = onDragCancel,
    ) {
        val slots = listOf(slot1, slot2).filter { it != PlayerQuickAction.NONE }
        if (slots.isEmpty() && isEditing) {
            Text(
                text = "+ Icons",
                style = AcoustiQTypography.MonoBadge.copy(fontSize = 10.5.sp),
                color = OverArtMuted,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            )
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacingDp.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                slots.forEach { action ->
                    val icon = quickActionIcon(action, current.isLiked, activeOutput, repeatMode)
                    if (action == PlayerQuickAction.HEART) {
                        AnimatedLikeCircleButton(
                            isLiked = current.isLiked,
                            glassMode = glassMode,
                            enabled = !isEditing,
                            onClick = { onTrigger(action) },
                        )
                    } else if (icon != null) {
                        val active = (action == PlayerQuickAction.SHUFFLE && shuffleEnabled) ||
                            (action == PlayerQuickAction.REPEAT && repeatMode != RepeatMode.OFF)
                        PlayerGlassCircleButton(
                            onClick = {
                                if (isEditing) onSelectActionsZone() else onTrigger(action)
                            },
                            glassMode = glassMode,
                            tintColor = if (active) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.11f),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = action.label,
                                tint = if (active) OverArtPrimary else OverArtSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
