package com.clashprojects.acoustiq.ui.screens

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastFirstOrNull
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.clashprojects.acoustiq.NativeAudioEngine
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.lyrics.ContainerLyricsReader
import com.clashprojects.acoustiq.lyrics.LyricsDocument
import com.clashprojects.acoustiq.playback.ActiveAudioOutput
import com.clashprojects.acoustiq.playback.OutputRoute
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.playback.RepeatMode
import com.clashprojects.acoustiq.playback.SignalPathVerdict
import com.clashprojects.acoustiq.ui.chrome.LocalAppBackdrop
import com.clashprojects.acoustiq.ui.chrome.LocalGlassMode
import com.clashprojects.acoustiq.ui.chrome.TactileScrubber
import com.clashprojects.acoustiq.ui.chrome.formatTimeMmSs
import com.clashprojects.acoustiq.ui.chrome.playerGlassSurface
import com.clashprojects.acoustiq.ui.components.AnchoredFrostPopover
import com.clashprojects.acoustiq.ui.components.AnimatedOverlayPresence
import com.clashprojects.acoustiq.ui.components.ArtworkMeshBackdrop
import com.clashprojects.acoustiq.ui.components.AudioXRayPanel
import com.clashprojects.acoustiq.ui.components.LyricsOptionsDialog
import com.clashprojects.acoustiq.ui.components.PopupMenuActionRow
import com.clashprojects.acoustiq.ui.components.PopupMenuDivider
import com.clashprojects.acoustiq.ui.components.ProvideOverArtPolarity
import com.clashprojects.acoustiq.ui.components.QueueListContent
import com.clashprojects.acoustiq.ui.components.SleepTimerSheet
import com.clashprojects.acoustiq.ui.components.SyncedLyricsPanel
import com.clashprojects.acoustiq.ui.components.TrackArtworkLoader
import com.clashprojects.acoustiq.ui.components.rememberLyricClock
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs

private val SheetMotionEasing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
private val LocalPlayerIsLightBg = androidx.compose.runtime.compositionLocalOf { false }
private val OverArtPrimary: Color
    @Composable get() = if (LocalPlayerIsLightBg.current) Color(0xFF0F141C) else Color.White
private val OverArtSecondary: Color
    @Composable get() = if (LocalPlayerIsLightBg.current) Color(0xFF0F141C).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.72f)
private val OverArtMuted: Color
    @Composable get() = if (LocalPlayerIsLightBg.current) Color(0xFF0F141C).copy(alpha = 0.56f) else Color.White.copy(alpha = 0.54f)
private val OverArtTrackInactive: Color
    @Composable get() = if (LocalPlayerIsLightBg.current) Color(0xFF0F141C).copy(alpha = 0.16f) else Color.White.copy(alpha = 0.24f)
private val LikedRose = Color(0xFFFF4D6D)
private val UpscaleWarningAmber = Color(0xFFFFB74D)

private data class PlayerQualityBadge(
    val glyph: ImageVector,
    val label: String,
    val warningTint: Boolean = false,
)

private enum class TabletRightPane(val label: String) {
    LYRICS("Lyrics"),
    QUEUE("Queue"),
    XRAY("Signal Path"),
}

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
    val xRay by controller.xRayMetrics.collectAsStateWithLifecycle()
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
    var tabletPane by remember { mutableStateOf(TabletRightPane.LYRICS) }

    val view = LocalView.current
    DisposableEffect(view, colors.isDark) {
        val window = context.findActivity()?.window
        val controllerCompat = window?.let { WindowCompat.getInsetsController(it, view) }
        controllerCompat?.isAppearanceLightStatusBars = false
        controllerCompat?.isAppearanceLightNavigationBars = false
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
    val isLightPlayerBg = appearance.playerBackgroundMode == PlayerBackgroundMode.WHITE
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(topBarHeight)
                                .alpha(1f - fullscreenProgress),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PlayerGlassCircleButton(
                                onClick = { dismissAnimated() },
                                glassMode = glassMode,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Close Now Playing",
                                    tint = OverArtPrimary,
                                    modifier = Modifier.size(24.dp),
                                )
                            }

                            if (sleepTimer.isActive) {
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .border(0.5.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                        .clickable { showSleepTimerSheet = true }
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Bedtime,
                                        contentDescription = "Sleep Timer",
                                        tint = OverArtPrimary,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = if (sleepTimer.endOfTrack) "End of track" else formatTimeMmSs(sleepTimer.remainingMs),
                                        style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.sp),
                                        color = OverArtPrimary,
                                        maxLines = 1,
                                    )
                                }
                            } else {
                                Text(
                                    text = "Now Playing",
                                    style = AcoustiQTypography.RowTitle.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = OverArtSecondary,
                                    maxLines = 1,
                                )
                            }

                            PlayerGlassCircleButton(
                                onClick = { showPlayerMenu = true },
                                glassMode = glassMode,
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    moreAnchorBounds = coords.boundsInWindow()
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Player Menu",
                                    tint = OverArtPrimary,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }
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
                                                onSkipNext = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    controller.skipNext(userSkipped = true)
                                                },
                                                onSkipPrevious = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    controller.skipPrevious()
                                                },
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
                                            onPrevious = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                controller.skipPrevious()
                                            },
                                            onTogglePlayPause = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                controller.togglePlayPause()
                                            },
                                            onNext = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                controller.skipNext(userSkipped = true)
                                            },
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

                            Column(
                                modifier = Modifier
                                    .weight(0.54f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .playerGlassSurface(
                                                shape = RoundedCornerShape(12.dp),
                                                glassMode = glassMode,
                                            )
                                            .padding(3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        TabletRightPane.entries.forEach { pane ->
                                            val active = pane == tabletPane
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(9.dp))
                                                    .background(
                                                        if (active) Color.White else Color.Transparent,
                                                    )
                                                    .clickable { tabletPane = pane }
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = pane.label,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (active) Color(0xFF101114) else OverArtSecondary,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                    if (tabletPane == TabletRightPane.LYRICS && hasLyrics) {
                                        PlayerGlassCircleButton(
                                            onClick = { showLyricsOptions = true },
                                            glassMode = glassMode,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tune,
                                                contentDescription = "Lyrics options",
                                                tint = OverArtPrimary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }

                                when (tabletPane) {
                                    TabletRightPane.LYRICS -> CompositionLocalProvider(
                                        LocalAcoustiQColors provides overArtColors,
                                    ) {
                                        SyncedLyricsPanel(
                                            trackKey = current.id,
                                            document = lyricsDoc,
                                            snapshotFlow = controller.snapshot,
                                            pendingRestorePositionMs = controller.pendingRestorePositionMs,
                                            isPlaying = isPlaying,
                                            isActive = tabletPane == TabletRightPane.LYRICS,
                                            isFullscreen = false,
                                            lyricsOffsetMs = lyricsOffsetMs,
                                            fontScale = appearance.lyricsFontScale,
                                            centered = appearance.lyricsCentered,
                                            lyricsStyle = appearance.lyricsStyle,
                                            onSeek = { controller.seekTo(it) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }

                                    TabletRightPane.QUEUE -> QueueListContent(
                                        queueState = queueState,
                                        onJumpToIndex = { controller.jumpToQueueIndex(it) },
                                        onMoveItem = { from, to -> controller.moveQueueTrack(from, to) },
                                        onRemoveItem = { controller.removeQueueTrackAt(it) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(colors.surface.copy(alpha = 0.92f))
                                            .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp)),
                                    )

                                    TabletRightPane.XRAY -> Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        AudioXRayPanel(metrics = xRay)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(colors.surface.copy(alpha = 0.92f))
                                                .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                                                .clickable(onClick = onOpenSignalPath)
                                                .padding(14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column {
                                                Text(
                                                    text = "Signal Path",
                                                    style = AcoustiQTypography.RowTitle,
                                                    color = colors.textPrimary,
                                                )
                                                Text(
                                                    text = signalPath.verdict.label,
                                                    style = AcoustiQTypography.MonoBadge,
                                                    color = if (signalPath.verdict == SignalPathVerdict.BIT_PERFECT) {
                                                        colors.genuineEmerald
                                                    } else {
                                                        colors.accent
                                                    },
                                                )
                                            }
                                            Text(
                                                text = "Inspect >",
                                                style = AcoustiQTypography.MonoBadge,
                                                color = colors.accent,
                                            )
                                        }
                                    }
                                }
                            }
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

                            val maxHeroArt = (stageHeight - 92.dp).coerceAtLeast(150.dp)
                            val heroArtSize = minOf(stageWidth * 0.88f, maxHeroArt)
                            val miniArtSize = 52.dp

                            val artSize = lerp(heroArtSize, miniArtSize, lyricsProgress)
                            val artCorner = lerp(22.dp, 12.dp, lyricsProgress)
                            val heroArtX = ((stageWidth - heroArtSize) / 2f).coerceAtLeast(0.dp)
                            val heroArtY = ((stageHeight - heroArtSize - 76.dp).coerceAtLeast(0.dp)) * 0.42f
                            val artX = lerp(heroArtX, 0.dp, lyricsProgress)
                            val artY = lerp(heroArtY, 4.dp, lyricsProgress)

                            val actionReservedHero = 94.dp
                            val actionReservedLyrics = 48.dp
                            val metaWidthHero = (stageWidth - actionReservedHero).coerceAtLeast(120.dp)
                            val metaWidthLyrics = (stageWidth - miniArtSize - 12.dp - actionReservedLyrics).coerceAtLeast(120.dp)
                            val metaWidth = lerp(metaWidthHero, metaWidthLyrics, lyricsProgress)
                            val metaX = lerp(0.dp, miniArtSize + 12.dp, lyricsProgress)
                            val metaY = lerp(heroArtY + heroArtSize + 18.dp, 8.dp, lyricsProgress)

                            // Single unified artwork card morphing seamlessly between hero square & compact header thumb
                            val topHeaderAlpha = if (fullscreenLyrics) fullscreenChromeAlpha else 1f
                            ArtworkHeroCard(
                                track = current,
                                imageLoader = imageLoader,
                                cornerRadius = artCorner,
                                modifier = Modifier
                                    .offset(x = artX, y = artY)
                                    .size(artSize)
                                    .alpha(if (fullscreenLyrics) fullscreenChromeAlpha else 1f)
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
                                                onSkipNext = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    controller.skipNext(userSkipped = true)
                                                },
                                                onSkipPrevious = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    controller.skipPrevious()
                                                },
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
                                val titleSp = (21f - (5.0f * lyricsProgress)).sp
                                val artistSp = (14.5f - (1.5f * lyricsProgress)).sp
                                Text(
                                    text = current.title,
                                    style = AcoustiQTypography.PlayerTitle.copy(fontSize = titleSp),
                                    color = OverArtPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${current.artist} · ${current.album}",
                                    style = AcoustiQTypography.PlayerSubtitle.copy(fontSize = artistSp),
                                    color = OverArtSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            // Equal 38.dp specular glass circles in header: [Heart] + [Quote -> X]
                            // Fullscreen & Tune live cleanly above scrubber when lyrics are open so title keeps full width.
                            val likeWidth by animateDpAsState(
                                targetValue = if (showLyrics) 0.dp else 38.dp,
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
                        val controlsHeight = lerp(254.dp, 128.dp, fullscreenProgress)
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
                                        onPrevious = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            controller.skipPrevious()
                                        },
                                        onTogglePlayPause = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            controller.togglePlayPause()
                                        },
                                        onNext = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            controller.skipNext(userSkipped = true)
                                        },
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
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        PlayerGlassCircleButton(
                                            onClick = { showLyricsOptions = true },
                                            glassMode = glassMode,
                                            enabled = chromeInteractive,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tune,
                                                contentDescription = "Lyrics Options",
                                                tint = OverArtPrimary,
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .clickable(enabled = chromeInteractive) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        controller.skipPrevious()
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = AcoustiQIcons.SkipPrevious,
                                                    contentDescription = "Previous",
                                                    tint = OverArtPrimary,
                                                    modifier = Modifier.size(25.dp),
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(46.dp)
                                                    .clip(RoundedCornerShape(15.dp))
                                                    .background(Color.White.copy(alpha = 0.92f))
                                                    .clickable(enabled = chromeInteractive) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        controller.togglePlayPause()
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = if (isPlaying) AcoustiQIcons.Pause else AcoustiQIcons.Play,
                                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                                    tint = Color(0xFF101114),
                                                    modifier = Modifier.size(23.dp),
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .clickable(enabled = chromeInteractive) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        controller.skipNext(userSkipped = true)
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = AcoustiQIcons.SkipNext,
                                                    contentDescription = "Next",
                                                    tint = OverArtPrimary,
                                                    modifier = Modifier.size(25.dp),
                                                )
                                            }
                                        }
                                        PlayerGlassCircleButton(
                                            onClick = {
                                                fullscreenLyrics = false
                                                fullscreenChromeVisible = true
                                            },
                                            glassMode = glassMode,
                                            enabled = chromeInteractive,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.FullscreenExit,
                                                contentDescription = "Exit Fullscreen",
                                                tint = OverArtPrimary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                    ProvideOverArtPolarity(
                        overNowPlaying = true,
                        accentPreset = appearance.accentPreset,
                    ) {
                    }
                }
            }
        }

        // Rendered as siblings outside overlayBackdrop so all Now Playing popups blur the full player.
            CompositionLocalProvider(
                LocalAppBackdrop provides if (glassActive) overlayBackdrop else null,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AnimatedOverlayPresence(visible = showPlayerMenu) {
                        val timerSubtitle = when {
                            sleepTimer.isActive && sleepTimer.endOfTrack -> "End of track"
                            sleepTimer.isActive -> formatTimeMmSs(sleepTimer.remainingMs)
                            else -> null
                        }
                        val menuColors = LocalAcoustiQColors.current
                        AnchoredFrostPopover(
                            anchorBoundsInWindow = moreAnchorBounds,
                            onDismiss = { showPlayerMenu = false },
                            width = 228.dp,
                        ) {
                            PopupMenuActionRow(
                                icon = Icons.Rounded.Bedtime,
                                label = "Sleep timer",
                                subtitle = timerSubtitle,
                                tint = if (sleepTimer.isActive) menuColors.accent else null,
                                onClick = {
                                    showPlayerMenu = false
                                    showSleepTimerSheet = true
                                },
                            )
                            PopupMenuActionRow(
                                icon = Icons.Rounded.Headphones,
                                label = "Audio output",
                                onClick = {
                                    showPlayerMenu = false
                                    onOpenAudioOutput()
                                },
                            )
                            PopupMenuActionRow(
                                icon = Icons.Rounded.GraphicEq,
                                label = "Signal path",
                                onClick = {
                                    showPlayerMenu = false
                                    onOpenSignalPath()
                                },
                            )
                            PopupMenuDivider()
                            PopupMenuActionRow(
                                icon = Icons.Rounded.MoreVert,
                                label = "Track options",
                                onClick = {
                                    showPlayerMenu = false
                                    onOpenTrackOptions(current, moreAnchorBounds)
                                },
                            )
                        }
                    }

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

@Composable
private fun PlayerGlassCircleButton(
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
            .size(38.dp)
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
private fun AnimatedLikeCircleButton(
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
private fun ArtworkHeroCard(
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
private fun ScrubberWithLivePlayback(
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
private fun TransportAndScrubberSection(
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

        // Hero 3-control transport: [ Prev ] [ Frosted Alabaster Squircle Play/Pause ] [ Next ]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val prevInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = prevInteraction,
                        indication = null,
                        onClick = onPrevious,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = AcoustiQIcons.SkipPrevious,
                    contentDescription = "Previous",
                    tint = OverArtPrimary,
                    modifier = Modifier.size(32.dp),
                )
            }

            val isLight = LocalPlayerIsLightBg.current
            val playShape = RoundedCornerShape(22.dp)
            val playInteraction = remember { MutableInteractionSource() }
            val playSurfaceColor = if (isLight) {
                if (glassMode != GlassMode.OFF) Color(0xFF0F141C).copy(alpha = 0.92f) else Color(0xFF0F141C)
            } else {
                if (glassMode != GlassMode.OFF) Color.White.copy(alpha = 0.90f) else Color.White
            }
            val playIconTint = if (isLight) Color.White else Color(0xFF101114)
            Box(
                modifier = Modifier
                    .size(width = 78.dp, height = 56.dp)
                    .shadow(
                        elevation = 14.dp,
                        shape = playShape,
                        ambientColor = Color.Black.copy(alpha = if (isLight) 0.16f else 0.30f),
                        spotColor = Color.Black.copy(alpha = if (isLight) 0.22f else 0.36f),
                    )
                    .clip(playShape)
                    .background(playSurfaceColor)
                    .then(
                        if (glassMode != GlassMode.OFF && !isLight) {
                            Modifier.border(0.75.dp, Color.White, playShape)
                        } else {
                            Modifier
                        },
                    )
                    .clickable(
                        interactionSource = playInteraction,
                        indication = null,
                        onClick = onTogglePlayPause,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPlaying) AcoustiQIcons.Pause else AcoustiQIcons.Play,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = playIconTint,
                    modifier = Modifier.size(31.dp),
                )
            }

            val nextInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = nextInteraction,
                        indication = null,
                        onClick = onNext,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = AcoustiQIcons.SkipNext,
                    contentDescription = "Next",
                    tint = OverArtPrimary,
                    modifier = Modifier.size(32.dp),
                )
            }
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
private fun BalancedPlayerFooter(
    activeOutput: ActiveAudioOutput,
    outputCaption: String,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    glassMode: GlassMode,
    onToggleShuffle: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenQueueSheet: (() -> Unit)?,
    onCycleRepeat: () -> Unit,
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

private fun resolvePlayerQualityBadge(
    track: AudioTrack,
    isUpscaledSuspect: Boolean,
): PlayerQualityBadge {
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
            label = "${track.format.label} · Upscaled",
            warningTint = true,
        )
        track.format.isLossless && (track.sampleRate > 48_000 || track.bitDepth > 16) -> PlayerQualityBadge(
            glyph = AcoustiQIcons.QualityHiRes,
            label = "Hi-Res Lossless · $specStr",
        )
        track.format.isLossless -> PlayerQualityBadge(
            glyph = AcoustiQIcons.QualityLossless,
            label = "Lossless · $specStr",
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
                label = label,
            )
        }
    }
}

private fun outputIconFor(activeOutput: ActiveAudioOutput): ImageVector {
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

private fun exportLyricsToDownloads(
    context: Context,
    track: AudioTrack,
    doc: LyricsDocument,
): String? {
    val content = when (doc) {
        is LyricsDocument.Empty -> return null
        is LyricsDocument.Unsynced -> doc.lines.joinToString("\n")
        is LyricsDocument.Synced -> doc.lines.joinToString("\n") { line ->
            val totalMs = line.startMs.coerceAtLeast(0L)
            val mm = totalMs / 60_000L
            val ss = (totalMs % 60_000L) / 1000L
            val cs = (totalMs % 1000L) / 10L
            String.format(Locale.US, "[%02d:%02d.%02d]%s", mm, ss, cs, line.text)
        }
    }.ifBlank { return null }

    val base = "${track.artist} - ${track.title}"
        .replace(Regex("[^A-Za-z0-9._ -]"), "_")
        .take(64)
        .trim()
        .ifEmpty { "lyrics" }
    val fileName = "$base.lrc"

    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return null
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
            }
            fileName
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            dir.mkdirs()
            File(dir, fileName).writeText(content, Charsets.UTF_8)
            fileName
        }
    }.getOrNull()
}

private fun Modifier.artworkTrackSwipe(
    enabled: () -> Boolean,
    swipeThresholdPx: Float,
    dragX: Animatable<Float, *>,
    dragXRaw: MutableFloatState,
    isSwipingX: () -> Boolean,
    setSwipingX: (Boolean) -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
): Modifier = this
    .pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
            if (!enabled()) return@awaitEachGesture
            var lockedHorizontal = false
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
                    if (lockedHorizontal) change.consume()
                    break
                }
                if (!change.pressed) {
                    cancelled = true
                    break
                }
                if (!lockedHorizontal) {
                    if (change.isConsumed || !enabled()) return@awaitEachGesture
                    val moved = change.position - down.position
                    if (moved.getDistance() < viewConfiguration.touchSlop) {
                        lastPos = change.position
                        continue
                    }
                    if (abs(moved.x) > abs(moved.y) * 1.15f) {
                        lockedHorizontal = true
                        dragXRaw.floatValue = dragX.value
                        setSwipingX(true)
                        change.consume()
                    } else {
                        return@awaitEachGesture
                    }
                } else {
                    change.consume()
                    dragXRaw.floatValue += change.position.x - lastPos.x
                }
                lastPos = change.position
            }

            if (!lockedHorizontal) return@awaitEachGesture
            val finalX = dragXRaw.floatValue
            setSwipingX(false)
            scope.launch {
                if (!cancelled) {
                    if (finalX < -swipeThresholdPx) {
                        onSkipNext()
                    } else if (finalX > swipeThresholdPx) {
                        onSkipPrevious()
                    }
                }
                dragX.snapTo(finalX)
                dragX.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 420f))
            }
        }
    }
    .graphicsLayer {
        val x = if (isSwipingX()) dragXRaw.floatValue else dragX.value
        translationX = x * 0.45f
        rotationZ = (x / 140f).coerceIn(-3.5f, 3.5f)
    }

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
