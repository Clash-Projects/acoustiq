package com.clashprojects.acoustiq.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.ImageLoader
import coil.compose.AsyncImage
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.lyrics.LyricsDocument
import com.clashprojects.acoustiq.playback.ActiveAudioOutput
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.playback.RepeatMode
import com.clashprojects.acoustiq.ui.components.SyncedLyricsPanel
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.theme.AcoustiQColors
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.AppearanceState
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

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
    val artworkModel = remember(track.id, track.filePath, track.artworkUri) { track.toArtworkModel() }
    var artState by remember(track.id) { mutableStateOf<Boolean?>(null) }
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

/**
 * Single unified portrait player for both Artwork and Lyrics (plus live Customize mode).
 * Keeps controls mounted continuously so opening Lyrics never unmounts, snaps, or resets your layout.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CustomNowPlayingPortraitBody(
    controller: PlaybackController,
    current: AudioTrack,
    imageLoader: ImageLoader,
    config: PlayerLayoutConfig,
    qualityBadge: PlayerQualityBadge,
    isBitPerfect: Boolean,
    activeOutput: ActiveAudioOutput,
    routeCaption: String,
    isPlaying: Boolean,
    durationMs: Long,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    glassMode: GlassMode,
    appearance: AppearanceState,
    overArtColors: AcoustiQColors,
    lyricsDoc: LyricsDocument,
    hasLyrics: Boolean,
    lyricsOffsetMs: Long,
    showLyrics: Boolean,
    fullscreenLyrics: Boolean,
    fullscreenChromeAlpha: Float,
    lyricsProgressProvider: () -> Float,
    fullscreenProgressProvider: () -> Float,
    isEditing: Boolean,
    showPresetsTab: Boolean,
    selectedZone: PlayerZone?,
    artScaleProvider: () -> Float,
    cameraZoomProvider: () -> Float,
    cameraTxProvider: () -> Float,
    cameraTyProvider: () -> Float,
    artworkSwipeModifier: Modifier,
    onSelectZone: (PlayerZone?) -> Unit,
    onBodyViewportMeasured: (width: Float, height: Float, windowTop: Float) -> Unit,
    onZoneRectMeasured: (PlayerZone, Rect) -> Unit,
    onUpdateLayout: (PlayerLayoutConfig) -> Unit,
    onOpenAlbum: (AudioTrack) -> Unit,
    onOpenArtist: (AudioTrack) -> Unit,
    onFlipLyrics: () -> Unit,
    onCloseLyrics: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onExitFullscreen: () -> Unit,
    onTapLyricsStage: () -> Unit,
    onOpenLyricsOptions: () -> Unit,
    onOpenQueueSheet: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenSignalPath: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    tabletSplitPreview: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val isLight = LocalPlayerIsLightBg.current
    val dropLineColor = if (isLight) Color(0xFFA66000) else Color(0xFFFFC266)
    val isFullBleed = config.artworkStyle == PlayerArtworkStyle.FULL_BLEED
    val isCompact = config.artworkStyle == PlayerArtworkStyle.COMPACT
    val showZoneEdit = isEditing && !showPresetsTab
    val controlsInteractive = !isEditing
    val lyricsProgress = lyricsProgressProvider()
    val fullscreenProgress = fullscreenProgressProvider()
    val fadeOutForLyrics = (1f - lyricsProgress * 1.6f).coerceIn(0f, 1f)

    // Measure zones against the inner Column so coordinates stay invariant to camera zoom/pan.
    var contentRootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val localZoneRects = remember { mutableStateMapOf<PlayerZone, Rect>() }
    var draggingZone by remember { mutableStateOf<PlayerZone?>(null) }
    var dropTargetVisibleIdx by remember { mutableStateOf<Int?>(null) }

    val reportZoneLayout: (PlayerZone, LayoutCoordinates) -> Unit = { zone, coords ->
        val root = contentRootCoords
        if (root != null && root.isAttached && coords.isAttached) {
            val rect = root.localBoundingBoxOf(coords, clipBounds = false)
            localZoneRects[zone] = rect
            onZoneRectMeasured(zone, rect)
        }
    }

    val triggerAction: (PlayerQuickAction) -> Unit = remember(
        current,
        onFlipLyrics,
        onOpenQueueSheet,
        onOpenAudioOutput,
        onOpenSignalPath,
        onOpenSleepTimer,
    ) {
        { action ->
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            when (action) {
                PlayerQuickAction.HEART -> controller.toggleLikeTrack(current)
                PlayerQuickAction.LYRICS -> onFlipLyrics()
                PlayerQuickAction.QUEUE -> onOpenQueueSheet()
                PlayerQuickAction.OUTPUT -> onOpenAudioOutput()
                PlayerQuickAction.SIGNAL -> onOpenSignalPath()
                PlayerQuickAction.SLEEP -> onOpenSleepTimer()
                PlayerQuickAction.SHUFFLE -> controller.toggleShuffle()
                PlayerQuickAction.REPEAT -> controller.cycleRepeatMode()
                PlayerQuickAction.NONE -> Unit
            }
        }
    }

    val hasAnyQuickAction = config.actionSlot1 != PlayerQuickAction.NONE || config.actionSlot2 != PlayerQuickAction.NONE
    val visibleOrder = remember(
        config.order,
        config.badgePlacement,
        config.timeMode,
        config.bottomBarStyle,
        hasAnyQuickAction,
        showZoneEdit,
    ) {
        config.order.filter { zone ->
            when (zone) {
                PlayerZone.BADGE -> config.badgePlacement == PlayerBadgePlacement.ABOVE_SEEKBAR
                PlayerZone.TIMESTAMPS -> config.timeMode != PlayerTimeMode.HIDDEN
                PlayerZone.BOTTOM -> config.bottomBarStyle != PlayerBottomBarStyle.HIDDEN
                PlayerZone.ACTIONS -> hasAnyQuickAction || showZoneEdit
                else -> true
            }
        }
    }

    fun computeVisibleDropIndex(zone: PlayerZone, dragDeltaY: Float): Int {
        val currentIdx = visibleOrder.indexOf(zone)
        if (currentIdx < 0) return 0
        val draggedRect = localZoneRects[zone] ?: return currentIdx
        val targetCenterY = draggedRect.center.y + dragDeltaY
        var bestIdx = currentIdx
        var bestDist = Float.MAX_VALUE
        visibleOrder.forEachIndexed { idx, candidate ->
            val rect = localZoneRects[candidate] ?: return@forEachIndexed
            val dist = kotlin.math.abs(rect.center.y - targetCenterY)
            if (dist < bestDist) {
                bestDist = dist
                bestIdx = idx
            }
        }
        return bestIdx
    }

    val handleDragStart: (PlayerZone) -> Unit = { zone ->
        draggingZone = zone
        dropTargetVisibleIdx = visibleOrder.indexOf(zone).takeIf { it >= 0 }
    }
    val handleDragOffset: (PlayerZone, Float) -> Unit = { zone, dy ->
        val nextIdx = computeVisibleDropIndex(zone, dy)
        if (nextIdx != dropTargetVisibleIdx) {
            dropTargetVisibleIdx = nextIdx
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    val handleDragEnd: (PlayerZone, Float) -> Unit = { zone, finalDy ->
        val finalVisibleIdx = computeVisibleDropIndex(zone, finalDy)
        val fromVisibleIdx = visibleOrder.indexOf(zone)
        val targetZone = visibleOrder.getOrNull(finalVisibleIdx)
        draggingZone = null
        dropTargetVisibleIdx = null
        if (fromVisibleIdx >= 0 && targetZone != null && targetZone != zone) {
            val targetOrderIdx = config.order.indexOf(targetZone)
            if (targetOrderIdx >= 0) {
                val movedOrder = PlayerLayoutConfig.moveZoneToIndex(config.order, zone, targetOrderIdx)
                val tIdx = movedOrder.indexOf(PlayerZone.TITLE)
                val aIdx = movedOrder.indexOf(PlayerZone.ACTIONS)
                val nextWithTitle = if (zone == PlayerZone.ACTIONS || zone == PlayerZone.TITLE) {
                    tIdx >= 0 && aIdx >= 0 && kotlin.math.abs(tIdx - aIdx) == 1
                } else {
                    config.actionsWithTitle
                }
                onUpdateLayout(config.copy(order = movedOrder, actionsWithTitle = nextWithTitle).asCustom())
            }
        }
    }
    val handleDragCancel: (PlayerZone) -> Unit = {
        draggingZone = null
        dropTargetVisibleIdx = null
    }

    val lyricsActionsAlpha = if (hasLyrics) ((lyricsProgress - 0.25f) / 0.75f).coerceIn(0f, 1f) else 0f
    // Single animated dim factor read in graphicsLayer so non-dragged rows recede smoothly with zero recomposition.
    val dragDimState = animateFloatAsState(
        targetValue = if (draggingZone != null) 0.50f else 1f,
        animationSpec = tween(durationMillis = 160),
        label = "dragDimAlpha",
    )
    val rowDragModifier: (PlayerZone) -> Modifier = { z ->
        val isRowDragged = draggingZone == z
        Modifier
            .then(if (isRowDragged) Modifier.zIndex(10f) else Modifier)
            .graphicsLayer {
                alpha = if (draggingZone != null && !isRowDragged) dragDimState.value else 1f
            }
    }

    @Composable
    fun renderTitleContent(mod: Modifier, titleAlign: PlayerTitleAlign) {
        val allowTitleTouch = controlsInteractive && !showLyrics
        PlayerEditableZone(
            zone = PlayerZone.TITLE,
            isEditing = showZoneEdit,
            selectedZone = selectedZone,
            movable = true,
            // Hug Title content tightly across Left, Center, and Right alignments.
            fullWidthOutline = false,
            onSelect = onSelectZone,
            onZoneLayoutMeasured = { reportZoneLayout(PlayerZone.TITLE, it) },
            onDragStart = handleDragStart,
            onDragOffset = handleDragOffset,
            onDragEnd = handleDragEnd,
            onDragCancel = handleDragCancel,
            modifier = mod,
        ) {
            TitleTextBlock(
                current = current,
                config = config,
                titleAlign = titleAlign,
                interactive = allowTitleTouch,
                onOpenAlbum = { onOpenAlbum(current) },
                onOpenArtist = { onOpenArtist(current) },
                modifier = Modifier.padding(horizontal = if (titleAlign == PlayerTitleAlign.CENTER) 6.dp else 2.dp, vertical = 2.dp),
            )
        }
    }

    @Composable
    fun renderInlineBadge() {
        if (config.badgePlacement == PlayerBadgePlacement.INLINE) {
            // Sibling editable zone so tapping the inline badge selects Quality badge instead of Title.
            PlayerEditableZone(
                zone = PlayerZone.BADGE,
                isEditing = showZoneEdit,
                selectedZone = selectedZone,
                movable = false,
                onSelect = onSelectZone,
                onZoneLayoutMeasured = { reportZoneLayout(PlayerZone.BADGE, it) },
            ) {
                QualityBadgeView(
                    badge = qualityBadge,
                    track = current,
                    isBitPerfect = isBitPerfect,
                    style = config.badgeStyle,
                    glassMode = glassMode,
                    inlineCompact = true,
                    onClick = { if (showZoneEdit) onSelectZone(PlayerZone.BADGE) else onOpenSignalPath() },
                )
            }
        }
    }

    @Composable
    fun renderIconsContent(standalone: Boolean) {
        QuickIconsPair(
            slot1 = config.actionSlot1,
            slot2 = config.actionSlot2,
            current = current,
            activeOutput = activeOutput,
            repeatMode = repeatMode,
            shuffleEnabled = shuffleEnabled,
            glassMode = glassMode,
            isEditing = showZoneEdit,
            selectedZone = selectedZone,
            spacingDp = if (standalone) 12 else 8,
            onSelectActionsZone = { onSelectZone(PlayerZone.ACTIONS) },
            onZoneLayoutMeasured = { reportZoneLayout(PlayerZone.ACTIONS, it) },
            onDragStart = handleDragStart,
            onDragOffset = handleDragOffset,
            onDragEnd = handleDragEnd,
            onDragCancel = handleDragCancel,
            onTrigger = triggerAction,
        )
    }

    @Composable
    fun renderTitleWithOptionalIcons(iconsFirst: Boolean) {
        if (fadeOutForLyrics <= 0.01f && !showZoneEdit) return
        val align = config.titleAlign
        val isCentered = align == PlayerTitleAlign.CENTER
        val isRight = align == PlayerTitleAlign.RIGHT
        val pairDragged = draggingZone == PlayerZone.TITLE || draggingZone == PlayerZone.ACTIONS
        val pairMod = Modifier
            .then(if (pairDragged) Modifier.zIndex(10f) else Modifier)
            .graphicsLayer {
                val base = if (showZoneEdit) 1f else fadeOutForLyrics
                alpha = if (draggingZone != null && !pairDragged) base * dragDimState.value else base
            }
        if (isCentered) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).then(pairMod),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (iconsFirst) {
                    renderIconsContent(standalone = false)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        renderTitleContent(Modifier.weight(1f, fill = false), titleAlign = align)
                        renderInlineBadge()
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        renderTitleContent(Modifier.weight(1f, fill = false), titleAlign = align)
                        renderInlineBadge()
                    }
                    renderIconsContent(standalone = false)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp).then(pairMod),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (iconsFirst) {
                    renderIconsContent(standalone = false)
                    Spacer(modifier = Modifier.width(10.dp))
                    Row(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isRight) {
                            renderInlineBadge()
                            renderTitleContent(Modifier.weight(1f, fill = false), titleAlign = align)
                        } else {
                            renderTitleContent(Modifier.weight(1f, fill = false), titleAlign = align)
                            renderInlineBadge()
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isRight) {
                            renderInlineBadge()
                            renderTitleContent(Modifier.weight(1f, fill = false), titleAlign = align)
                        } else {
                            renderTitleContent(Modifier.weight(1f, fill = false), titleAlign = align)
                            renderInlineBadge()
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    renderIconsContent(standalone = false)
                }
            }
        }
    }

    @Composable
    fun renderActionsAndBadgeRow() {
        if (fadeOutForLyrics <= 0.01f && !showZoneEdit) return
        val pairDragged = draggingZone == PlayerZone.ACTIONS || draggingZone == PlayerZone.BADGE
        val pairMod = Modifier
            .then(if (pairDragged) Modifier.zIndex(10f) else Modifier)
            .graphicsLayer {
                val base = if (showZoneEdit) 1f else fadeOutForLyrics
                alpha = if (draggingZone != null && !pairDragged) base * dragDimState.value else base
            }
        val iconsOnLeft = config.actionsAlign == PlayerZoneAlign.LEFT
        Row(
            modifier = Modifier.fillMaxWidth().then(pairMod),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (iconsOnLeft) {
                renderIconsContent(standalone = true)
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
            } else {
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
                renderIconsContent(standalone = true)
            }
        }
    }

    @Composable
    fun renderZone(zone: PlayerZone) {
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
                        renderTitleContent(Modifier.weight(1f, fill = false), titleAlign = align)
                    } else {
                        renderTitleContent(Modifier.weight(1f, fill = align == PlayerTitleAlign.LEFT), titleAlign = align)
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
                    renderIconsContent(standalone = true)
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

    // Clip to bounds so zooming/panning in Edit mode never overlaps the top bar.
    Box(
        modifier = modifier
            .fillMaxSize()
            .then(if (isEditing) Modifier.clipToBounds() else Modifier)
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInWindow()
                onBodyViewportMeasured(bounds.width, bounds.height, bounds.top)
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (isEditing) {
                        transformOrigin = TransformOrigin(0f, 0f)
                        val z = cameraZoomProvider()
                        scaleX = z
                        scaleY = z
                        translationX = cameraTxProvider()
                        translationY = cameraTyProvider()
                    }
                }
                .onGloballyPositioned { coords -> contentRootCoords = coords }
                .drawWithContent {
                    drawContent()
                    // Single clean horizontal drop-slot line shown while dragging vertically.
                    val dragged = draggingZone
                    val targetIdx = dropTargetVisibleIdx
                    if (dragged != null && targetIdx != null) {
                        val fromIdx = visibleOrder.indexOf(dragged)
                        val targetZone = visibleOrder.getOrNull(targetIdx)
                        val targetRect = targetZone?.let { localZoneRects[it] }
                        if (fromIdx >= 0 && targetIdx != fromIdx && targetRect != null) {
                            val lineY = if (targetIdx < fromIdx) targetRect.top - 5.dp.toPx() else targetRect.bottom + 5.dp.toPx()
                            drawRoundRect(
                                color = dropLineColor,
                                topLeft = Offset(28.dp.toPx(), lineY),
                                size = Size(size.width - 56.dp.toPx(), 2.5.dp.toPx()),
                                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                            )
                        }
                    }
                }
                .clickable(
                    interactionSource = null,
                    indication = null,
                    enabled = showZoneEdit && selectedZone != null,
                ) { onSelectZone(null) }
                // Apply horizontal & bottom nav padding inside the camera layer so clipping matches real screen edges.
                .then(
                    if (tabletSplitPreview) {
                        Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    } else {
                        Modifier
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp)
                            .padding(bottom = 32.dp)
                    },
                ),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top stage: Artwork (or compact header + Synced Lyrics smoothly cross-fading in the exact same slot).
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                val artViewAlpha = (1f - lyricsProgress * 1.45f).coerceIn(0f, 1f)
                if (artViewAlpha > 0.01f) {
                    if (isFullBleed) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = artViewAlpha }
                                .then(
                                    if (showZoneEdit) {
                                        Modifier.clickable(interactionSource = null, indication = null) {
                                            onSelectZone(PlayerZone.ARTWORK)
                                        }
                                    } else {
                                        artworkSwipeModifier
                                    },
                                ),
                        )
                    } else {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = 10.dp)
                                .graphicsLayer { alpha = artViewAlpha },
                            contentAlignment = Alignment.Center,
                        ) {
                            val targetSize = (if (isCompact) 216.dp else 312.dp) * config.artworkSizeScale.coerceIn(0.80f, 1.10f)
                            val maxFit = minOf(maxWidth, maxHeight).coerceAtLeast(110.dp)
                            val baseSize = minOf(targetSize, maxFit)
                            PlayerEditableZone(
                                zone = PlayerZone.ARTWORK,
                                isEditing = showZoneEdit,
                                selectedZone = selectedZone,
                                movable = false,
                                onSelect = onSelectZone,
                                onZoneLayoutMeasured = { reportZoneLayout(PlayerZone.ARTWORK, it) },
                            ) {
                                ArtworkHeroCard(
                                    track = current,
                                    imageLoader = imageLoader,
                                    cornerRadius = config.artworkCornerDp.coerceIn(0, 36).dp,
                                    modifier = Modifier
                                        .size(baseSize)
                                        .graphicsLayer {
                                            val s = artScaleProvider()
                                            val shrink = 1f - 0.14f * lyricsProgress
                                            scaleX = s * shrink
                                            scaleY = s * shrink
                                            translationY = -28.dp.toPx() * lyricsProgress
                                        }
                                        .then(if (!isEditing && !showLyrics) artworkSwipeModifier else Modifier),
                                )
                            }
                        }
                    }
                }

                if (lyricsProgress > 0.01f) {
                    val headerReveal = ((lyricsProgress - 0.16f) / 0.84f).coerceIn(0f, 1f)
                    val topHeaderAlpha = if (fullscreenLyrics) headerReveal * fullscreenChromeAlpha else headerReveal
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (!fullscreenLyrics || fullscreenChromeAlpha > 0.02f) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, bottom = 10.dp)
                                    .graphicsLayer {
                                        alpha = topHeaderAlpha
                                        translationY = (1f - headerReveal) * (-14).dp.toPx()
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                ArtworkHeroCard(
                                    track = current,
                                    imageLoader = imageLoader,
                                    cornerRadius = 12.dp,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clickable(enabled = showLyrics) {
                                            onExitFullscreen()
                                            onCloseLyrics()
                                        },
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = current.title,
                                        style = AcoustiQTypography.PlayerTitle.copy(fontSize = 16.sp),
                                        color = OverArtPrimary,
                                        maxLines = 1,
                                        modifier = Modifier.basicMarquee(initialDelayMillis = 2_500, repeatDelayMillis = 4_000),
                                    )
                                    Text(
                                        text = current.artist,
                                        style = AcoustiQTypography.PlayerSubtitle.copy(fontSize = 13.sp),
                                        color = OverArtSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                PlayerGlassCircleButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onExitFullscreen()
                                        onCloseLyrics()
                                    },
                                    glassMode = glassMode,
                                    enabled = showLyrics && (!fullscreenLyrics || fullscreenChromeAlpha > 0.3f),
                                    tintColor = Color.White.copy(alpha = 0.22f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Close Lyrics",
                                        tint = OverArtPrimary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .graphicsLayer {
                                    alpha = headerReveal
                                    translationY = (1f - headerReveal) * 20.dp.toPx()
                                },
                        ) {
                            CompositionLocalProvider(LocalAcoustiQColors provides overArtColors) {
                                SyncedLyricsPanel(
                                    trackKey = current.id,
                                    document = lyricsDoc,
                                    snapshotFlow = controller.snapshot,
                                    pendingRestorePositionMs = controller.pendingRestorePositionMs,
                                    isPlaying = isPlaying,
                                    isActive = showLyrics,
                                    isFullscreen = fullscreenLyrics,
                                    lyricsOffsetMs = lyricsOffsetMs,
                                    fontScale = appearance.lyricsFontScale,
                                    centered = appearance.lyricsCentered,
                                    lyricsStyle = appearance.lyricsStyle,
                                    onSeek = { controller.seekTo(it) },
                                    onTapStage = onTapLyricsStage,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }

            // Bottom stack stays continuously mounted — zero unmount, zero jump between Artwork and Lyrics.
            val normalChromeAlpha = (1f - fullscreenProgress / 0.42f).coerceIn(0f, 1f)
            val lyricsChromeAlpha = if (fullscreenLyrics) fullscreenChromeAlpha else 1f
            val controlsAlpha = if (fullscreenProgress > 0.45f) lyricsChromeAlpha else normalChromeAlpha

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = controlsAlpha },
                verticalArrangement = Arrangement.spacedBy(config.rowSpacingDp.coerceIn(4, 18).dp),
            ) {
                if (fullscreenProgress > 0.45f) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(config.seekbarTimeGapDp.coerceIn(0, 14).dp),
                    ) {
                        CustomSeekbarRow(
                            snapshotFlow = controller.snapshot,
                            pendingRestoreFlow = controller.pendingRestorePositionMs,
                            fallbackDurationMs = durationMs,
                            seekbarStyle = config.seekbarStyle,
                            onSeek = { if (!fullscreenLyrics || fullscreenChromeAlpha > 0.3f) controller.seekTo(it) },
                        )
                        CustomTimestampsRow(
                            snapshotFlow = controller.snapshot,
                            pendingRestoreFlow = controller.pendingRestorePositionMs,
                            fallbackDurationMs = durationMs,
                            timeMode = config.timeMode,
                        )
                    }
                    FullscreenLyricsControls(
                        isPlaying = isPlaying,
                        enabled = !fullscreenLyrics || fullscreenChromeAlpha > 0.3f,
                        glassMode = glassMode,
                        onOpenLyricsOptions = onOpenLyricsOptions,
                        onPrevious = onPrevious,
                        onTogglePlayPause = onTogglePlayPause,
                        onNext = onNext,
                        onExit = onExitFullscreen,
                    )
                } else {
                    // Fixed slot for Lyrics Fullscreen/Tune decoupled from Quality badge order or visibility.
                    if (lyricsActionsAlpha > 0.01f) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer { alpha = lyricsActionsAlpha },
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LyricsActionButtons(
                                glassMode = glassMode,
                                enabled = showLyrics && hasLyrics && !fullscreenLyrics && lyricsActionsAlpha > 0.5f,
                                onEnterFullscreen = onEnterFullscreen,
                                onOpenLyricsOptions = onOpenLyricsOptions,
                            )
                        }
                    }

                    var i = 0
                    while (i < visibleOrder.size) {
                        val zone = visibleOrder[i]
                        val nextZone = visibleOrder.getOrNull(i + 1)
                        if (config.actionsWithTitle && zone == PlayerZone.TITLE && nextZone == PlayerZone.ACTIONS) {
                            renderTitleWithOptionalIcons(iconsFirst = false)
                            i += 2
                            continue
                        }
                        if (config.actionsWithTitle && zone == PlayerZone.ACTIONS && nextZone == PlayerZone.TITLE) {
                            renderTitleWithOptionalIcons(iconsFirst = true)
                            i += 2
                            continue
                        }
                        val oppositeSides = (config.actionsAlign == PlayerZoneAlign.LEFT && config.badgeAlign == PlayerZoneAlign.RIGHT) ||
                            (config.actionsAlign == PlayerZoneAlign.RIGHT && config.badgeAlign == PlayerZoneAlign.LEFT)
                        if (oppositeSides &&
                            ((zone == PlayerZone.ACTIONS && nextZone == PlayerZone.BADGE) ||
                                (zone == PlayerZone.BADGE && nextZone == PlayerZone.ACTIONS))
                        ) {
                            renderActionsAndBadgeRow()
                            i += 2
                            continue
                        }
                        if (zone == PlayerZone.SEEKBAR && nextZone == PlayerZone.TIMESTAMPS) {
                            val pairDragged = draggingZone == PlayerZone.SEEKBAR || draggingZone == PlayerZone.TIMESTAMPS
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (pairDragged) Modifier.zIndex(10f) else Modifier),
                                verticalArrangement = Arrangement.spacedBy(config.seekbarTimeGapDp.coerceIn(0, 14).dp),
                            ) {
                                renderZone(PlayerZone.SEEKBAR)
                                renderZone(PlayerZone.TIMESTAMPS)
                            }
                            i += 2
                            continue
                        }
                        renderZone(zone)
                        i += 1
                    }
                }
            }
        }

        // Zero-height overlay hint when no zone is selected in Edit mode.
        if (isEditing && !showPresetsTab && selectedZone == null && !showLyrics && !tabletSplitPreview) {
            Text(
                text = "Tap to edit · hold to move",
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                color = OverArtMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun LyricsActionButtons(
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
private fun TitleTextBlock(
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
private fun QuickIconsPair(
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
