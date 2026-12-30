package com.clashprojects.acoustiq.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.NativeAudioEngine
import com.clashprojects.acoustiq.lyrics.LyricLine
import com.clashprojects.acoustiq.lyrics.LyricSpeakerRole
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
internal val LYRIC_SCROLL_EASING = CubicBezierEasing(0.41f, 0f, 0.12f, 0.99f)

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
    onSearchLyricsOnline: (() -> Unit)? = null,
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
        if (!isFullscreen) {
            when (document) {
                is LyricsDocument.Synced -> {
                    val hasWordSync = remember(document) { document.lines.any { it.words.isNotEmpty() } }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (hasWordSync) "Word sync" else "Line sync",
                            style = AcoustiQTypography.DockLabel.copy(
                                fontSize = 11.sp,
                                letterSpacing = 0.3.sp,
                            ),
                            color = colors.textPrimary.copy(alpha = 0.92f),
                            maxLines = 1,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                is LyricsDocument.Unsynced -> {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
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
                            maxLines = 1,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                is LyricsDocument.Empty -> Unit
            }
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
                            text = "No Lyrics",
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 18.sp),
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "No lyrics tags, local .lrc/.ttml file, or saved online lyrics found.",
                            style = AcoustiQTypography.RowSubtitle,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                        if (onSearchLyricsOnline != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .border(0.5.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                                    .clickable(onClick = onSearchLyricsOnline)
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Search lyrics online",
                                    style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                )
                            }
                        }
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
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        itemsIndexed(
                            items = entries,
                            key = { _, entry ->
                                when (entry) {
                                    is LyricsListEntry.Interlude -> "interlude_${entry.item.afterLineIndex}_${entry.item.startMs}"
                                    is LyricsListEntry.Line -> "line_${entry.lineIndex}_${entry.line.startMs}"
                                }
                            },
                        ) { entryIdx, entry ->
                            when (entry) {
                                is LyricsListEntry.Interlude -> {
                                    Box(modifier = Modifier.padding(top = 16.dp)) {
                                        InterludeDotsRow(
                                            interlude = entry.item,
                                            currentPosMs = currentPosMs,
                                            isActive = activeInterlude == entry.item,
                                            centered = centered,
                                        )
                                    }
                                }

                                is LyricsListEntry.Line -> {
                                    val prevEntry = entries.getOrNull(entryIdx - 1)
                                    val compactTop = entry.line.speaker == LyricSpeakerRole.BACKGROUND &&
                                        prevEntry is LyricsListEntry.Line &&
                                        prevEntry.line.speaker != LyricSpeakerRole.BACKGROUND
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
                                        compactTop = compactTop,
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
    val rawLineIdx = document.activeLineIndexAt(posMs)
    // Keep auto-scroll pinned to the main vocal line so short backing ad-libs don't jump the view.
    val lineIdx = if (rawLineIdx > 0 && document.lines[rawLineIdx].speaker == LyricSpeakerRole.BACKGROUND) {
        val prevMain = (rawLineIdx - 1 downTo 0).firstOrNull {
            document.lines[it].speaker != LyricSpeakerRole.BACKGROUND && document.isLineActivelySungAt(it, posMs)
        }
        prevMain ?: rawLineIdx
    } else {
        rawLineIdx
    }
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

