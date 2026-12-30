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
    onSearchLyricsOnline: () -> Unit = {},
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
        CustomNowPlayingZone(
            zone = zone,
            controller = controller,
            current = current,
            config = config,
            qualityBadge = qualityBadge,
            activeOutput = activeOutput,
            routeCaption = routeCaption,
            isBitPerfect = isBitPerfect,
            isPlaying = isPlaying,
            durationMs = durationMs,
            shuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode,
            glassMode = glassMode,
            showZoneEdit = showZoneEdit,
            selectedZone = selectedZone,
            controlsInteractive = controlsInteractive,
            fadeOutForLyrics = fadeOutForLyrics,
            haptic = haptic,
            rowDragModifier = rowDragModifier,
            onSelectZone = onSelectZone,
            reportZoneLayout = reportZoneLayout,
            handleDragStart = handleDragStart,
            handleDragOffset = handleDragOffset,
            handleDragEnd = handleDragEnd,
            handleDragCancel = handleDragCancel,
            onOpenSignalPath = onOpenSignalPath,
            onPrevious = onPrevious,
            onTogglePlayPause = onTogglePlayPause,
            onNext = onNext,
            onOpenAudioOutput = onOpenAudioOutput,
            onOpenQueueSheet = onOpenQueueSheet,
            renderTitleContent = { mod, align -> renderTitleContent(mod, align) },
            renderInlineBadge = { renderInlineBadge() },
            renderIconsContent = { standalone -> renderIconsContent(standalone) },
        )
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
                                    onSearchLyricsOnline = onSearchLyricsOnline,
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

