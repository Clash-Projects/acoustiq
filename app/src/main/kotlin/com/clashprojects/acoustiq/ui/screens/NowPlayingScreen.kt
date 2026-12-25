package com.clashprojects.acoustiq.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastFirstOrNull
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.lyrics.ContainerLyricsReader
import com.clashprojects.acoustiq.lyrics.LyricsDocument
import com.clashprojects.acoustiq.playback.OutputRoute
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.playback.SignalPathVerdict
import com.clashprojects.acoustiq.ui.chrome.LocalAppBackdrop
import com.clashprojects.acoustiq.ui.chrome.LocalGlassMode
import com.clashprojects.acoustiq.ui.components.AnimatedOverlayPresence
import com.clashprojects.acoustiq.ui.components.ArtworkMeshBackdrop
import com.clashprojects.acoustiq.ui.components.LyricsOptionsDialog
import com.clashprojects.acoustiq.ui.components.SleepTimerSheet
import com.clashprojects.acoustiq.ui.components.SyncedLyricsPanel
import com.clashprojects.acoustiq.ui.components.TrackArtworkLoader
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.theme.AcoustiQIcons
import com.clashprojects.acoustiq.ui.theme.AcoustiQPaletteResolver
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.AppearanceState
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.LocalWindowWidthClass
import com.clashprojects.acoustiq.ui.theme.PlayerBackgroundMode
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SheetMotionEasing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

@Composable
fun NowPlayingScreen(
    controller: PlaybackController,
    appearance: AppearanceState,
    playerBackdrop: LayerBackdrop? = null,
    onChangeLyricsFontScale: (Float) -> Unit,
    onChangeLyricsCentered: (Boolean) -> Unit,
    onChangeLyricsStyle: (String) -> Unit,
    onOpenSignalPath: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenQueueSheet: () -> Unit,
    onOpenTrackOptions: (AudioTrack, Rect?) -> Unit,
    onOpenAlbum: (AudioTrack) -> Unit,
    onOpenArtist: (AudioTrack) -> Unit,
    onClose: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val widthClass = LocalWindowWidthClass.current
    val glassMode = LocalGlassMode.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val imageLoader = remember(context) { TrackArtworkLoader.get(context) }

    val track by controller.currentTrack.collectAsStateWithLifecycle()
    val transportMeta by remember(controller) {
        controller.snapshot
            .map { Triple(it.isPlaying, it.isPaused, it.durationMs) }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(
        initialValue = controller.snapshot.value.let { Triple(it.isPlaying, it.isPaused, it.durationMs) },
    )
    val queueState by controller.queueState.collectAsStateWithLifecycle()
    val signalPath by controller.signalPath.collectAsStateWithLifecycle()
    val activeOutput by controller.activeOutput.collectAsStateWithLifecycle()
    val lyricsOffsetMs by controller.lyricsOffsetMs.collectAsStateWithLifecycle()
    val sleepTimer by controller.sleepTimer.collectAsStateWithLifecycle()

    val current = track
    if (current == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    var lyricsDoc by remember(current.id) { mutableStateOf<LyricsDocument>(LyricsDocument.Empty) }
    var coverSeed by remember(current.id) { mutableStateOf<Color?>(null) }
    var showLyrics by remember { mutableStateOf(false) }
    var fullscreenLyrics by remember { mutableStateOf(false) }
    var fullscreenChromeVisible by remember { mutableStateOf(true) }
    var showLyricsOptions by remember { mutableStateOf(false) }
    var showPlayerMenu by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var moreAnchorBounds by remember { mutableStateOf<Rect?>(null) }

    val view = LocalView.current
    val isLightPlayerBg = appearance.playerBackgroundMode == PlayerBackgroundMode.WHITE
    DisposableEffect(view, colors.isDark, isLightPlayerBg) {
        val window = context.findActivity()?.window
        val controllerCompat = window?.let { WindowCompat.getInsetsController(it, view) }
        controllerCompat?.isAppearanceLightStatusBars = isLightPlayerBg
        controllerCompat?.isAppearanceLightNavigationBars = isLightPlayerBg
        onDispose {
            controllerCompat?.isAppearanceLightStatusBars = !colors.isDark
            controllerCompat?.isAppearanceLightNavigationBars = !colors.isDark
        }
    }

    val hasLyrics = lyricsDoc !is LyricsDocument.Empty
    LaunchedEffect(hasLyrics) {
        if (!hasLyrics && fullscreenLyrics) {
            fullscreenLyrics = false
        }
        if (!hasLyrics && showLyricsOptions) {
            showLyricsOptions = false
        }
    }

    // Auto-hide Fullscreen Lyrics chrome after 3.5s; tapping lyrics reveals controls again.
    LaunchedEffect(fullscreenLyrics, fullscreenChromeVisible, showLyricsOptions) {
        if (!fullscreenLyrics) {
            fullscreenChromeVisible = true
        } else if (fullscreenChromeVisible && !showLyricsOptions) {
            delay(3500L)
            fullscreenChromeVisible = false
        }
    }

    val fullscreenChromeAlpha by animateFloatAsState(
        targetValue = if (!fullscreenLyrics || fullscreenChromeVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "fullscreenChromeAlpha",
    )

    // Finger-tracked vertical sheet motion (enter slide-up + 1:1 drag dismiss + smooth fling exit)
    var containerHeightPx by remember { mutableFloatStateOf(with(density) { 800.dp.toPx() }) }
    val sheetOffsetY = remember { Animatable(with(density) { 780.dp.toPx() }) }
    var warmedUp by remember { mutableStateOf(false) }
    val sheetDragOffsetPx = remember { mutableFloatStateOf(0f) }
    var isSheetDragging by remember { mutableStateOf(false) }
    var sheetSettleJob by remember { mutableStateOf<Job?>(null) }
    var isDismissing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Warm up layout, backdrop layers, and textures for 2 vsync frames before opening.
        withFrameNanos { }
        withFrameNanos { }
        sheetOffsetY.snapTo(containerHeightPx.coerceAtLeast(1f))
        warmedUp = true
        sheetOffsetY.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 340, easing = SheetMotionEasing),
        )
    }

    fun dismissAnimated(startOffsetPx: Float? = null) {
        if (isDismissing) return
        isDismissing = true
        isSheetDragging = false
        sheetSettleJob?.cancel()
        sheetSettleJob = scope.launch {
            try {
                val target = containerHeightPx.coerceAtLeast(1f)
                val from = (startOffsetPx ?: sheetOffsetY.value).coerceAtLeast(0f)
                if (startOffsetPx != null) {
                    sheetOffsetY.snapTo(from)
                }
                val remFrac = ((target - from) / target).coerceIn(0.25f, 1f)
                val durMs = (350f * remFrac).toInt().coerceIn(200, 350)
                sheetOffsetY.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = durMs, easing = SheetMotionEasing),
                )
            } catch (_: CancellationException) {
                // Ensure dismiss still completes if a gesture cancellation interrupts the exit animation.
            } finally {
                isDismissing = false
                onClose()
            }
        }
    }

    BackHandler {
        when {
            showLyricsOptions -> showLyricsOptions = false
            fullscreenLyrics -> fullscreenLyrics = false
            showLyrics -> showLyrics = false
            else -> dismissAnimated()
        }
    }

    LaunchedEffect(current.id) {
        lyricsDoc = ContainerLyricsReader.loadForTrack(context, current)
        coverSeed = withContext(Dispatchers.IO) {
            val bytes = TrackArtworkLoader.extractBytes(context, current.toArtworkModel()) ?: return@withContext null
            val bmp = runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            }.getOrNull()
            val seed = AcoustiQPaletteResolver.extractCoverSeedColor(bmp)
            bmp?.recycle()
            seed
        }
    }

    fun withHaptic(action: () -> Unit): () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        action()
    }
    val onPrevious = withHaptic { controller.skipPrevious() }
    val onTogglePlayPause = withHaptic { controller.togglePlayPause() }
    val onNext = withHaptic { controller.skipNext(userSkipped = true) }

    val isPlaying = transportMeta.first
    val durationMs = transportMeta.third.takeIf { it > 0L } ?: current.durationMs

    val routeCaption = remember(activeOutput) {
        when (activeOutput.route) {
            OutputRoute.SPEAKER -> "Phone Speaker"
            OutputRoute.UNKNOWN -> "Phone Audio"
            else -> activeOutput.label
        }
    }
    val qualityBadge = remember(current.id, current.format, current.sampleRate, current.bitDepth, current.bitrateKbps, signalPath.isUpscaledSuspect) {
        resolvePlayerQualityBadge(current, signalPath.isUpscaledSuspect)
    }

    // Continuous spring morph values so artwork + controls glide smoothly with zero teleportation
    val lyricsProgress by animateFloatAsState(
        targetValue = if (showLyrics) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 340f),
        label = "lyricsMorphProgress",
    )
    val artScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.86f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 210f),
        label = "artScale",
    )
    val fullscreenProgress by animateFloatAsState(
        targetValue = if (showLyrics && fullscreenLyrics && hasLyrics) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 360f),
        label = "fullscreenLyricsProgress",
    )

    val swipeThresholdPx = remember(density) { with(density) { 78.dp.toPx() } }
    val dismissThresholdPx = remember(containerHeightPx) { (containerHeightPx * 0.20f).coerceAtLeast(140f) }
    val dragX = remember { Animatable(0f) }
    val dragXRaw = remember { mutableFloatStateOf(0f) }
    var isSwipingX by remember { mutableStateOf(false) }
    val glassActive = glassMode != GlassMode.OFF
    // Keep meshBackdrop (background only) separate from playerBackdrop (full player content)
    // so neither Now Playing buttons nor outer popups ever recurse on their own backdrop.
    val meshBackdrop = rememberLayerBackdrop()
    val overlayBackdrop = playerBackdrop ?: rememberLayerBackdrop()
    val artworkModel = remember(current.id, current.filePath, current.artworkUri) {
        current.toArtworkModel()
    }
    val maxCornerPx = remember(density) { with(density) { 28.dp.toPx() } }
    val currentIsDismissing by rememberUpdatedState(isDismissing)
    val currentDismissThreshold by rememberUpdatedState(dismissThresholdPx)
    val currentShowLyrics by rememberUpdatedState(showLyrics)
    val overArtColors = remember(colors, isLightPlayerBg) {
        if (isLightPlayerBg) {
            colors.copy(
                isDark = false,
                textPrimary = Color(0xFF0F141C),
                textSecondary = Color(0xFF0F141C).copy(alpha = 0.72f),
                hairline = Color(0xFF0F141C).copy(alpha = 0.14f),
                accent = Color(0xFF0F141C),
                onAccent = Color.White,
            )
        } else {
            colors.copy(
                isDark = true,
                textPrimary = Color.White,
                textSecondary = Color.White.copy(alpha = 0.72f),
                hairline = Color.White.copy(alpha = 0.16f),
                accent = Color.White,
                onAccent = Color(0xFF101114),
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                if (size.height > 0) containerHeightPx = size.height.toFloat()
            }
            .drawBehind {
                val offset = if (isSheetDragging) sheetDragOffsetPx.floatValue else sheetOffsetY.value
                val frac = (offset / containerHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                drawRect(Color.Black.copy(alpha = 0.45f * (1f - frac)))
            }
            .pointerInput(Unit) {
                val velocityTracker = VelocityTracker()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                    if (currentIsDismissing) return@awaitEachGesture
                    velocityTracker.resetTracking()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    var lockedVertical = false
                    var cancelled = false
                    var lastPos = down.position

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.fastFirstOrNull { it.id == down.id }
                        if (change == null) {
                            cancelled = true
                            break
                        }
                        if (change.changedToUpIgnoreConsumed()) {
                            if (lockedVertical) change.consume()
                            break
                        }
                        if (!change.pressed) {
                            cancelled = true
                            break
                        }

                        if (!lockedVertical) {
                            if (change.isConsumed || currentIsDismissing) {
                                return@awaitEachGesture
                            }
                            val moved = change.position - down.position
                            if (moved.getDistance() < viewConfiguration.touchSlop) {
                                lastPos = change.position
                                continue
                            }
                            if (moved.y > 0f && abs(moved.y) > abs(moved.x) * 1.15f) {
                                lockedVertical = true
                                sheetSettleJob?.cancel()
                                sheetDragOffsetPx.floatValue = sheetOffsetY.value
                                isSheetDragging = true
                                change.consume()
                            } else {
                                return@awaitEachGesture
                            }
                        } else {
                            if (currentIsDismissing) break
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val dy = change.position.y - lastPos.y
                            sheetDragOffsetPx.floatValue = (sheetDragOffsetPx.floatValue + dy).coerceAtLeast(0f)
                        }
                        lastPos = change.position
                    }

                    if (!lockedVertical || currentIsDismissing) return@awaitEachGesture
                    val finalOffset = sheetDragOffsetPx.floatValue
                    isSheetDragging = false
                    val vy = velocityTracker.calculateVelocity().y
                    if (!cancelled && (finalOffset > currentDismissThreshold || vy > 950f)) {
                        dismissAnimated(startOffsetPx = finalOffset)
                    } else {
                        sheetSettleJob = scope.launch {
                            sheetOffsetY.snapTo(finalOffset)
                            sheetOffsetY.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.88f, stiffness = 340f),
                            )
                        }
                    }
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val offset = if (isSheetDragging) sheetDragOffsetPx.floatValue else sheetOffsetY.value
                    val frac = (offset / containerHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val cornerPx = maxCornerPx * (frac * 2.5f).coerceIn(0f, 1f)
                    alpha = if (warmedUp) 1f else 0f
                    translationY = offset
                    if (cornerPx > 0.5f) {
                        clip = true
                        shape = RoundedCornerShape(topStart = cornerPx.toDp(), topEnd = cornerPx.toDp())
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (glassActive) Modifier.layerBackdrop(overlayBackdrop) else Modifier),
            ) {
                when (appearance.playerBackgroundMode) {
                PlayerBackgroundMode.BLACK -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .then(if (glassActive) Modifier.layerBackdrop(meshBackdrop) else Modifier),
                )
                PlayerBackgroundMode.WHITE -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White)
                        .then(if (glassActive) Modifier.layerBackdrop(meshBackdrop) else Modifier),
                )
                PlayerBackgroundMode.ARTWORK -> ArtworkMeshBackdrop(
                    artworkModel = artworkModel,
                    fallbackSeedColor = coverSeed ?: colors.accent,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (glassActive) Modifier.layerBackdrop(meshBackdrop) else Modifier),
                )
            }

            CompositionLocalProvider(
                LocalAppBackdrop provides if (glassActive) meshBackdrop else null,
                LocalPlayerIsLightBg provides isLightPlayerBg,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                    ) {
                    // Option A Top Bar: [ v ] | NOW PLAYING | [ ... ] (collapses cleanly in Fullscreen Lyrics)
                    val topBarHeight = lerp(46.dp, 0.dp, fullscreenProgress)
                    if (topBarHeight > 1.dp) {
                        PlayerTopBar(
                            sleepTimer = sleepTimer,
                            glassMode = glassMode,
                            onClose = { dismissAnimated() },
                            onOpenSleepTimer = { showSleepTimerSheet = true },
                            onOpenMenu = { showPlayerMenu = true },
                            onMenuPlaced = { moreAnchorBounds = it },
                            modifier = Modifier
                                .height(topBarHeight)
                                .alpha(1f - fullscreenProgress),
                        )
                    }

                    if (widthClass.isTabletOrWide) {
                        // Tablet / Landscape >= 600dp Split Layout with BoxWithConstraints
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .weight(0.46f)
                                    .fillMaxHeight(),
                            ) {
                                val artMaxHeight = (maxHeight - 252.dp).coerceIn(120.dp, 310.dp)
                                val artSize = minOf(maxWidth * 0.88f, artMaxHeight)

                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    ArtworkHeroCard(
                                        track = current,
                                        imageLoader = imageLoader,
                                        cornerRadius = 20.dp,
                                        modifier = Modifier
                                            .size(artSize)
                                            .artworkTrackSwipe(
                                                enabled = { !currentIsDismissing },
                                                swipeThresholdPx = swipeThresholdPx,
                                                dragX = dragX,
                                                dragXRaw = dragXRaw,
                                                isSwipingX = { isSwipingX },
                                                setSwipingX = { isSwipingX = it },
                                                scope = scope,
                                                onSkipNext = onNext,
                                                onSkipPrevious = onPrevious,
                                            ),
                                    )

                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = current.title,
                                                    style = AcoustiQTypography.PlayerTitle.copy(fontSize = 19.sp),
                                                    color = OverArtPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "${current.artist} · ${current.album}",
                                                    style = AcoustiQTypography.PlayerSubtitle.copy(fontSize = 13.sp),
                                                    color = OverArtSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            AnimatedLikeCircleButton(
                                                isLiked = current.isLiked,
                                                glassMode = glassMode,
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    controller.toggleLikeTrack(current)
                                                },
                                            )
                                        }

                                        TransportAndScrubberSection(
                                            qualityBadge = qualityBadge,
                                            isBitPerfect = signalPath.verdict == SignalPathVerdict.BIT_PERFECT,
                                            snapshotFlow = controller.snapshot,
                                            pendingRestoreFlow = controller.pendingRestorePositionMs,
                                            fallbackDurationMs = durationMs,
                                            isPlaying = isPlaying,
                                            glassMode = glassMode,
                                            lyricsActionsProgress = 0f,
                                            lyricsActionsInteractive = false,
                                            onOpenSignalPath = onOpenSignalPath,
                                            onEnterFullscreen = {},
                                            onOpenLyricsOptions = {},
                                            onSeek = { controller.seekTo(it) },
                                            onPrevious = onPrevious,
                                            onTogglePlayPause = onTogglePlayPause,
                                            onNext = onNext,
                                        )

                                        BalancedPlayerFooter(
                                            activeOutput = activeOutput,
                                            outputCaption = routeCaption,
                                            shuffleEnabled = queueState.shuffleEnabled,
                                            repeatMode = queueState.repeatMode,
                                            glassMode = glassMode,
                                            onToggleShuffle = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                controller.toggleShuffle()
                                            },
                                            onOpenAudioOutput = onOpenAudioOutput,
                                            onOpenQueueSheet = null,
                                            onCycleRepeat = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                controller.cycleRepeatMode()
                                            },
                                        )
                                    }
                                }
                            }

                            TabletPlayerPane(
                                controller = controller,
                                current = current,
                                lyrics = lyricsDoc,
                                appearance = appearance,
                                overArtColors = overArtColors,
                                isPlaying = isPlaying,
                                onOpenLyricsOptions = { showLyricsOptions = true },
                                onOpenSignalPath = onOpenSignalPath,
                                modifier = Modifier
                                    .weight(0.54f)
                                    .fillMaxHeight(),
                            )
                        }
                    } else {
                        // Phone Portrait Layout: Continuous Artwork <-> Lyrics morph with zero teleportation
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        ) {
                            val stageWidth = maxWidth
                            val stageHeight = maxHeight

                            // The title sits right above the controls and the cover takes all the room that is left.
                            val heroMetaY = stageHeight - 58.dp
                            val heroArtSize = minOf(stageWidth, (heroMetaY - 24.dp).coerceAtLeast(150.dp))
                            val miniArtSize = 52.dp

                            val artSize = lerp(heroArtSize, miniArtSize, lyricsProgress)
                            val artCorner = lerp(26.dp, 12.dp, lyricsProgress)
                            val heroArtX = ((stageWidth - heroArtSize) / 2f).coerceAtLeast(0.dp)
                            val heroArtY = ((heroMetaY - heroArtSize) / 2f).coerceAtLeast(0.dp)
                            val artX = lerp(heroArtX, 0.dp, lyricsProgress)
                            val artY = lerp(heroArtY, 4.dp, lyricsProgress)

                            val actionReservedHero = 100.dp
                            val actionReservedLyrics = 48.dp
                            val metaWidthHero = (stageWidth - actionReservedHero).coerceAtLeast(120.dp)
                            val metaWidthLyrics = (stageWidth - miniArtSize - 12.dp - actionReservedLyrics).coerceAtLeast(120.dp)
                            val metaWidth = lerp(metaWidthHero, metaWidthLyrics, lyricsProgress)
                            val metaX = lerp(0.dp, miniArtSize + 12.dp, lyricsProgress)
                            val metaY = lerp(heroMetaY, 8.dp, lyricsProgress)

                            // Single unified artwork card morphing seamlessly between hero square & compact header thumb
                            val topHeaderAlpha = if (fullscreenLyrics) fullscreenChromeAlpha else 1f
                            ArtworkHeroCard(
                                track = current,
                                imageLoader = imageLoader,
                                cornerRadius = artCorner,
                                modifier = Modifier
                                    .offset(x = artX, y = artY)
                                    .size(artSize)
                                    .graphicsLayer {
                                        alpha = if (fullscreenLyrics) fullscreenChromeAlpha else 1f
                                        // Only the large cover shrinks on pause, the small one beside the lyrics does not.
                                        scaleX = artScale + (1f - artScale) * lyricsProgress
                                        scaleY = scaleX
                                    }
                                    .then(
                                        if (!showLyrics) {
                                            Modifier.artworkTrackSwipe(
                                                enabled = { !currentShowLyrics && !currentIsDismissing },
                                                swipeThresholdPx = swipeThresholdPx,
                                                dragX = dragX,
                                                dragXRaw = dragXRaw,
                                                isSwipingX = { isSwipingX },
                                                setSwipingX = { isSwipingX = it },
                                                scope = scope,
                                                onSkipNext = onNext,
                                                onSkipPrevious = onPrevious,
                                            )
                                        } else {
                                            Modifier.clickable {
                                                fullscreenLyrics = false
                                                showLyrics = false
                                            }
                                        },
                                    ),
                            )

                            // Unified Title + Artist block gliding alongside artwork
                            Column(
                                modifier = Modifier
                                    .offset(x = metaX, y = metaY)
                                    .width(metaWidth)
                                    .alpha(if (fullscreenLyrics) fullscreenChromeAlpha else 1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                val titleSp = (24f - (8f * lyricsProgress)).sp
                                val artistSp = (16f - (3f * lyricsProgress)).sp
                                Text(
                                    text = current.title,
                                    style = AcoustiQTypography.PlayerTitle.copy(fontSize = titleSp),
                                    color = OverArtPrimary,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .clickable(
                                            interactionSource = null,
                                            indication = null,
                                            enabled = !showLyrics,
                                            onClickLabel = "Open album",
                                        ) { onOpenAlbum(current) }
                                        .basicMarquee(initialDelayMillis = 2_500, repeatDelayMillis = 4_000),
                                )
                                Text(
                                    text = current.artist,
                                    style = AcoustiQTypography.PlayerSubtitle.copy(fontSize = artistSp),
                                    color = OverArtSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable(
                                        interactionSource = null,
                                        indication = null,
                                        enabled = !showLyrics,
                                        onClickLabel = "Open artist",
                                    ) { onOpenArtist(current) },
                                )
                            }

                            // Equal 38.dp specular glass circles in header: [Heart] + [Quote -> X]
                            // Fullscreen & Tune live cleanly above scrubber when lyrics are open so title keeps full width.
                            val likeWidth by animateDpAsState(
                                targetValue = if (showLyrics) 0.dp else 40.dp,
                                animationSpec = spring(dampingRatio = 0.85f, stiffness = 360f),
                                label = "likeMorphW",
                            )

                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(y = metaY)
                                    .alpha(if (fullscreenLyrics) fullscreenChromeAlpha else 1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (likeWidth > 2.dp) {
                                    Box(
                                        modifier = Modifier
                                            .width(likeWidth)
                                            .alpha((1f - lyricsProgress * 1.35f).coerceIn(0f, 1f)),
                                    ) {
                                        AnimatedLikeCircleButton(
                                            isLiked = current.isLiked,
                                            glassMode = glassMode,
                                            enabled = !showLyrics,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                controller.toggleLikeTrack(current)
                                            },
                                        )
                                    }
                                }

                                // [ " ] morphs cleanly in-place to [ X ] in identical 38.dp glass circle
                                PlayerGlassCircleButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (showLyrics) {
                                            fullscreenLyrics = false
                                            fullscreenChromeVisible = true
                                            showLyrics = false
                                        } else {
                                            showLyrics = true
                                        }
                                    },
                                    glassMode = glassMode,
                                    enabled = !fullscreenLyrics || fullscreenChromeVisible,
                                    tintColor = if (showLyrics) {
                                        Color.White.copy(alpha = 0.22f)
                                    } else {
                                        Color.White.copy(alpha = 0.13f)
                                    },
                                ) {
                                    Icon(
                                        imageVector = AcoustiQIcons.Quote,
                                        contentDescription = "Open Lyrics",
                                        tint = OverArtPrimary,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .alpha((1f - lyricsProgress * 1.8f).coerceIn(0f, 1f)),
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Close Lyrics",
                                        tint = OverArtPrimary,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .alpha(((lyricsProgress - 0.3f) / 0.7f).coerceIn(0f, 1f)),
                                    )
                                }
                            }

                            // Synced Lyrics Viewport fading cleanly below the morphing compact top row
                            if (lyricsProgress > 0.05f) {
                                val topGap = lerp(miniArtSize + 14.dp, 8.dp, fullscreenProgress * (1f - topHeaderAlpha))
                                val lyricsRevealAlpha = ((lyricsProgress - 0.14f) / 0.86f).coerceIn(0f, 1f)
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(top = topGap)
                                        .graphicsLayer {
                                            alpha = lyricsRevealAlpha
                                            translationY = (1f - lyricsRevealAlpha) * 24.dp.toPx()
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
                                            onTapStage = {
                                                if (fullscreenLyrics) {
                                                    fullscreenChromeVisible = !fullscreenChromeVisible
                                                }
                                            },
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }
                        }

                        // Bottom Playback Controls vs Fullscreen Lyrics Controls (non-overlapping fade + slide)
                        val controlsHeight = lerp(266.dp, 128.dp, fullscreenProgress)
                        val lyricsActionsProgress = if (hasLyrics) lyricsProgress else 0f
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(controlsHeight),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            if (fullscreenProgress < 0.45f) {
                                val normalAlpha = (1f - fullscreenProgress / 0.42f).coerceIn(0f, 1f)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            alpha = normalAlpha
                                            translationY = (1f - normalAlpha) * 14.dp.toPx()
                                        },
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    TransportAndScrubberSection(
                                        qualityBadge = qualityBadge,
                                        isBitPerfect = signalPath.verdict == SignalPathVerdict.BIT_PERFECT,
                                        snapshotFlow = controller.snapshot,
                                        pendingRestoreFlow = controller.pendingRestorePositionMs,
                                        fallbackDurationMs = durationMs,
                                        isPlaying = isPlaying,
                                        glassMode = glassMode,
                                        lyricsActionsProgress = lyricsActionsProgress,
                                        lyricsActionsInteractive = showLyrics && hasLyrics && !fullscreenLyrics,
                                        onOpenSignalPath = onOpenSignalPath,
                                        onEnterFullscreen = {
                                            fullscreenChromeVisible = true
                                            fullscreenLyrics = true
                                        },
                                        onOpenLyricsOptions = { showLyricsOptions = true },
                                        onSeek = { controller.seekTo(it) },
                                        onPrevious = onPrevious,
                                        onTogglePlayPause = onTogglePlayPause,
                                        onNext = onNext,
                                    )
                                    BalancedPlayerFooter(
                                        activeOutput = activeOutput,
                                        outputCaption = routeCaption,
                                        shuffleEnabled = queueState.shuffleEnabled,
                                        repeatMode = queueState.repeatMode,
                                        glassMode = glassMode,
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

                            if (fullscreenProgress > 0.42f) {
                                val fsReveal = ((fullscreenProgress - 0.45f) / 0.55f).coerceIn(0f, 1f)
                                val bottomBarAlpha = fsReveal * fullscreenChromeAlpha
                                val chromeInteractive = !fullscreenLyrics || fullscreenChromeVisible
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            alpha = bottomBarAlpha
                                            translationY = (1f - fsReveal) * 14.dp.toPx()
                                        }
                                        .padding(bottom = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ScrubberWithLivePlayback(
                                        snapshotFlow = controller.snapshot,
                                        pendingRestoreFlow = controller.pendingRestorePositionMs,
                                        fallbackDurationMs = durationMs,
                                        onSeek = { if (chromeInteractive) controller.seekTo(it) },
                                    )
                                    FullscreenLyricsControls(
                                        isPlaying = isPlaying,
                                        enabled = chromeInteractive,
                                        glassMode = glassMode,
                                        onOpenLyricsOptions = { showLyricsOptions = true },
                                        onPrevious = onPrevious,
                                        onTogglePlayPause = onTogglePlayPause,
                                        onNext = onNext,
                                        onExit = {
                                            fullscreenLyrics = false
                                            fullscreenChromeVisible = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            }
        }

        // Rendered as siblings outside overlayBackdrop so all Now Playing popups blur the full player.
            CompositionLocalProvider(
                LocalAppBackdrop provides if (glassActive) overlayBackdrop else null,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    PlayerMenu(
                        visible = showPlayerMenu,
                        anchor = moreAnchorBounds,
                        sleepTimer = sleepTimer,
                        onDismiss = { showPlayerMenu = false },
                        onOpenSleepTimer = { showSleepTimerSheet = true },
                        onOpenAudioOutput = onOpenAudioOutput,
                        onOpenSignalPath = onOpenSignalPath,
                        onOpenTrackOptions = { onOpenTrackOptions(current, moreAnchorBounds) },
                    )

                    AnimatedOverlayPresence(visible = showSleepTimerSheet) {
                        SleepTimerSheet(
                            state = sleepTimer,
                            onSelectMinutes = { minutes ->
                                controller.startSleepTimer(minutes * 60_000L)
                            },
                            onSelectEndOfTrack = {
                                controller.startSleepAfterTrack()
                            },
                            onCancelTimer = {
                                controller.cancelSleepTimer()
                            },
                            onDismiss = { showSleepTimerSheet = false },
                        )
                    }

                    AnimatedOverlayPresence(visible = showLyricsOptions) {
                        LyricsOptionsDialog(
                            document = lyricsDoc,
                            fontScale = appearance.lyricsFontScale,
                            centered = appearance.lyricsCentered,
                            lyricsStyle = appearance.lyricsStyle,
                            lyricsOffsetMs = lyricsOffsetMs,
                            onChangeFontScale = onChangeLyricsFontScale,
                            onChangeCentered = onChangeLyricsCentered,
                            onChangeStyle = onChangeLyricsStyle,
                            onAdjustOffset = { controller.adjustLyricsOffsetMs(it) },
                            onResetOffset = { controller.setLyricsOffsetMs(0L) },
                            onExportLrc = {
                                val savedName = exportLyricsToDownloads(context, current, lyricsDoc)
                                val msg = if (savedName != null) "Saved to Downloads/$savedName" else "Nothing to export"
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            },
                            onDismiss = { showLyricsOptions = false },
                        )
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
