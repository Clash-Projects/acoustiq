package com.clashprojects.acoustiq.ui.components

import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.SyncDisabled
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.NativeAudioEngine
import com.clashprojects.acoustiq.lyrics.LyricLine
import com.clashprojects.acoustiq.lyrics.LyricSpeakerRole
import com.clashprojects.acoustiq.lyrics.LyricWord
import com.clashprojects.acoustiq.lyrics.LyricsDocument
import com.clashprojects.acoustiq.lyrics.LyricsInterlude
import com.clashprojects.acoustiq.ui.chrome.LocalGlassMode
import com.clashprojects.acoustiq.ui.chrome.playerGlassSurface
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

private const val USER_SCROLL_COOLDOWN_VISIBLE_MS = 1_200L
private const val USER_SCROLL_COOLDOWN_FAR_MS = 4_200L
private const val SCROLL_LOOKAHEAD_MS = 320L
private const val LYRIC_ANCHOR_INLINE_FRACTION = 0.18f
private const val LYRIC_ANCHOR_FULLSCREEN_FRACTION = 0.22f
private val LYRIC_SCROLL_EASING = CubicBezierEasing(0.41f, 0f, 0.12f, 0.99f)

private sealed interface LyricsListEntry {
    data class Interlude(val item: LyricsInterlude) : LyricsListEntry
    data class Line(val lineIndex: Int, val line: LyricLine) : LyricsListEntry
}

/**
 * Next-gen local/offline lyrics viewport featuring:
 * - 60fps rate-steered [rememberLyricClock] read strictly in draw/derivedStateOf (zero per-tick recomposition)
 * - Focal-centered smooth scroll with lookahead and staggered domino trail
 * - Genuine user-drag detection (`collectIsDraggedAsState`) with pause-safe auto-scroll guard
 * - Smooth L-to-R feathered sweep across both Word-synced & Line-synced `.lrc` lines
 * - Vertical-wave breathing `•••` instrumental interlude dots
 * - Clear browsing visibility (blur cleared + legible alpha while manually scrolling)
 */
@Composable
fun SyncedLyricsPanel(
    trackKey: Any,
    document: LyricsDocument,
    snapshotFlow: StateFlow<NativeAudioEngine.PlaybackSnapshot>,
    pendingRestorePositionMs: StateFlow<Long>,
    isPlaying: Boolean,
    isActive: Boolean = true,
    isFullscreen: Boolean = false,
    lyricsOffsetMs: Long,
    fontScale: Float = 1.0f,
    centered: Boolean = false,
    lyricsStyle: String = "flow",
    onSeek: (Long) -> Unit,
    onTapStage: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val tapInteraction = remember { MutableInteractionSource() }
    val lyricClock = rememberLyricClock(
        trackKey = trackKey,
        snapshotFlow = snapshotFlow,
        pendingRestorePositionMs = pendingRestorePositionMs,
        lyricsOffsetMs = lyricsOffsetMs,
        active = isActive && document is LyricsDocument.Synced,
    )
    val currentPosMs: () -> Long = remember(lyricClock) { { lyricClock.longValue } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (onTapStage != null) {
                    Modifier.clickable(
                        interactionSource = tapInteraction,
                        indication = null,
                        onClick = onTapStage,
                    )
                } else {
                    Modifier
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (document) {
            is LyricsDocument.Synced -> {
                val hasWordSync = remember(document) { document.lines.any { it.words.isNotEmpty() } }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.85f)),
                    )
                    Text(
                        text = if (hasWordSync) "WORD SYNC" else "LINE SYNC",
                        style = AcoustiQTypography.PlayerSpec.copy(
                            fontSize = 10.sp,
                            letterSpacing = 0.8.sp,
                        ),
                        color = colors.textPrimary,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            is LyricsDocument.Unsynced -> {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SyncDisabled,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "Lyrics not time-synced",
                        style = AcoustiQTypography.PlayerSpec.copy(fontSize = 11.sp),
                        color = colors.textSecondary,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            is LyricsDocument.Empty -> Unit
        }

        when (document) {
            is LyricsDocument.Empty -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.10f))
                                .border(0.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lyrics,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Text(
                            text = "No Embedded Lyrics",
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 18.sp),
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "No Vorbis/ID3/M4A lyrics tags or matching local .lrc/.ttml file found.",
                            style = AcoustiQTypography.RowSubtitle,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            is LyricsDocument.Unsynced -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .lyricsEdgeFadeMask(),
                    contentPadding = PaddingValues(top = 18.dp, bottom = 76.dp, start = 12.dp, end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(document.lines) { _, line ->
                        Text(
                            text = line,
                            style = TextStyle(
                                fontFamily = AcoustiQTypography.SemiBoldFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = (20f * fontScale).sp,
                                lineHeight = (28.5f * fontScale).sp,
                                platformStyle = PlatformTextStyle(includeFontPadding = true),
                            ),
                            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                            color = colors.textPrimary.copy(alpha = 0.90f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            is LyricsDocument.Synced -> {
                val scope = rememberCoroutineScope()
                val listState = rememberLazyListState()
                val entries = remember(document) {
                    buildList {
                        val intro = document.interludes.firstOrNull { it.afterLineIndex == -1 }
                        if (intro != null) add(LyricsListEntry.Interlude(intro))
                        document.lines.forEachIndexed { idx, line ->
                            add(LyricsListEntry.Line(idx, line))
                            val after = document.interludes.firstOrNull { it.afterLineIndex == idx }
                            if (after != null) add(LyricsListEntry.Interlude(after))
                        }
                    }
                }
                val isPlayingState by rememberUpdatedState(isPlaying)
                val activeInterlude by remember(document, lyricClock) {
                    derivedStateOf { document.interludeAt(lyricClock.longValue) }
                }
                val activeLineIdx by remember(document, lyricClock) {
                    derivedStateOf { document.activeLineIndexAt(lyricClock.longValue) }
                }
                val focusEntryIdx by remember(entries, document, lyricClock) {
                    derivedStateOf { resolveFocusEntryIndex(entries, document, lyricClock.longValue) }
                }
                val scrollFocusEntryIdx by remember(entries, document, lyricClock) {
                    derivedStateOf {
                        val lookahead = if (isPlayingState) SCROLL_LOOKAHEAD_MS else 0L
                        resolveFocusEntryIndex(entries, document, lyricClock.longValue + lookahead)
                    }
                }

                // Detect genuine finger drags ONLY — programmatic animateScrollBy/ToItem never trips this.
                val isDragged by listState.interactionSource.collectIsDraggedAsState()
                var userManualScroll by remember(trackKey, document) { mutableStateOf(false) }
                val userFlingActive = remember(trackKey, document) { BooleanArray(1) }

                LaunchedEffect(listState, trackKey, document) {
                    snapshotFlow { isDragged to listState.isScrollInProgress }
                        .collect { (dragged, scrolling) ->
                            if (dragged) {
                                userFlingActive[0] = true
                                userManualScroll = true
                            } else if (!scrolling) {
                                userFlingActive[0] = false
                            }
                        }
                }

                val activeLineOnScreen by remember(focusEntryIdx, listState) {
                    derivedStateOf {
                        listState.layoutInfo.visibleItemsInfo.any { it.index == focusEntryIdx }
                    }
                }

                // Auto-resume after context-aware grace ONLY while playing (paused lyrics stay put).
                LaunchedEffect(userManualScroll, isDragged, isPlaying, activeLineOnScreen, trackKey, document) {
                    if (userManualScroll && !isDragged && isPlaying) {
                        val graceMs = if (activeLineOnScreen) {
                            USER_SCROLL_COOLDOWN_VISIBLE_MS
                        } else {
                            USER_SCROLL_COOLDOWN_FAR_MS
                        }
                        delay(graceMs)
                        if (!isDragged && isPlaying && !userFlingActive[0]) {
                            userManualScroll = false
                        }
                    }
                }

                val anchorFraction = if (isFullscreen) LYRIC_ANCHOR_FULLSCREEN_FRACTION else LYRIC_ANCHOR_INLINE_FRACTION

                // Focal-centered smooth scroll; guarded against paused phantom jumps.
                val lastScrolledEntry = remember(trackKey, document) { intArrayOf(-1) }
                LaunchedEffect(scrollFocusEntryIdx, userManualScroll, isPlaying, isActive, anchorFraction) {
                    if (!isActive || userManualScroll || isDragged || userFlingActive[0]) return@LaunchedEffect
                    if (scrollFocusEntryIdx !in entries.indices) return@LaunchedEffect
                    val isInitialSnap = lastScrolledEntry[0] < 0
                    if (!isPlaying && !isInitialSnap && scrollFocusEntryIdx == lastScrolledEntry[0]) {
                        return@LaunchedEffect
                    }
                    lastScrolledEntry[0] = scrollFocusEntryIdx
                    scrollToFocalAnchor(
                        listState = listState,
                        targetIndex = scrollFocusEntryIdx,
                        anchorFraction = anchorFraction,
                        immediate = isInitialSnap,
                    )
                }

                val isFocusAboveViewport by remember(focusEntryIdx, listState, anchorFraction) {
                    derivedStateOf {
                        val layoutInfo = listState.layoutInfo
                        val visible = layoutInfo.visibleItemsInfo
                        if (visible.isEmpty()) return@derivedStateOf false
                        val focalY = (layoutInfo.viewportSize.height * anchorFraction).toInt()
                        val focusItem = visible.firstOrNull { it.index == focusEntryIdx }
                        if (focusItem != null) {
                            focusItem.offset < focalY - 8
                        } else {
                            focusEntryIdx < visible.first().index
                        }
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val topFocusPadding = if (isFullscreen) {
                        (maxHeight * 0.18f).coerceIn(40.dp, 96.dp)
                    } else {
                        (maxHeight * 0.14f).coerceIn(28.dp, 72.dp)
                    }
                    val bottomPadding = (maxHeight * 0.44f).coerceIn(88.dp, 240.dp)

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .lyricsEdgeFadeMask(),
                        contentPadding = PaddingValues(
                            top = topFocusPadding,
                            bottom = bottomPadding,
                            start = 14.dp,
                            end = 14.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        itemsIndexed(
                            items = entries,
                            key = { _, entry ->
                                when (entry) {
                                    is LyricsListEntry.Interlude -> "interlude_${entry.item.afterLineIndex}_${entry.item.startMs}"
                                    is LyricsListEntry.Line -> "line_${entry.lineIndex}_${entry.line.startMs}"
                                }
                            },
                        ) { _, entry ->
                            when (entry) {
                                is LyricsListEntry.Interlude -> {
                                    InterludeDotsRow(
                                        interlude = entry.item,
                                        currentPosMs = currentPosMs,
                                        isActive = activeInterlude == entry.item,
                                        centered = centered,
                                    )
                                }

                                is LyricsListEntry.Line -> {
                                    val isInterludeActiveHere = activeInterlude != null
                                    val isActivelySung by remember(entry.lineIndex, entry.line, lyricClock, isInterludeActiveHere, activeLineIdx) {
                                        derivedStateOf {
                                            !isInterludeActiveHere &&
                                                (entry.lineIndex == activeLineIdx || document.isLineActivelySungAt(entry.lineIndex, lyricClock.longValue)) &&
                                                lyricClock.longValue < entry.line.endMs
                                        }
                                    }
                                    val isPast = if (isInterludeActiveHere) {
                                        entry.lineIndex <= activeInterlude!!.afterLineIndex
                                    } else {
                                        activeLineIdx >= 0 && entry.lineIndex < activeLineIdx && !isActivelySung
                                    }
                                    val distance = when {
                                        isInterludeActiveHere -> abs(entry.lineIndex - activeInterlude!!.afterLineIndex).coerceAtLeast(1)
                                        activeLineIdx >= 0 -> abs(entry.lineIndex - activeLineIdx)
                                        else -> entry.lineIndex + 1
                                    }
                                    SyncedLyricLineRow(
                                        line = entry.line,
                                        isActive = isActivelySung,
                                        isPast = isPast,
                                        isBrowsing = userManualScroll,
                                        distanceFromActive = distance,
                                        currentPosMs = currentPosMs,
                                        fontScale = fontScale,
                                        centered = centered,
                                        lyricsStyle = lyricsStyle,
                                        onClick = {
                                            userManualScroll = false
                                            val targetSeek = (entry.line.startMs - lyricsOffsetMs).coerceAtLeast(0L)
                                            onSeek(targetSeek)
                                        },
                                    )
                                }
                            }
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = userManualScroll,
                        enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.86f, animationSpec = tween(200)),
                        exit = fadeOut(tween(220)) + scaleOut(targetScale = 0.86f, animationSpec = tween(220)),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 6.dp, bottom = 14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .playerGlassSurface(
                                    shape = CircleShape,
                                    glassMode = LocalGlassMode.current,
                                )
                                .clip(CircleShape)
                                .clickable {
                                    userManualScroll = false
                                    scope.launch {
                                        scrollToFocalAnchor(
                                            listState = listState,
                                            targetIndex = focusEntryIdx,
                                            anchorFraction = anchorFraction,
                                            immediate = false,
                                        )
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isFocusAboveViewport) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                contentDescription = "Resume Sync",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun resolveFocusEntryIndex(
    entries: List<LyricsListEntry>,
    document: LyricsDocument.Synced,
    posMs: Long,
): Int {
    val interlude = document.interludeAt(posMs)
    val lineIdx = document.activeLineIndexAt(posMs)
    return when {
        interlude != null -> entries.indexOfFirst {
            it is LyricsListEntry.Interlude && it.item == interlude
        }
        lineIdx >= 0 -> entries.indexOfFirst {
            it is LyricsListEntry.Line && it.lineIndex == lineIdx
        }
        else -> 0
    }.coerceAtLeast(0)
}

private suspend fun scrollToFocalAnchor(
    listState: androidx.compose.foundation.lazy.LazyListState,
    targetIndex: Int,
    anchorFraction: Float,
    immediate: Boolean,
) {
    runCatching {
        val layoutInfo = listState.layoutInfo
        val viewportHeight = layoutInfo.viewportSize.height
        val targetY = if (viewportHeight > 0) (viewportHeight * anchorFraction).toInt() else 0
        if (immediate) {
            listState.scrollToItem(targetIndex, scrollOffset = -targetY)
            return
        }
        val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
        if (visibleItem != null && viewportHeight > 0) {
            val delta = (visibleItem.offset - targetY).toFloat()
            if (abs(delta) > 2f) {
                val durationMs = (380 + (abs(delta) * 0.45f).toInt()).coerceIn(380, 620)
                listState.animateScrollBy(
                    value = delta,
                    animationSpec = tween(durationMillis = durationMs, easing = LYRIC_SCROLL_EASING),
                )
            }
            return
        }

        val visibleList = layoutInfo.visibleItemsInfo
        val firstVisible = visibleList.firstOrNull()
        val indexDelta = if (firstVisible != null) targetIndex - firstVisible.index else Int.MAX_VALUE
        if (firstVisible != null && viewportHeight > 0 && abs(indexDelta) <= 12) {
            val avgStepPx = if (visibleList.size >= 2) {
                val spanPx = visibleList.last().offset - firstVisible.offset
                (spanPx.toFloat() / (visibleList.size - 1)).coerceAtLeast(48f)
            } else {
                104f
            }
            val estimatedDelta = (firstVisible.offset + indexDelta * avgStepPx) - targetY
            listState.animateScrollBy(
                value = estimatedDelta,
                animationSpec = tween(durationMillis = 580, easing = LYRIC_SCROLL_EASING),
            )
            val landed = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
            if (landed != null) {
                val fineDelta = (landed.offset - targetY).toFloat()
                if (abs(fineDelta) > 4f) {
                    listState.animateScrollBy(
                        value = fineDelta,
                        animationSpec = tween(durationMillis = 220, easing = LYRIC_SCROLL_EASING),
                    )
                }
                return
            }
        }

        listState.animateScrollToItem(targetIndex, scrollOffset = -targetY)
        val settled = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
        if (settled != null && viewportHeight > 0) {
            val delta = (settled.offset - targetY).toFloat()
            if (abs(delta) > 4f) {
                listState.animateScrollBy(
                    value = delta,
                    animationSpec = tween(durationMillis = 240, easing = LYRIC_SCROLL_EASING),
                )
            }
        }
    }
}

private fun Modifier.lyricsEdgeFadeMask(): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val h = size.height.coerceAtLeast(1f)
        val topStop = (24.dp.toPx() / h).coerceIn(0.01f, 0.14f)
        val bottomStop = (1f - (52.dp.toPx() / h)).coerceIn(topStop + 0.10f, 0.99f)
        drawRect(
            brush = Brush.verticalGradient(
                0.00f to Color.Transparent,
                topStop to Color.Black,
                bottomStop to Color.Black,
                1.00f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Old AcoustiQ / Beautiful-Lyrics 0->1 pause-duration dot timeline driven at 60fps
 * strictly by playback progress across the interlude span (freezes automatically when paused).
 */
@Composable
private fun InterludeDotsRow(
    interlude: LyricsInterlude,
    currentPosMs: () -> Long,
    isActive: Boolean,
    centered: Boolean,
) {
    AnimatedVisibility(
        visible = isActive,
        enter = expandVertically(
            expandFrom = Alignment.CenterVertically,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 320f),
        ) + fadeIn(tween(260)),
        exit = shrinkVertically(
            shrinkTowards = Alignment.CenterVertically,
            animationSpec = tween(260),
        ) + fadeOut(tween(220)),
    ) {
        val span = (interlude.endMs - interlude.startMs).coerceAtLeast(1L)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart,
        ) {
            Canvas(
                modifier = Modifier
                    .size(width = 68.dp, height = 34.dp),
            ) {
                val pos = currentPosMs()
                val elapsedMs = (pos - interlude.startMs).coerceAtLeast(0L)
                val timeScale = (elapsedMs.toFloat() / span.toFloat()).coerceIn(0f, 1f)
                val elapsedSec = elapsedMs / 1000.0

                val dotCount = 3
                val dotStep = 0.925f / dotCount
                val baseR = 5.2.dp.toPx()
                val dotSize = baseR * 2f
                val stride = 19.dp.toPx()

                // Playback-driven gentle breath (2.25s cycle) + pre-vocal swell & fade in final 7.5%
                var groupScale = 1.0f + 0.045f * sin(elapsedSec * PI / 1.125).toFloat()
                var groupAlpha = 1.0f
                if (timeScale > 0.925f) {
                    val tail = ((timeScale - 0.925f) / 0.075f).coerceIn(0f, 1f)
                    groupScale += 0.08f * sin(tail * PI * 0.65).toFloat()
                    if (tail > 0.78f) {
                        groupAlpha = 1.0f - smoothstep(0.78f, 1.0f, tail) * 0.65f
                    }
                }

                val centerY = size.height * 0.56f
                val totalDotsWidth = (dotCount - 1) * stride
                val startX = if (centered) (size.width - totalDotsWidth) * 0.5f else baseR * 1.4f

                for (i in 0 until dotCount) {
                    val dotStart = i * dotStep
                    val t = ((timeScale - dotStart) / dotStep).coerceIn(0f, 1f)

                    val yFactor = when {
                        t <= 0f -> 0.125f
                        t < 0.52f -> 0.125f + (-0.42f - 0.125f) * smoothstep(0f, 0.52f, t)
                        else -> -0.42f + (0f - (-0.42f)) * smoothstep(0.52f, 1f, t)
                    }
                    val dotScale = if (t < 0.65f) {
                        0.76f + (1.08f - 0.76f) * smoothstep(0f, 0.65f, t)
                    } else {
                        1.08f + (1.0f - 1.08f) * smoothstep(0.65f, 1f, t)
                    }
                    val dotAlpha = (0.32f + 0.68f * smoothstep(0f, 0.60f, t)) * groupAlpha

                    val dy = dotSize * yFactor
                    val r = baseR * dotScale * groupScale
                    val center = Offset(startX + i * stride, centerY + dy)

                    drawCircle(
                        color = Color.White.copy(alpha = dotAlpha.coerceIn(0f, 1f)),
                        radius = r,
                        center = center,
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncedLyricLineRow(
    line: LyricLine,
    isActive: Boolean,
    isPast: Boolean,
    isBrowsing: Boolean,
    distanceFromActive: Int,
    currentPosMs: () -> Long,
    fontScale: Float,
    centered: Boolean,
    lyricsStyle: String,
    onClick: () -> Unit,
) {
    val baseAlpha by animateFloatAsState(
        targetValue = when {
            isActive -> 1f
            isBrowsing -> 0.82f
            isPast -> when (lyricsStyle) {
                "halo" -> 0.28f
                "flow" -> 0.36f
                else -> 0.42f
            }
            else -> when (lyricsStyle) {
                "halo" -> (0.50f - (distanceFromActive.coerceAtMost(3) * 0.07f))
                "flow" -> (0.60f - (distanceFromActive.coerceAtMost(3) * 0.08f))
                else -> 0.64f
            }
        },
        animationSpec = tween(durationMillis = if (isBrowsing) 200 else 440, easing = LYRIC_SCROLL_EASING),
        label = "lyricLineAlpha",
    )

    // Keep text layout metrics constant across active/inactive states so large font scales
    // never re-wrap lines or cause vertical reflow jumps; scale visually on GPU instead.
    val targetScale = when {
        isActive -> 1.0f
        isBrowsing -> 0.96f
        lyricsStyle == "halo" -> 0.90f
        lyricsStyle == "flow" -> 0.91f
        else -> 0.93f
    }
    val lineScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 360f),
        label = "lyricLineScale",
    )

    val haloBlurDp by animateDpAsState(
        targetValue = when {
            isActive || isBrowsing -> 0.dp
            lyricsStyle == "halo" -> (1.1f + distanceFromActive.coerceAtMost(3) * 0.9f).dp
            lyricsStyle == "flow" && isPast -> 0.9.dp
            else -> 0.dp
        },
        animationSpec = tween(durationMillis = if (isBrowsing) 180 else 520, easing = LYRIC_SCROLL_EASING),
        label = "lyricHaloBlur",
    )

    val align = when {
        centered -> TextAlign.Center
        line.speaker == LyricSpeakerRole.SECONDARY -> TextAlign.End
        else -> TextAlign.Start
    }

    // BlurredEdgeTreatment.Unbounded guarantees Devanagari ascenders/matras never clip into boxes.
    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && haloBlurDp > 0.1.dp) {
        Modifier.blur(haloBlurDp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
    } else {
        Modifier
    }

    // Constant typography metrics across active/inactive prevent line-break jumps at 145% scale;
    // shadow stays null so Devanagari shirorekha never shows a leading radial glow band at sweep edge.
    val primaryTextStyle = TextStyle(
        fontFamily = AcoustiQTypography.DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = (22.5f * fontScale).sp,
        lineHeight = (31.5f * fontScale).sp,
        shadow = null,
        textMotion = TextMotion.Animated,
        platformStyle = PlatformTextStyle(includeFontPadding = true),
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(blurModifier)
            .graphicsLayer {
                scaleX = lineScale
                scaleY = lineScale
                transformOrigin = when (align) {
                    TextAlign.Center -> TransformOrigin(0.5f, 0.5f)
                    TextAlign.End -> TransformOrigin(1f, 0.5f)
                    else -> TransformOrigin(0f, 0.5f)
                }
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        if (isActive) {
            KaraokeSweepText(
                line = line,
                currentPosMs = currentPosMs,
                textStyle = primaryTextStyle,
                textAlign = align,
                litColor = Color.White,
                dimAlpha = 0.38f,
            )
        } else {
            // Render opaque white into an offscreen alpha layer so Devanagari matras/conjuncts never show joint seams.
            Text(
                text = line.text,
                style = primaryTextStyle,
                color = Color.White,
                textAlign = align,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = baseAlpha
                        compositingStrategy = CompositingStrategy.Offscreen
                    },
            )
        }

        if (!line.translation.isNullOrBlank()) {
            val transAlpha = if (isActive) 0.86f else if (isBrowsing) 0.66f else 0.46f
            Text(
                text = line.translation,
                style = TextStyle(
                    fontFamily = AcoustiQTypography.MediumFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = (13.5f * fontScale).sp,
                    lineHeight = (19.5f * fontScale).sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = true),
                ),
                color = Color.White,
                textAlign = align,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .graphicsLayer {
                        alpha = transAlpha
                        compositingStrategy = CompositingStrategy.Offscreen
                    },
            )
        }
    }
}

/**
 * Dual-pass 60fps L-to-R feathered sweep across BOTH word-synced and line-synced `.lrc` lines.
 * Reads [currentPosMs] strictly inside [drawWithContent] using a reusable native [LinearGradient]
 * matrix so zero GC churn and zero composable recomposition occur during playback.
 */
@Composable
private fun KaraokeSweepText(
    line: LyricLine,
    currentPosMs: () -> Long,
    textStyle: TextStyle,
    textAlign: TextAlign,
    litColor: Color,
    dimAlpha: Float,
) {
    val fullText = line.text
    var layoutResult by remember(fullText) { mutableStateOf<TextLayoutResult?>(null) }
    val density = LocalDensity.current
    val baseFeatherPx = remember(density) { with(density) { 26.dp.toPx() } }
    val minWordFeatherPx = remember(density) { with(density) { 14.dp.toPx() } }
    val maxLineFeatherPx = remember(density) { with(density) { 34.dp.toPx() } }

    val wordCharSpans = remember(fullText, line.words) {
        buildList {
            var cursor = 0
            for (word in line.words) {
                val trimmed = word.text.trim()
                if (trimmed.isEmpty()) continue
                val found = fullText.indexOf(trimmed, startIndex = cursor)
                if (found >= 0) {
                    val end = (found + trimmed.length).coerceAtMost(fullText.length)
                    add(Triple(word, found, end))
                    cursor = end
                }
            }
        }
    }

    val maskGradients = remember { KaraokeMaskGradients() }
    // Cover full layer width with CLAMP shader (no clearPaint split) to avoid 1px AA subpixel seams.
    val maskPaint = remember {
        Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
    }
    val gradientBounds = remember { FloatArray(2) { Float.NaN } }
    val gradientRtlState = remember { BooleanArray(2) }

    Box(modifier = Modifier.fillMaxWidth()) {
        // Dim base pass drawn opaque into an offscreen alpha layer to prevent Devanagari joint overdraw seams.
        Text(
            text = fullText,
            style = textStyle.copy(shadow = null),
            color = Color.White,
            textAlign = textAlign,
            onTextLayout = { layoutResult = it },
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = dimAlpha
                    compositingStrategy = CompositingStrategy.Offscreen
                },
        )

        // Bright lit overlay clipped smoothly at 60fps inside drawWithContent
        Text(
            text = fullText,
            style = textStyle,
            color = litColor,
            textAlign = textAlign,
            modifier = Modifier
                .fillMaxWidth()
                .drawWithContent {
                    val layout = layoutResult ?: return@drawWithContent
                    val textLen = layout.layoutInput.text.length
                    if (textLen == 0 || layout.lineCount == 0) return@drawWithContent

                    val pos = currentPosMs()
                    val sweepTarget = computeSweepTarget(
                        layout = layout,
                        fullText = fullText,
                        line = line,
                        wordCharSpans = wordCharSpans,
                        posMs = pos,
                        baseFeatherPx = baseFeatherPx,
                        minWordFeatherPx = minWordFeatherPx,
                        maxLineFeatherPx = maxLineFeatherPx,
                    ) ?: return@drawWithContent

                    if (sweepTarget.fullyLit) {
                        drawContent()
                        return@drawWithContent
                    }

                    val lineIdx = sweepTarget.visualLine.coerceIn(0, layout.lineCount - 1)
                    val isRtl = layout.getParagraphDirection(lineIdx) == ResolvedTextDirection.Rtl
                    val sweepX = sweepTarget.sweepX
                    val feather = sweepTarget.featherPx
                    val canvas = drawContext.canvas.nativeCanvas

                    if (layout.lineCount <= 1) {
                        val top = -size.height
                        val bottom = size.height * 2f
                        val checkpoint = canvas.saveLayer(0f, top, size.width, bottom, null)
                        drawContent()
                        val gradStart = sweepX - feather
                        val gradEnd = sweepX + feather
                        if (gradientBounds[0] != gradStart || gradientBounds[1] != gradEnd ||
                            !gradientRtlState[0] || gradientRtlState[1] != isRtl
                        ) {
                            gradientBounds[0] = gradStart
                            gradientBounds[1] = gradEnd
                            gradientRtlState[0] = true
                            gradientRtlState[1] = isRtl
                            maskPaint.shader = maskGradients.place(rtl = isRtl, gradStart, gradEnd)
                        }
                        canvas.drawRect(0f, top, size.width, bottom, maskPaint)
                        canvas.restoreToCount(checkpoint)
                    } else {
                        val splitTop = if (lineIdx > 0) {
                            (layout.getLineBottom(lineIdx - 1) + layout.getLineTop(lineIdx)) * 0.5f
                        } else {
                            -size.height
                        }
                        val splitBottom = if (lineIdx + 1 < layout.lineCount) {
                            (layout.getLineBottom(lineIdx) + layout.getLineTop(lineIdx + 1)) * 0.5f
                        } else {
                            size.height * 2f
                        }

                        if (lineIdx > 0) {
                            val saved = canvas.save()
                            canvas.clipRect(-size.width, -size.height, size.width * 2f, splitTop)
                            drawContent()
                            canvas.restoreToCount(saved)
                        }

                        val checkpoint = canvas.saveLayer(0f, splitTop, size.width, splitBottom, null)
                        drawContent()
                        val gradStart = sweepX - feather
                        val gradEnd = sweepX + feather
                        if (gradientBounds[0] != gradStart || gradientBounds[1] != gradEnd ||
                            !gradientRtlState[0] || gradientRtlState[1] != isRtl
                        ) {
                            gradientBounds[0] = gradStart
                            gradientBounds[1] = gradEnd
                            gradientRtlState[0] = true
                            gradientRtlState[1] = isRtl
                            maskPaint.shader = maskGradients.place(rtl = isRtl, gradStart, gradEnd)
                        }
                        canvas.drawRect(0f, splitTop, size.width, splitBottom, maskPaint)
                        canvas.restoreToCount(checkpoint)
                    }
                },
        )
    }
}

private data class SweepTarget(
    val fullyLit: Boolean,
    val visualLine: Int,
    val sweepX: Float,
    val featherPx: Float,
)

private fun computeSweepTarget(
    layout: TextLayoutResult,
    fullText: String,
    line: LyricLine,
    wordCharSpans: List<Triple<LyricWord, Int, Int>>,
    posMs: Long,
    baseFeatherPx: Float,
    minWordFeatherPx: Float,
    maxLineFeatherPx: Float,
): SweepTarget? {
    val textLen = fullText.length
    if (textLen == 0) return null

    if (wordCharSpans.isNotEmpty()) {
        val first = wordCharSpans.first().first
        val last = wordCharSpans.last().first
        if (posMs <= first.startMs) return null
        if (posMs >= last.endMs) return SweepTarget(fullyLit = true, visualLine = layout.lineCount - 1, sweepX = 0f, featherPx = 0f)

        var activeWordIdx = -1
        var wordEase = 0f
        for (i in wordCharSpans.indices) {
            val w = wordCharSpans[i].first
            if (posMs < w.startMs) break
            val dur = (w.endMs - w.startMs).coerceAtLeast(80L)
            val linear = ((posMs - w.startMs).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            val eased = 1f - (1f - linear).pow(1.4f)
            activeWordIdx = i
            wordEase = eased
            if (eased < 1f) break
        }
        if (activeWordIdx < 0) return null

        val (_, sCs, sCe) = wordCharSpans[activeWordIdx]
        val startIdx = sCs.coerceIn(0, textLen - 1)
        val lastIdx = (sCe - 1).coerceIn(startIdx, textLen - 1)
        val startLine = layout.getLineForOffset(startIdx)
        val endLine = layout.getLineForOffset(lastIdx)
        if (startLine == endLine) {
            var glyphStart = startIdx
            while (glyphStart < lastIdx && fullText[glyphStart] == ' ') glyphStart++
            val isRtl = layout.getParagraphDirection(startLine) == ResolvedTextDirection.Rtl
            val xs = layout.getHorizontalPosition(glyphStart, true)
            val xe = if (sCe < textLen && layout.getLineForOffset(sCe) == startLine) {
                layout.getHorizontalPosition(sCe, true)
            } else if (isRtl) {
                layout.getLineLeft(startLine)
            } else {
                layout.getLineRight(startLine)
            }
            val feather = (abs(xe - xs) * 0.65f).coerceIn(minWordFeatherPx, baseFeatherPx)
            val startPad = if (activeWordIdx == 0) (if (isRtl) feather * 0.6f else -feather * 0.6f) else 0f
            val endPad = if (activeWordIdx == wordCharSpans.lastIndex) (if (isRtl) -feather * 0.6f else feather * 0.6f) else 0f
            val adjXs = xs + startPad
            val adjXe = xe + endPad
            val sweepX = adjXs + (adjXe - adjXs) * wordEase
            return SweepTarget(fullyLit = false, visualLine = startLine, sweepX = sweepX, featherPx = feather)
        } else {
            val fill = sCs + (sCe - sCs) * wordEase
            val charIdx = fill.toInt().coerceIn(0, textLen - 1)
            val frac = fill - charIdx
            val vLine = layout.getLineForOffset(charIdx)
            val isRtl = layout.getParagraphDirection(vLine) == ResolvedTextDirection.Rtl
            val x0 = layout.getHorizontalPosition(charIdx, true)
            val x1 = if (charIdx + 1 < textLen && layout.getLineForOffset(charIdx + 1) == vLine) {
                layout.getHorizontalPosition(charIdx + 1, true)
            } else if (isRtl) {
                layout.getLineLeft(vLine)
            } else {
                layout.getLineRight(vLine)
            }
            return SweepTarget(fullyLit = false, visualLine = vLine, sweepX = x0 + (x1 - x0) * frac, featherPx = minWordFeatherPx)
        }
    }

    // Line-synced LRC: smooth proportional L-to-R feathered sweep across all visual lines from startMs..endMs.
    val lineSpanMs = (line.endMs - line.startMs).coerceAtLeast(180L)
    if (posMs <= line.startMs) return null
    val linearP = ((posMs - line.startMs).toFloat() / lineSpanMs.toFloat()).coerceIn(0f, 1f)
    if (linearP >= 1f) {
        return SweepTarget(fullyLit = true, visualLine = layout.lineCount - 1, sweepX = 0f, featherPx = 0f)
    }
    val p = 1f - (1f - linearP).pow(1.18f)

    var totalVisualWidth = 0f
    for (v in 0 until layout.lineCount) {
        totalVisualWidth += (layout.getLineRight(v) - layout.getLineLeft(v)).coerceAtLeast(1f)
    }
    val targetTravel = totalVisualWidth * p
    var accum = 0f
    for (v in 0 until layout.lineCount) {
        val left = layout.getLineLeft(v)
        val right = layout.getLineRight(v)
        val width = (right - left).coerceAtLeast(1f)
        if (accum + width >= targetTravel || v == layout.lineCount - 1) {
            val localFrac = ((targetTravel - accum) / width).coerceIn(0f, 1f)
            val isRtl = layout.getParagraphDirection(v) == ResolvedTextDirection.Rtl
            val feather = (width * 0.20f).coerceIn(minWordFeatherPx, maxLineFeatherPx)
            val sweepX = if (isRtl) {
                (right + feather) - (width + 2f * feather) * localFrac
            } else {
                (left - feather) + (width + 2f * feather) * localFrac
            }
            return SweepTarget(fullyLit = false, visualLine = v, sweepX = sweepX, featherPx = feather)
        }
        accum += width
    }
    return null
}

private class KaraokeMaskGradients {
    private val ltr = LinearGradient(
        0f, 0f, 1f, 0f,
        android.graphics.Color.WHITE,
        android.graphics.Color.TRANSPARENT,
        Shader.TileMode.CLAMP,
    )
    private val rtl = LinearGradient(
        0f, 0f, 1f, 0f,
        android.graphics.Color.TRANSPARENT,
        android.graphics.Color.WHITE,
        Shader.TileMode.CLAMP,
    )
    private val matrix = Matrix()

    fun place(rtl: Boolean, xStart: Float, xEnd: Float): Shader {
        val shader = if (rtl) this.rtl else ltr
        matrix.setScale((xEnd - xStart).coerceAtLeast(0.001f), 1f)
        matrix.postTranslate(xStart, 0f)
        shader.setLocalMatrix(matrix)
        return shader
    }
}
