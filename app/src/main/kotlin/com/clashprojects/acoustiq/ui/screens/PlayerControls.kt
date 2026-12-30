package com.clashprojects.acoustiq.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.clashprojects.acoustiq.NativeAudioEngine
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.playback.ActiveAudioOutput
import com.clashprojects.acoustiq.playback.OutputRoute
import com.clashprojects.acoustiq.playback.RepeatMode
import com.clashprojects.acoustiq.ui.chrome.TactileScrubber
import com.clashprojects.acoustiq.ui.chrome.playerGlassSurface
import com.clashprojects.acoustiq.ui.components.pressScale
import com.clashprojects.acoustiq.ui.components.rememberLyricClock
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.theme.AcoustiQIcons
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.GlassMode
import java.util.Locale
import kotlinx.coroutines.flow.StateFlow

internal val LocalPlayerIsLightBg = compositionLocalOf { false }
internal val OverArtPrimary: Color
    @Composable get() = if (LocalPlayerIsLightBg.current) Color(0xFF0F141C) else Color.White
internal val OverArtSecondary: Color
    @Composable get() = if (LocalPlayerIsLightBg.current) Color(0xFF0F141C).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.72f)
internal val OverArtMuted: Color
    @Composable get() = if (LocalPlayerIsLightBg.current) Color(0xFF0F141C).copy(alpha = 0.56f) else Color.White.copy(alpha = 0.54f)
internal val OverArtTrackInactive: Color
    @Composable get() = if (LocalPlayerIsLightBg.current) Color(0xFF0F141C).copy(alpha = 0.16f) else Color.White.copy(alpha = 0.24f)
private val LikedRose = Color(0xFFFF4D6D)
private val UpscaleWarningAmber = Color(0xFFFFB74D)

internal data class PlayerQualityBadge(
    val glyph: ImageVector,
    val label: String,
    val warningTint: Boolean = false,
)

@Composable
internal fun PlayerGlassCircleButton(
    onClick: () -> Unit,
    glassMode: GlassMode,
    enabled: Boolean = true,
    tintColor: Color = Color.White.copy(alpha = 0.13f),
    flatColor: Color = Color(0xFF151518).copy(alpha = 0.72f),
    borderColor: Color = Color.White.copy(alpha = 0.18f),
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val isLight = LocalPlayerIsLightBg.current
    val resolvedTint = if (isLight) Color(0xFF0F141C).copy(alpha = 0.06f) else tintColor
    val resolvedFlat = if (isLight) Color(0xFF0F141C).copy(alpha = 0.07f) else flatColor
    val resolvedBorder = if (isLight) Color(0xFF0F141C).copy(alpha = 0.14f) else borderColor
    Box(
        modifier = modifier
            .size(40.dp)
            .pressScale(interaction, pressedScale = 0.88f)
            .playerGlassSurface(
                shape = CircleShape,
                glassMode = glassMode,
                tintColor = resolvedTint,
                flatColor = resolvedFlat,
                borderColor = resolvedBorder,
            )
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
internal fun AnimatedLikeCircleButton(
    isLiked: Boolean,
    glassMode: GlassMode,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val iconScale = remember { Animatable(1f) }
    var previousLiked by remember { mutableStateOf(isLiked) }

    LaunchedEffect(isLiked) {
        if (isLiked && !previousLiked) {
            iconScale.snapTo(0.35f)
            iconScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.45f, stiffness = 420f),
            )
        }
        previousLiked = isLiked
    }

    val surfaceTint by animateColorAsState(
        targetValue = if (isLiked) {
            Color.White.copy(alpha = 0.24f)
        } else {
            Color.White.copy(alpha = 0.13f)
        },
        animationSpec = tween(durationMillis = 220),
        label = "likeSurfaceTint",
    )
    val flatFill by animateColorAsState(
        targetValue = if (isLiked) {
            Color(0xFF23252E).copy(alpha = 0.86f)
        } else {
            Color(0xFF151518).copy(alpha = 0.72f)
        },
        animationSpec = tween(durationMillis = 220),
        label = "likeFlatFill",
    )
    val borderColor by animateColorAsState(
        targetValue = Color.White.copy(alpha = if (isLiked) 0.36f else 0.18f),
        animationSpec = tween(durationMillis = 220),
        label = "likeBorder",
    )

    PlayerGlassCircleButton(
        onClick = onClick,
        glassMode = glassMode,
        enabled = enabled,
        tintColor = surfaceTint,
        flatColor = flatFill,
        borderColor = borderColor,
    ) {
        Icon(
            imageVector = if (isLiked) AcoustiQIcons.HeartFilled else AcoustiQIcons.HeartOutline,
            contentDescription = if (isLiked) "Unlike track" else "Like track",
            tint = if (isLiked) LikedRose else OverArtPrimary,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    scaleX = iconScale.value
                    scaleY = iconScale.value
                },
        )
    }
}

@Composable
internal fun ArtworkHeroCard(
    track: AudioTrack,
    imageLoader: coil.ImageLoader,
    cornerRadius: androidx.compose.ui.unit.Dp = 22.dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .shadow(
                elevation = 20.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.48f),
                spotColor = Color.Black.copy(alpha = 0.56f),
            )
            .clip(shape)
            .background(Color(0xFF17181D))
            .border(0.6.dp, Color.White.copy(alpha = 0.14f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Album,
            contentDescription = null,
            tint = OverArtMuted,
            modifier = Modifier.size(48.dp),
        )
        AsyncImage(
            model = track.toArtworkModel(),
            imageLoader = imageLoader,
            contentDescription = track.album,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
internal fun ScrubberWithLivePlayback(
    snapshotFlow: StateFlow<NativeAudioEngine.PlaybackSnapshot>,
    pendingRestoreFlow: StateFlow<Long>,
    fallbackDurationMs: Long,
    onSeek: (Long) -> Unit,
) {
    val snapshot by snapshotFlow.collectAsStateWithLifecycle()
    val scrubberClock = rememberLyricClock(
        trackKey = "scrubber",
        snapshotFlow = snapshotFlow,
        pendingRestorePositionMs = pendingRestoreFlow,
        lyricsOffsetMs = 0L,
        active = true,
    )
    val durationMs = snapshot.durationMs.takeIf { it > 0L } ?: fallbackDurationMs
    TactileScrubber(
        durationMs = durationMs,
        onSeek = onSeek,
        positionProvider = { scrubberClock.longValue },
        idleTrackHeight = 6.dp,
        activeTrackHeight = 10.dp,
        activeTrackColor = OverArtPrimary,
        inactiveTrackColor = OverArtTrackInactive,
        thumbColor = OverArtPrimary,
        timestampColor = OverArtSecondary,
        timestampStyle = AcoustiQTypography.PlayerTimer,
    )
}

@Composable
internal fun TransportAndScrubberSection(
    qualityBadge: PlayerQualityBadge,
    isBitPerfect: Boolean,
    snapshotFlow: StateFlow<NativeAudioEngine.PlaybackSnapshot>,
    pendingRestoreFlow: StateFlow<Long>,
    fallbackDurationMs: Long,
    isPlaying: Boolean,
    glassMode: GlassMode,
    lyricsActionsProgress: Float,
    lyricsActionsInteractive: Boolean,
    onOpenSignalPath: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onOpenLyricsOptions: () -> Unit,
    onSeek: (Long) -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    playStyle: PlayerPlayStyle = PlayerPlayStyle.FILLED,
) {
    val badgeShape = RoundedCornerShape(8.dp)
    val badgeAlpha = (1f - lyricsActionsProgress * 1.6f).coerceIn(0f, 1f)
    val actionsAlpha = ((lyricsActionsProgress - 0.25f) / 0.75f).coerceIn(0f, 1f)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Coordinated 38.dp top slot: Quality badge (artwork view) <-> [Fullscreen][Tune] (lyrics view)
        // Zero Arrangement snap and zero Fullscreen flash.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp),
        ) {
            if (badgeAlpha > 0.01f) {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .graphicsLayer {
                            alpha = badgeAlpha
                            val scale = 1f - 0.08f * lyricsActionsProgress
                            scaleX = scale
                            scaleY = scale
                        }
                        .playerGlassSurface(
                            shape = badgeShape,
                            glassMode = glassMode,
                            tintColor = Color.White.copy(alpha = 0.12f),
                            flatColor = Color(0xFF17181C).copy(alpha = 0.74f),
                            borderColor = if (qualityBadge.warningTint) {
                                UpscaleWarningAmber.copy(alpha = 0.55f)
                            } else {
                                Color.White.copy(alpha = 0.18f)
                            },
                        )
                        .clip(badgeShape)
                        .clickable(enabled = badgeAlpha > 0.5f, onClick = onOpenSignalPath)
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    if (isBitPerfect) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF00E676)),
                        )
                    }
                    Icon(
                        imageVector = qualityBadge.glyph,
                        contentDescription = null,
                        tint = if (qualityBadge.warningTint) UpscaleWarningAmber else OverArtPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = qualityBadge.label,
                        style = AcoustiQTypography.PlayerSpec,
                        color = if (qualityBadge.warningTint) UpscaleWarningAmber else OverArtPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (actionsAlpha > 0.01f) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .graphicsLayer {
                            alpha = actionsAlpha
                            translationY = (1f - actionsAlpha) * 8.dp.toPx()
                        },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayerGlassCircleButton(
                        onClick = onEnterFullscreen,
                        glassMode = glassMode,
                        enabled = lyricsActionsInteractive && actionsAlpha > 0.5f,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = "Fullscreen Lyrics",
                            tint = OverArtPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    PlayerGlassCircleButton(
                        onClick = onOpenLyricsOptions,
                        glassMode = glassMode,
                        enabled = lyricsActionsInteractive && actionsAlpha > 0.5f,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Lyrics Options",
                            tint = OverArtPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        ScrubberWithLivePlayback(
            snapshotFlow = snapshotFlow,
            pendingRestoreFlow = pendingRestoreFlow,
            fallbackDurationMs = fallbackDurationMs,
            onSeek = onSeek,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SkipButton(AcoustiQIcons.SkipPrevious, "Previous", onPrevious, buttonSize = 58.dp, iconSize = 37.dp)
            PlayPauseButton(
                isPlaying = isPlaying,
                onClick = onTogglePlayPause,
                width = if (playStyle == PlayerPlayStyle.BOX) 84.dp else 64.dp,
                height = if (playStyle == PlayerPlayStyle.BOX) 58.dp else 60.dp,
                iconSize = when (playStyle) {
                    PlayerPlayStyle.FILLED, PlayerPlayStyle.OUTLINE -> 40.dp
                    else -> 32.dp
                },
                playStyle = playStyle,
                glassMode = glassMode,
            )
            SkipButton(AcoustiQIcons.SkipNext, "Next", onNext, buttonSize = 58.dp, iconSize = 37.dp)
        }
    }
}

@Composable
internal fun SkipButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    buttonSize: Dp,
    iconSize: Dp,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(buttonSize)
            .pressScale(interaction, pressedScale = 0.82f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = OverArtPrimary, modifier = Modifier.size(iconSize))
    }
}

@Composable
internal fun PlayPauseButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    width: Dp,
    height: Dp,
    iconSize: Dp,
    enabled: Boolean = true,
    playStyle: PlayerPlayStyle = PlayerPlayStyle.FILLED,
    glassMode: GlassMode = GlassMode.OPTICAL,
) {
    val isLight = LocalPlayerIsLightBg.current
    val interaction = remember { MutableInteractionSource() }
    val fg = if (isLight) Color(0xFF0F141C) else Color.White
    val onFg = if (isLight) Color.White else Color(0xFF101114)
    val boxShape = RoundedCornerShape(18.dp)
    val containerModifier = when (playStyle) {
        PlayerPlayStyle.FILLED -> Modifier
        PlayerPlayStyle.OUTLINE -> Modifier
            .clip(CircleShape)
            .border(1.5.dp, fg.copy(alpha = 0.85f), CircleShape)
        PlayerPlayStyle.CIRCLE -> Modifier
            .shadow(
                elevation = 10.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = if (isLight) 0.14f else 0.24f),
                spotColor = Color.Black.copy(alpha = if (isLight) 0.18f else 0.28f),
            )
            .clip(CircleShape)
            .background(fg)
        // Use a crisp fixed rounded rectangle without heavy stacked shadows so edges stay clean.
        PlayerPlayStyle.BOX -> Modifier
            .playerGlassSurface(
                shape = boxShape,
                glassMode = glassMode,
                tintColor = if (isLight) Color(0xFF0F141C).copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f),
                flatColor = if (isLight) Color(0xFF0F141C).copy(alpha = 0.09f) else Color(0xFF1A1B20).copy(alpha = 0.86f),
                borderColor = if (isLight) Color(0xFF0F141C).copy(alpha = 0.16f) else Color.White.copy(alpha = 0.18f),
            )
            .clip(boxShape)
    }
    val iconTint = when (playStyle) {
        PlayerPlayStyle.CIRCLE -> onFg
        PlayerPlayStyle.FILLED, PlayerPlayStyle.OUTLINE, PlayerPlayStyle.BOX -> fg
    }
    val opticalShiftDp = if (playStyle == PlayerPlayStyle.FILLED) 0.dp else 1.5.dp
    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .pressScale(interaction, pressedScale = 0.90f)
            .then(containerModifier)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = isPlaying,
            transitionSpec = {
                (fadeIn(tween(160)) + scaleIn(tween(200), initialScale = 0.6f)) togetherWith
                    (fadeOut(tween(110)) + scaleOut(tween(160), targetScale = 0.6f))
            },
            label = "playPauseIcon",
        ) { playing ->
            Icon(
                imageVector = if (playing) AcoustiQIcons.Pause else AcoustiQIcons.Play,
                contentDescription = if (playing) "Pause" else "Play",
                tint = iconTint,
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer {
                        // Nudge play triangle slightly right to match its optical center inside containers.
                        translationX = if (playing) 0f else opticalShiftDp.toPx()
                    },
            )
        }
    }
}

private fun connectedFooterShape(index: Int, count: Int): RoundedCornerShape {
    val outer = 18.dp
    val inner = 6.dp
    return RoundedCornerShape(
        topStart = if (index == 0) outer else inner,
        bottomStart = if (index == 0) outer else inner,
        topEnd = if (index == count - 1) outer else inner,
        bottomEnd = if (index == count - 1) outer else inner,
    )
}

@Composable
internal fun BalancedPlayerFooter(
    activeOutput: ActiveAudioOutput,
    outputCaption: String,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    glassMode: GlassMode,
    onToggleShuffle: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenQueueSheet: (() -> Unit)?,
    onCycleRepeat: () -> Unit,
    showCaption: Boolean = true,
    captionAbove: Boolean = false,
) {
    val outputIcon = remember(activeOutput.route, activeOutput.label) {
        outputIconFor(activeOutput)
    }
    val leftShape = remember { connectedFooterShape(0, 3) }
    val centerShape = remember { connectedFooterShape(1, 3) }
    val rightShape = remember { connectedFooterShape(2, 3) }

    val shuffleBg by animateColorAsState(
        targetValue = if (LocalPlayerIsLightBg.current) {
            Color(0xFF0F141C).copy(alpha = if (shuffleEnabled) 0.14f else 0.06f)
        } else {
            Color.White.copy(alpha = if (shuffleEnabled) 0.24f else 0.12f)
        },
        label = "shuffleFooterBg",
    )
    val shuffleFlat by animateColorAsState(
        targetValue = if (shuffleEnabled) Color(0xFF23252E).copy(alpha = 0.88f) else Color(0xFF17181C).copy(alpha = 0.72f),
        label = "shuffleFooterFlat",
    )
    val repeatActive = repeatMode != RepeatMode.OFF
    val repeatBg by animateColorAsState(
        targetValue = if (LocalPlayerIsLightBg.current) {
            Color(0xFF0F141C).copy(alpha = if (repeatActive) 0.14f else 0.06f)
        } else {
            Color.White.copy(alpha = if (repeatActive) 0.24f else 0.12f)
        },
        label = "repeatFooterBg",
    )
    val repeatFlat by animateColorAsState(
        targetValue = if (repeatActive) Color(0xFF23252E).copy(alpha = 0.88f) else Color(0xFF17181C).copy(alpha = 0.72f),
        label = "repeatFooterFlat",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (showCaption && captionAbove) {
            Text(
                text = outputCaption,
                style = AcoustiQTypography.PlayerSpec,
                color = OverArtMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left Slot: Shuffle
            Box(
                modifier = Modifier
                    .weight(0.24f)
                    .height(44.dp)
                    .playerGlassSurface(
                        shape = leftShape,
                        glassMode = glassMode,
                        tintColor = shuffleBg,
                        flatColor = shuffleFlat,
                        borderColor = Color.White.copy(alpha = if (shuffleEnabled) 0.38f else 0.18f),
                    )
                    .clip(leftShape)
                    .clickable(onClick = onToggleShuffle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = AcoustiQIcons.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (shuffleEnabled) OverArtPrimary else OverArtSecondary,
                    modifier = Modifier.size(21.dp),
                )
                if (shuffleEnabled) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 4.dp)
                            .size(3.5.dp)
                            .clip(CircleShape)
                            .background(OverArtPrimary),
                    )
                }
            }

            // Center Slot: Connected [ Dynamic Output Icon | Queue ]
            Row(
                modifier = Modifier
                    .weight(0.52f)
                    .height(44.dp)
                    .playerGlassSurface(
                        shape = centerShape,
                        glassMode = glassMode,
                        tintColor = if (LocalPlayerIsLightBg.current) Color(0xFF0F141C).copy(alpha = 0.06f) else Color.White.copy(alpha = 0.13f),
                        flatColor = if (LocalPlayerIsLightBg.current) Color(0xFF0F141C).copy(alpha = 0.07f) else Color(0xFF17181C).copy(alpha = 0.74f),
                        borderColor = if (LocalPlayerIsLightBg.current) Color(0xFF0F141C).copy(alpha = 0.14f) else Color.White.copy(alpha = 0.18f),
                    )
                    .clip(centerShape),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(onClick = onOpenAudioOutput),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = outputIcon,
                        contentDescription = "Audio Output: $outputCaption",
                        tint = OverArtPrimary,
                        modifier = Modifier.size(21.dp),
                    )
                }

                if (onOpenQueueSheet != null) {
                    Box(
                        modifier = Modifier
                            .width(0.75.dp)
                            .height(20.dp)
                            .background(if (LocalPlayerIsLightBg.current) Color(0xFF0F141C).copy(alpha = 0.16f) else Color.White.copy(alpha = 0.22f)),
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(onClick = onOpenQueueSheet),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = AcoustiQIcons.Queue,
                            contentDescription = "Open Queue",
                            tint = OverArtPrimary,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
            }

            // Right Slot: Repeat
            Box(
                modifier = Modifier
                    .weight(0.24f)
                    .height(44.dp)
                    .playerGlassSurface(
                        shape = rightShape,
                        glassMode = glassMode,
                        tintColor = repeatBg,
                        flatColor = repeatFlat,
                        borderColor = Color.White.copy(alpha = if (repeatActive) 0.38f else 0.18f),
                    )
                    .clip(rightShape)
                    .clickable(onClick = onCycleRepeat),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (repeatMode == RepeatMode.ONE) {
                        AcoustiQIcons.RepeatOne
                    } else {
                        AcoustiQIcons.Repeat
                    },
                    contentDescription = "Repeat",
                    tint = if (repeatActive) OverArtPrimary else OverArtSecondary,
                    modifier = Modifier.size(21.dp),
                )
                if (repeatActive) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 4.dp)
                            .size(3.5.dp)
                            .clip(CircleShape)
                            .background(OverArtPrimary),
                    )
                }
            }
        }

        // Plain centered device label beneath center output selector (no border, no pill)
        if (showCaption && !captionAbove) {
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

internal fun resolvePlayerQualityBadge(
    track: AudioTrack,
    isUpscaledSuspect: Boolean,
    sourceOriginLabel: String? = null,
): PlayerQualityBadge {
    val originTag = com.clashprojects.acoustiq.network.NetworkSharePaths.shortOriginTag(sourceOriginLabel)
    fun withOrigin(base: String): String = if (originTag != null) "$originTag · $base" else base
    val rateStr = if (track.sampleRate > 0) {
        val khz = track.sampleRate / 1000.0
        if (khz % 1.0 == 0.0) "${khz.toInt()}" else String.format(Locale.US, "%.1f", khz)
    } else {
        null
    }
    val specStr = when {
        track.bitDepth > 0 && rateStr != null -> "${track.bitDepth}/$rateStr"
        rateStr != null -> "$rateStr kHz"
        else -> track.format.label
    }

    return when {
        track.format.isLossless && isUpscaledSuspect -> PlayerQualityBadge(
            glyph = AcoustiQIcons.QualityStandard,
            label = withOrigin("${track.format.label} · Upscaled"),
            warningTint = true,
        )
        track.format.isLossless && (track.sampleRate > 48_000 || track.bitDepth > 16) -> PlayerQualityBadge(
            glyph = AcoustiQIcons.QualityHiRes,
            label = withOrigin("Hi-Res Lossless · $specStr"),
        )
        track.format.isLossless -> PlayerQualityBadge(
            glyph = AcoustiQIcons.QualityLossless,
            label = withOrigin("Lossless · $specStr"),
        )
        else -> {
            val lossySpec = if (track.bitrateKbps > 0) {
                "${track.bitrateKbps}k"
            } else if (rateStr != null) {
                "$rateStr kHz"
            } else {
                ""
            }
            val label = if (lossySpec.isNotEmpty()) "${track.format.label} · $lossySpec" else track.format.label
            PlayerQualityBadge(
                glyph = AcoustiQIcons.QualityStandard,
                label = withOrigin(label),
            )
        }
    }
}

internal fun outputIconFor(activeOutput: ActiveAudioOutput): ImageVector {
    val label = activeOutput.label.lowercase(Locale.US)
    return when (activeOutput.route) {
        OutputRoute.USB_DIRECT -> AcoustiQIcons.OutputUsbDac
        OutputRoute.WIRED_HEADSET -> AcoustiQIcons.OutputHeadphones
        OutputRoute.BLUETOOTH_A2DP, OutputRoute.BLUETOOTH_LE -> when {
            label.contains("bud") || label.contains("pod") || label.contains("tws") || label.contains("ear") ->
                AcoustiQIcons.OutputEarbuds
            label.contains("speaker") || label.contains("soundbar") || label.contains("jbl") || label.contains("bose") ->
                AcoustiQIcons.OutputSpeaker
            else -> AcoustiQIcons.OutputHeadphones
        }
        OutputRoute.SPEAKER, OutputRoute.OBOE_MMAP, OutputRoute.AUDIOTRACK_MIXER, OutputRoute.UNKNOWN ->
            AcoustiQIcons.OutputPhone
    }
}
