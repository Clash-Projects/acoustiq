package com.clashprojects.acoustiq.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.text.font.FontWeight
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
private val CameraSmoothEasing = Easing { x ->
    val t = x.coerceIn(0f, 1f)
    t * t * t * (t * (t * 6f - 15f) + 10f)
}

@Composable
fun NowPlayingScreen(
    controller: PlaybackController,
    appearance: AppearanceState,
    playerBackdrop: LayerBackdrop? = null,
    startInCustomize: Boolean = false,
    onCustomizeEntered: () -> Unit = {},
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
    var layoutConfig by remember { mutableStateOf(PlayerLayoutPreferences.load(context)) }
    var savedPresets by remember { mutableStateOf(PlayerLayoutPreferences.loadSavedPresets(context)) }
    var activeSavedPresetId by remember { mutableStateOf(PlayerLayoutPreferences.loadActiveSavedPresetId(context)) }
    var customizeMode by remember { mutableStateOf(false) }
    var showPresetsTab by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var selectedZone by remember { mutableStateOf<PlayerZone?>(null) }
    val zoneRects = remember { mutableStateMapOf<PlayerZone, Rect>() }
    var bodyViewportWidth by remember { mutableFloatStateOf(0f) }
    var bodyViewportHeight by remember { mutableFloatStateOf(0f) }
    var bodyWindowTop by remember { mutableFloatStateOf(0f) }
    var sheetTopY by remember { mutableFloatStateOf(0f) }

    fun updateLayout(next: PlayerLayoutConfig, savedPresetId: String? = null) {
        layoutConfig = next
        activeSavedPresetId = savedPresetId
        PlayerLayoutPreferences.save(context, next)
        PlayerLayoutPreferences.setActiveSavedPresetId(context, savedPresetId)
    }

    LaunchedEffect(startInCustomize) {
        if (startInCustomize) {
            fullscreenLyrics = false
            showLyrics = false
            showPresetsTab = false
            selectedZone = null
            layoutConfig = PlayerLayoutPreferences.load(context)
            savedPresets = PlayerLayoutPreferences.loadSavedPresets(context)
            activeSavedPresetId = PlayerLayoutPreferences.loadActiveSavedPresetId(context)
            customizeMode = true
            onCustomizeEntered()
        }
    }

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
            customizeMode && selectedZone != null -> selectedZone = null
            customizeMode -> customizeMode = false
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
    val lyricsProgressState = animateFloatAsState(
        targetValue = if (showLyrics) 1f else 0f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "lyricsMorphProgress",
    )
    val lyricsProgress = lyricsProgressState.value
    val topClearancePx = remember(density) { with(density) { 16.dp.toPx() } }
    val sheetClearancePx = remember(density) { with(density) { 22.dp.toPx() } }
    val minOpenHeightPx = remember(density) { with(density) { 140.dp.toPx() } }
    val activeZoneRect = selectedZone?.let { zoneRects[it] }
    val canCameraFocus = customizeMode && !showPresetsTab && selectedZone != null &&
        !(selectedZone == PlayerZone.ARTWORK && layoutConfig.artworkStyle == PlayerArtworkStyle.FULL_BLEED) &&
        !(selectedZone == PlayerZone.BADGE && layoutConfig.badgePlacement == PlayerBadgePlacement.UNDER_HEADER) &&
        activeZoneRect != null && sheetTopY > 0f && bodyViewportWidth > 0f && bodyViewportHeight > 0f

    // Only zoom small narrow controls so full-width rows never clip or crowd screen edges.
    val targetZoom = if (canCameraFocus) {
        when (selectedZone) {
            PlayerZone.ACTIONS -> 1.20f
            PlayerZone.BADGE -> 1.22f
            else -> 1.0f
        }
    } else {
        1.0f
    }
    val (targetCameraTx, targetCameraTy) = if (canCameraFocus) {
        val sheetLocalTop = (sheetTopY - bodyWindowTop).coerceAtLeast(minOpenHeightPx)
        val openCenterX = bodyViewportWidth * 0.5f
        val openCenterY = (topClearancePx + (sheetLocalTop - sheetClearancePx)) * 0.5f
        val minTx = bodyViewportWidth - bodyViewportWidth * targetZoom
        val tx = (openCenterX - activeZoneRect.center.x * targetZoom).coerceIn(minTx, 0f)
        val centeredTy = openCenterY - activeZoneRect.center.y * targetZoom
        val requiredLiftTy = (sheetLocalTop - sheetClearancePx) - activeZoneRect.bottom * targetZoom
        val ty = if (targetZoom <= 1.001f) {
            requiredLiftTy.coerceAtMost(0f)
        } else {
            minOf(centeredTy, requiredLiftTy).coerceIn(-bodyViewportHeight * 0.95f, 0f)
        }
        tx to ty
    } else {
        0f to 0f
    }
    val cameraZoomState = animateFloatAsState(
        targetValue = targetZoom,
        animationSpec = tween(durationMillis = 360, easing = CameraSmoothEasing),
        label = "cameraZoom",
    )
    val cameraTxState = animateFloatAsState(
        targetValue = targetCameraTx,
        animationSpec = tween(durationMillis = 360, easing = CameraSmoothEasing),
        label = "cameraTx",
    )
    val cameraTyState = animateFloatAsState(
        targetValue = targetCameraTy,
        animationSpec = tween(durationMillis = 360, easing = CameraSmoothEasing),
        label = "cameraTy",
    )
    // Hold animated cover scale as a State<Float> read only inside graphicsLayer so play/pause never recomposes.
    val isFullBleedActive = !widthClass.isTabletOrWide &&
        !showLyrics &&
        layoutConfig.artworkStyle == PlayerArtworkStyle.FULL_BLEED
    val targetArtScale = when {
        isFullBleedActive -> if (isPlaying) 1.05f else 1.0f
        else -> if (isPlaying) 1.0f else 0.94f
    }
    val artScaleState = animateFloatAsState(
        targetValue = targetArtScale,
        animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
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
    val currentCustomizeMode by rememberUpdatedState(customizeMode)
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
                    if (currentIsDismissing || currentCustomizeMode) return@awaitEachGesture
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
                val useFullBleed = !widthClass.isTabletOrWide &&
                    layoutConfig.artworkStyle == PlayerArtworkStyle.FULL_BLEED
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (glassActive) Modifier.layerBackdrop(meshBackdrop) else Modifier),
                ) {
                    when (appearance.playerBackgroundMode) {
                        PlayerBackgroundMode.BLACK -> Box(modifier = Modifier.fillMaxSize().background(Color.Black))
                        PlayerBackgroundMode.WHITE -> Box(modifier = Modifier.fillMaxSize().background(Color.White))
                        PlayerBackgroundMode.ARTWORK -> ArtworkMeshBackdrop(
                            artworkModel = artworkModel,
                            fallbackSeedColor = coverSeed ?: colors.accent,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (useFullBleed) {
                        FullBleedArtworkBackdrop(
                            track = current,
                            imageLoader = imageLoader,
                            isLightBg = isLightPlayerBg,
                            fadeStyle = layoutConfig.fullBleedFade,
                            fadeStrength = layoutConfig.fullBleedFadeStrength,
                            tintColor = coverSeed ?: colors.accent,
                            // Keep the full-height dark scrim pinned; apply camera parallax only to the cover image.
                            artScaleProvider = {
                                artScaleState.value * if (customizeMode) {
                                    1f + (cameraZoomState.value - 1f) * 0.35f
                                } else {
                                    1f
                                }
                            },
                            imageTranslationYProvider = {
                                if (customizeMode) cameraTyState.value * 0.20f else 0f
                            },
                            alphaProvider = { (1f - lyricsProgressState.value).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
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
                            .padding(top = 8.dp),
                    ) {
                    // Option A Top Bar: [ v ] | Now Playing | [ ... ] (swaps cleanly to Customize bar)
                    val topBarHeight = lerp(46.dp, 0.dp, fullscreenProgress)
                    if (topBarHeight > 1.dp) {
                        if (customizeMode) {
                            PlayerCustomizeTopBar(
                                showPresetsTab = showPresetsTab,
                                glassMode = glassMode,
                                canReset = !layoutConfig.sameLayoutAs(PlayerLayoutConfig.Balanced),
                                hiddenZones = PlayerLayoutConfig.hiddenZones(layoutConfig),
                                underHeaderContent = if (layoutConfig.badgePlacement == PlayerBadgePlacement.UNDER_HEADER) {
                                    {
                                        PlayerEditableZone(
                                            zone = PlayerZone.BADGE,
                                            isEditing = !showPresetsTab,
                                            selectedZone = selectedZone,
                                            movable = false,
                                            onSelect = { selectedZone = it },
                                        ) {
                                            QualityBadgeView(
                                                badge = qualityBadge,
                                                track = current,
                                                isBitPerfect = signalPath.verdict == SignalPathVerdict.BIT_PERFECT,
                                                style = layoutConfig.badgeStyle,
                                                glassMode = glassMode,
                                                inlineCompact = true,
                                                onClick = { selectedZone = PlayerZone.BADGE },
                                            )
                                        }
                                    }
                                } else {
                                    null
                                },
                                onRestoreZone = { zone ->
                                    val restored = PlayerLayoutConfig.restoreZone(layoutConfig, zone)
                                    updateLayout(restored)
                                    if (!showPresetsTab) selectedZone = zone
                                },
                                onSelectPresets = {
                                    showPresetsTab = true
                                    selectedZone = null
                                },
                                onSelectEdit = { showPresetsTab = false },
                                onReset = { showResetConfirm = true },
                                onDone = {
                                    customizeMode = false
                                    selectedZone = null
                                },
                                modifier = Modifier
                                    .padding(horizontal = 20.dp)
                                    .then(
                                        if (layoutConfig.badgePlacement == PlayerBadgePlacement.UNDER_HEADER) {
                                            Modifier
                                        } else {
                                            Modifier.height(topBarHeight)
                                        },
                                    ),
                            )
                        } else {
                            PlayerTopBar(
                                sleepTimer = sleepTimer,
                                glassMode = glassMode,
                                onClose = { dismissAnimated() },
                                onOpenSleepTimer = { showSleepTimerSheet = true },
                                onOpenMenu = { showPlayerMenu = true },
                                onMenuPlaced = { moreAnchorBounds = it },
                                underHeaderContent = if (!widthClass.isTabletOrWide && !showLyrics &&
                                    layoutConfig.badgePlacement == PlayerBadgePlacement.UNDER_HEADER
                                ) {
                                    {
                                        QualityBadgeView(
                                            badge = qualityBadge,
                                            track = current,
                                            isBitPerfect = signalPath.verdict == SignalPathVerdict.BIT_PERFECT,
                                            style = layoutConfig.badgeStyle,
                                            glassMode = glassMode,
                                            inlineCompact = true,
                                            onClick = onOpenSignalPath,
                                        )
                                    }
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .padding(horizontal = 20.dp)
                                    .height(topBarHeight)
                                    .alpha(1f - fullscreenProgress),
                            )
                        }
                    }

                    if (widthClass.isTabletOrWide) {
                        // Tablet / Landscape >= 600dp Split Layout: left stays fully uncovered, right hosts Lyrics or Customizer.
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp)
                                .padding(top = 8.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val tabletFullBleed = layoutConfig.artworkStyle == PlayerArtworkStyle.FULL_BLEED
                            Box(
                                modifier = Modifier
                                    .weight(0.46f)
                                    .fillMaxHeight()
                                    .then(
                                        if (tabletFullBleed) {
                                            Modifier.clip(RoundedCornerShape(24.dp))
                                        } else {
                                            Modifier
                                        },
                                    ),
                            ) {
                                if (tabletFullBleed) {
                                    FullBleedArtworkBackdrop(
                                        track = current,
                                        imageLoader = imageLoader,
                                        isLightBg = isLightPlayerBg,
                                        fadeStyle = layoutConfig.fullBleedFade,
                                        fadeStrength = layoutConfig.fullBleedFadeStrength,
                                        tintColor = coverSeed ?: colors.accent,
                                        artScaleProvider = { artScaleState.value },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                CustomNowPlayingPortraitBody(
                                    controller = controller,
                                    current = current,
                                    imageLoader = imageLoader,
                                    config = layoutConfig,
                                    qualityBadge = qualityBadge,
                                    isBitPerfect = signalPath.verdict == SignalPathVerdict.BIT_PERFECT,
                                    activeOutput = activeOutput,
                                    routeCaption = routeCaption,
                                    isPlaying = isPlaying,
                                    durationMs = durationMs,
                                    shuffleEnabled = queueState.shuffleEnabled,
                                    repeatMode = queueState.repeatMode,
                                    glassMode = glassMode,
                                    appearance = appearance,
                                    overArtColors = overArtColors,
                                    lyricsDoc = lyricsDoc,
                                    hasLyrics = false,
                                    lyricsOffsetMs = lyricsOffsetMs,
                                    showLyrics = false,
                                    fullscreenLyrics = false,
                                    fullscreenChromeAlpha = 1f,
                                    lyricsProgressProvider = { 0f },
                                    fullscreenProgressProvider = { 0f },
                                    isEditing = customizeMode,
                                    showPresetsTab = showPresetsTab,
                                    selectedZone = selectedZone,
                                    artScaleProvider = { artScaleState.value },
                                    cameraZoomProvider = { 1f },
                                    cameraTxProvider = { 0f },
                                    cameraTyProvider = { 0f },
                                    artworkSwipeModifier = Modifier.artworkTrackSwipe(
                                        enabled = { !customizeMode && !currentIsDismissing },
                                        swipeThresholdPx = swipeThresholdPx,
                                        dragX = dragX,
                                        dragXRaw = dragXRaw,
                                        isSwipingX = { isSwipingX },
                                        setSwipingX = { isSwipingX = it },
                                        scope = scope,
                                        onSkipNext = onNext,
                                        onSkipPrevious = onPrevious,
                                    ),
                                    onSelectZone = { selectedZone = it },
                                    onBodyViewportMeasured = { _, _, _ -> },
                                    onZoneRectMeasured = { _, _ -> },
                                    onUpdateLayout = { updated -> updateLayout(updated) },
                                    onOpenAlbum = onOpenAlbum,
                                    onOpenArtist = onOpenArtist,
                                    onFlipLyrics = {},
                                    onCloseLyrics = {},
                                    onEnterFullscreen = {},
                                    onExitFullscreen = {},
                                    onTapLyricsStage = {},
                                    onOpenLyricsOptions = { showLyricsOptions = true },
                                    onOpenQueueSheet = onOpenQueueSheet,
                                    onOpenAudioOutput = onOpenAudioOutput,
                                    onOpenSignalPath = onOpenSignalPath,
                                    onOpenSleepTimer = { showSleepTimerSheet = true },
                                    onPrevious = onPrevious,
                                    onTogglePlayPause = onTogglePlayPause,
                                    onNext = onNext,
                                    tabletSplitPreview = true,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(if (tabletFullBleed) Modifier.padding(horizontal = 12.dp, vertical = 8.dp) else Modifier),
                                )
                            }

                            if (customizeMode) {
                                val selectedIdx = selectedZone?.let { layoutConfig.order.indexOf(it) } ?: -1
                                Box(
                                    modifier = Modifier
                                        .weight(0.54f)
                                        .fillMaxHeight(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (!showPresetsTab && selectedZone == null) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                            modifier = Modifier.padding(24.dp),
                                        ) {
                                            Text(
                                                text = "Tap any part of the player on the left to edit it",
                                                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 14.sp),
                                                color = OverArtSecondary,
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(OverArtPrimary)
                                                    .clickable { showPresetsTab = true }
                                                    .padding(horizontal = 18.dp, vertical = 9.dp),
                                            ) {
                                                Text(
                                                    text = "Browse presets",
                                                    style = AcoustiQTypography.RowTitle.copy(fontSize = 13.sp),
                                                    color = if (isLightPlayerBg) Color.White else Color(0xFF0F141C),
                                                )
                                            }
                                        }
                                    } else {
                                        PlayerCustomInspectorSheet(
                                            showPresetsTab = showPresetsTab,
                                            selectedZone = selectedZone,
                                            config = layoutConfig,
                                            savedPresets = savedPresets,
                                            activeSavedPresetId = activeSavedPresetId,
                                            qualityBadge = qualityBadge,
                                            coverTintColor = coverSeed ?: colors.accent,
                                            glassMode = glassMode,
                                            canMoveUp = selectedIdx > 0,
                                            canMoveDown = selectedIdx >= 0 && selectedIdx < layoutConfig.order.lastIndex,
                                            onMoveZone = { zone, dir ->
                                                updateLayout(
                                                    layoutConfig.copy(
                                                        order = PlayerLayoutConfig.moveZone(layoutConfig.order, zone, dir),
                                                    ).asCustom(),
                                                )
                                            },
                                            onApplyPreset = { preset -> updateLayout(PlayerLayoutConfig.forPreset(preset)) },
                                            onApplySavedPreset = { saved -> updateLayout(saved.config.asCustom(), savedPresetId = saved.id) },
                                            onSavePreset = { name ->
                                                val nextList = PlayerLayoutPreferences.savePreset(context, name, layoutConfig)
                                                savedPresets = nextList
                                                activeSavedPresetId = PlayerLayoutPreferences.loadActiveSavedPresetId(context)
                                            },
                                            onDeletePreset = { id ->
                                                savedPresets = PlayerLayoutPreferences.deletePreset(context, id)
                                                activeSavedPresetId = PlayerLayoutPreferences.loadActiveSavedPresetId(context)
                                            },
                                            onUpdateConfig = { updated -> updateLayout(updated) },
                                            onCloseZone = { selectedZone = null },
                                            isEmbeddedPanel = true,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            } else {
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
                        }
                    } else {
                        CustomNowPlayingPortraitBody(
                            controller = controller,
                            current = current,
                            imageLoader = imageLoader,
                            config = layoutConfig,
                            qualityBadge = qualityBadge,
                            isBitPerfect = signalPath.verdict == SignalPathVerdict.BIT_PERFECT,
                            activeOutput = activeOutput,
                            routeCaption = routeCaption,
                            isPlaying = isPlaying,
                            durationMs = durationMs,
                            shuffleEnabled = queueState.shuffleEnabled,
                            repeatMode = queueState.repeatMode,
                            glassMode = glassMode,
                            appearance = appearance,
                            overArtColors = overArtColors,
                            lyricsDoc = lyricsDoc,
                            hasLyrics = hasLyrics,
                            lyricsOffsetMs = lyricsOffsetMs,
                            showLyrics = showLyrics,
                            fullscreenLyrics = fullscreenLyrics,
                            fullscreenChromeAlpha = fullscreenChromeAlpha,
                            lyricsProgressProvider = { lyricsProgressState.value },
                            fullscreenProgressProvider = { fullscreenProgress },
                            isEditing = customizeMode,
                            showPresetsTab = showPresetsTab,
                            selectedZone = selectedZone,
                            artScaleProvider = { artScaleState.value },
                            cameraZoomProvider = { cameraZoomState.value },
                            cameraTxProvider = { cameraTxState.value },
                            cameraTyProvider = { cameraTyState.value },
                            artworkSwipeModifier = Modifier.artworkTrackSwipe(
                                enabled = { !customizeMode && !currentShowLyrics && !currentIsDismissing },
                                swipeThresholdPx = swipeThresholdPx,
                                dragX = dragX,
                                dragXRaw = dragXRaw,
                                isSwipingX = { isSwipingX },
                                setSwipingX = { isSwipingX = it },
                                scope = scope,
                                onSkipNext = onNext,
                                onSkipPrevious = onPrevious,
                            ),
                            onSelectZone = { selectedZone = it },
                            onBodyViewportMeasured = { w, h, top ->
                                bodyViewportWidth = w
                                bodyViewportHeight = h
                                bodyWindowTop = top
                            },
                            onZoneRectMeasured = { zone, rect -> zoneRects[zone] = rect },
                            onUpdateLayout = { updated -> updateLayout(updated) },
                            onOpenAlbum = onOpenAlbum,
                            onOpenArtist = onOpenArtist,
                            onFlipLyrics = {
                                if (!customizeMode) {
                                    if (showLyrics) {
                                        fullscreenLyrics = false
                                        fullscreenChromeVisible = true
                                    }
                                    showLyrics = !showLyrics
                                }
                            },
                            onCloseLyrics = {
                                fullscreenLyrics = false
                                fullscreenChromeVisible = true
                                showLyrics = false
                            },
                            onEnterFullscreen = {
                                fullscreenChromeVisible = true
                                fullscreenLyrics = true
                            },
                            onExitFullscreen = {
                                fullscreenLyrics = false
                                fullscreenChromeVisible = true
                            },
                            onTapLyricsStage = {
                                if (fullscreenLyrics) {
                                    fullscreenChromeVisible = !fullscreenChromeVisible
                                }
                            },
                            onOpenLyricsOptions = { showLyricsOptions = true },
                            onOpenQueueSheet = onOpenQueueSheet,
                            onOpenAudioOutput = onOpenAudioOutput,
                            onOpenSignalPath = onOpenSignalPath,
                            onOpenSleepTimer = { showSleepTimerSheet = true },
                            onPrevious = onPrevious,
                            onTogglePlayPause = onTogglePlayPause,
                            onNext = onNext,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        )
                    }
                    }
                }
            }
        }

        // Rendered as siblings outside overlayBackdrop so all Now Playing popups blur the full player.
            CompositionLocalProvider(
                LocalAppBackdrop provides if (glassActive) overlayBackdrop else null,
                LocalPlayerIsLightBg provides isLightPlayerBg,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Dismiss open sheet when tapping outside it so clicks never fall through to hidden items.
                    val customSheetOpen = customizeMode && !widthClass.isTabletOrWide && !showLyrics &&
                        (showPresetsTab || selectedZone != null)
                    if (customSheetOpen) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(interactionSource = null, indication = null) {
                                    if (showPresetsTab) showPresetsTab = false else selectedZone = null
                                },
                        )
                    }
                    AnimatedVisibility(
                        visible = customizeMode && !widthClass.isTabletOrWide && !showLyrics,
                        enter = fadeIn(tween(180)) + slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 2 },
                        exit = fadeOut(tween(150)) + slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { it / 2 },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    ) {
                        val selectedIdx = selectedZone?.let { layoutConfig.order.indexOf(it) } ?: -1
                        PlayerCustomInspectorSheet(
                            showPresetsTab = showPresetsTab,
                            selectedZone = selectedZone,
                            config = layoutConfig,
                            savedPresets = savedPresets,
                            activeSavedPresetId = activeSavedPresetId,
                            qualityBadge = qualityBadge,
                            coverTintColor = coverSeed ?: colors.accent,
                            glassMode = glassMode,
                            canMoveUp = selectedIdx > 0,
                            canMoveDown = selectedIdx >= 0 && selectedIdx < layoutConfig.order.lastIndex,
                            onMoveZone = { zone, dir ->
                                updateLayout(
                                    layoutConfig.copy(
                                        order = PlayerLayoutConfig.moveZone(layoutConfig.order, zone, dir),
                                    ).asCustom(),
                                )
                            },
                            onApplyPreset = { preset -> updateLayout(PlayerLayoutConfig.forPreset(preset)) },
                            onApplySavedPreset = { saved -> updateLayout(saved.config.asCustom(), savedPresetId = saved.id) },
                            onSavePreset = { name ->
                                val nextList = PlayerLayoutPreferences.savePreset(context, name, layoutConfig)
                                savedPresets = nextList
                                activeSavedPresetId = PlayerLayoutPreferences.loadActiveSavedPresetId(context)
                            },
                            onDeletePreset = { id ->
                                savedPresets = PlayerLayoutPreferences.deletePreset(context, id)
                                activeSavedPresetId = PlayerLayoutPreferences.loadActiveSavedPresetId(context)
                            },
                            onUpdateConfig = { updated -> updateLayout(updated) },
                            onCloseZone = { selectedZone = null },
                            onSheetTopMeasured = { top -> sheetTopY = top },
                        )
                    }
                    PlayerMenu(
                        visible = showPlayerMenu,
                        anchor = moreAnchorBounds,
                        sleepTimer = sleepTimer,
                        lyricsOpen = showLyrics,
                        onDismiss = { showPlayerMenu = false },
                        onToggleLyrics = if (!widthClass.isTabletOrWide) {
                            {
                                if (showLyrics) {
                                    fullscreenLyrics = false
                                    fullscreenChromeVisible = true
                                    showLyrics = false
                                } else {
                                    showLyrics = true
                                }
                            }
                        } else {
                            null
                        },
                        onOpenSleepTimer = { showSleepTimerSheet = true },
                        onOpenAudioOutput = onOpenAudioOutput,
                        onOpenSignalPath = onOpenSignalPath,
                        onCustomizePlayer = {
                            fullscreenLyrics = false
                            showLyrics = false
                            showPresetsTab = false
                            selectedZone = null
                            layoutConfig = PlayerLayoutPreferences.load(context)
                            savedPresets = PlayerLayoutPreferences.loadSavedPresets(context)
                            activeSavedPresetId = PlayerLayoutPreferences.loadActiveSavedPresetId(context)
                            customizeMode = true
                        },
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

                    if (showResetConfirm) {
                        val dialogBg = if (isLightPlayerBg) Color.White else Color(0xFF1A1B1F)
                        val dialogFg = if (isLightPlayerBg) Color(0xFF0F141C) else Color.White
                        val dialogSub = dialogFg.copy(alpha = 0.65f)
                        val dangerColor = if (isLightPlayerBg) Color(0xFFB3261E) else Color(0xFFFF6B6B)
                        AlertDialog(
                            onDismissRequest = { showResetConfirm = false },
                            containerColor = dialogBg,
                            title = {
                                Text(
                                    text = "Reset layout?",
                                    style = AcoustiQTypography.RowTitle.copy(fontSize = 16.sp),
                                    color = dialogFg,
                                )
                            },
                            text = {
                                Text(
                                    text = "Put all player items back to the default layout? Saved presets will not be deleted.",
                                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 13.5.sp),
                                    color = dialogSub,
                                )
                            },
                            dismissButton = {
                                TextButton(onClick = { showResetConfirm = false }) {
                                    Text("Cancel", color = dialogSub)
                                }
                            },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        showResetConfirm = false
                                        updateLayout(PlayerLayoutConfig.Balanced)
                                        selectedZone = null
                                    },
                                ) {
                                    Text("Reset", color = dangerColor, fontWeight = FontWeight.SemiBold)
                                }
                            },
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
