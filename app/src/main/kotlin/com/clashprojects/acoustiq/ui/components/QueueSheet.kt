package com.clashprojects.acoustiq.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.playback.QueueState
import com.clashprojects.acoustiq.playback.RepeatMode
import com.clashprojects.acoustiq.ui.chrome.formatTimeMmSs
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlinx.coroutines.delay

@Composable
fun QueueSheet(
    queueState: QueueState,
    onJumpToIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current

    AcoustiQModalSheet(
        onDismiss = onDismiss,
        maxWidth = 540.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Queue",
                        style = AcoustiQTypography.ScreenTitle.copy(fontSize = 20.sp),
                        color = colors.textPrimary,
                    )
                    val trackWord = if (queueState.items.size == 1) "track" else "tracks"
                    Text(
                        text = if (queueState.shuffleEnabled) {
                            "${queueState.items.size} $trackWord · shuffled order"
                        } else {
                            "${queueState.items.size} $trackWord · drag handle to reorder"
                        },
                        style = AcoustiQTypography.MonoTelemetry,
                        color = colors.textSecondary,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QueueModeTogglePill(
                        icon = Icons.Rounded.Shuffle,
                        label = if (queueState.shuffleEnabled) "Shuffle" else "Shuffle",
                        active = queueState.shuffleEnabled,
                        onClick = onToggleShuffle,
                    )
                    QueueModeTogglePill(
                        icon = if (queueState.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        label = when (queueState.repeatMode) {
                            RepeatMode.OFF -> "Repeat"
                            RepeatMode.ALL -> "All"
                            RepeatMode.ONE -> "One"
                        },
                        active = queueState.repeatMode != RepeatMode.OFF,
                        onClick = onCycleRepeat,
                    )
                }
            }

            QueueListContent(
                queueState = queueState,
                onJumpToIndex = onJumpToIndex,
                onMoveItem = onMoveItem,
                onRemoveItem = onRemoveItem,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.canvas)
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp)),
            )
        }
    }
}

@Composable
fun QueueListContent(
    queueState: QueueState,
    onJumpToIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val imageLoader = remember(context) { TrackArtworkLoader.get(context) }

    if (queueState.items.isEmpty()) {
        Box(
            modifier = modifier.padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Queue is empty",
                style = AcoustiQTypography.RowSubtitle,
                color = colors.textSecondary,
            )
        }
        return
    }

    val orderedIndices = remember(queueState.items, queueState.shuffleEnabled, queueState.shuffleOrder) {
        queueState.effectiveOrder()
    }
    val itemKeys = remember(queueState.items) {
        val seen = HashMap<Long, Int>(queueState.items.size)
        queueState.items.map { item ->
            val count = seen[item.id] ?: 0
            seen[item.id] = count + 1
            "${item.id}#$count"
        }
    }
    val initialScrollPos = remember(orderedIndices, queueState.currentIndex) {
        val pos = orderedIndices.indexOf(queueState.currentIndex)
        (if (pos >= 0) pos - 1 else 0).coerceAtLeast(0)
    }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialScrollPos,
    )

    var localOrder by remember { mutableStateOf<List<Int>?>(null) }
    val displayIndices = localOrder ?: orderedIndices
    val latestOrderedIndices by rememberUpdatedState(orderedIndices)
    val latestItemKeys by rememberUpdatedState(itemKeys)
    val latestShuffleEnabled by rememberUpdatedState(queueState.shuffleEnabled)

    val handleHitWidthPx = remember(density) { with(density) { 48.dp.toPx() } }
    val edgeZonePx = remember(density) { with(density) { 34.dp.toPx() } }
    val maxScrollStepPx = remember(density) { with(density) { 4.dp.toPx() } }

    val dragState = remember(listState, edgeZonePx, maxScrollStepPx) {
        QueueDragDropState(
            listState = listState,
            edgeZonePx = edgeZonePx,
            maxScrollStepPx = maxScrollStepPx,
            getLocalOrder = { localOrder },
            getKeyForActualIndex = { idx -> latestItemKeys[idx] },
            onBeginLocalOrder = { localOrder = latestOrderedIndices },
            onLocalSwap = { from, to ->
                val cur = localOrder?.toMutableList() ?: return@QueueDragDropState
                if (from in cur.indices && to in cur.indices && from != to) {
                    val item = cur.removeAt(from)
                    cur.add(to, item)
                    localOrder = cur
                }
            },
            onCommitMove = { startPos, endPos ->
                localOrder = null
                if (startPos >= 0 && endPos >= 0 && startPos != endPos) {
                    onMoveItem(startPos, endPos)
                }
            },
            onHapticStart = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
            onHapticSwap = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
        )
    }

    // Continuous 16ms frame loop while dragging; uses requestScrollToItem during swaps so scrollBy never gets cancelled.
    LaunchedEffect(dragState.draggingItemKey) {
        val activeKey = dragState.draggingItemKey ?: return@LaunchedEffect
        while (dragState.draggingItemKey == activeKey) {
            val step = dragState.computeOverscroll()
            if (step != 0f) {
                val scrolled = listState.scrollBy(step)
                if (scrolled != 0f) {
                    dragState.checkForSwap()
                }
            }
            delay(16L)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (latestShuffleEnabled || down.position.x > handleHitWidthPx) {
                    return@awaitEachGesture
                }
                val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                    down.position.y >= info.offset && down.position.y <= info.offset + info.size
                } ?: return@awaitEachGesture

                val startOrder = latestOrderedIndices
                if (hit.index !in startOrder.indices) return@awaitEachGesture
                val activeKey = latestItemKeys[startOrder[hit.index]]

                down.consume()
                dragState.onDragStart(hit, activeKey)

                var prevY = down.position.y
                while (true) {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        change.consume()
                        break
                    }
                    val dy = change.position.y - prevY
                    prevY = change.position.y
                    change.consume()
                    dragState.onDrag(dy)
                }
                dragState.onDragFinish()
            }
        },
        userScrollEnabled = dragState.draggingItemKey == null,
    ) {
        itemsIndexed(displayIndices, key = { _, actualIdx -> itemKeys[actualIdx] }) { pos, actualIdx ->
            val itemKey = itemKeys[actualIdx]
            val track = queueState.items[actualIdx]
            val isCurrent = actualIdx == queueState.currentIndex
            val isDragging = !queueState.shuffleEnabled && itemKey == dragState.draggingItemKey

            QueueTrackRow(
                pos = pos,
                track = track,
                showDragHandle = !queueState.shuffleEnabled,
                isCurrent = isCurrent,
                isDragging = isDragging,
                showDivider = pos < displayIndices.lastIndex,
                imageLoader = imageLoader,
                dragTranslationProvider = { dragState.draggingItemOffset },
                onClick = { if (dragState.draggingItemKey == null) onJumpToIndex(actualIdx) },
                onRemove = { onRemoveItem(actualIdx) },
            )
        }
    }
}

@Composable
private fun QueueTrackRow(
    pos: Int,
    track: AudioTrack,
    showDragHandle: Boolean,
    isCurrent: Boolean,
    isDragging: Boolean,
    showDivider: Boolean,
    imageLoader: coil.ImageLoader,
    dragTranslationProvider: () -> Float,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 2f else 0f)
            .graphicsLayer {
                if (isDragging) {
                    translationY = dragTranslationProvider()
                    scaleX = 1.015f
                    scaleY = 1.015f
                }
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    when {
                        isDragging -> colors.surfaceElevated
                        isCurrent -> colors.accent.copy(alpha = 0.11f)
                        else -> colors.canvas
                    },
                )
                .clickable(onClick = onClick)
                .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showDragHandle) {
                Box(
                    modifier = Modifier.size(34.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = "Reorder track",
                        tint = if (isDragging || isCurrent) colors.accent else colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                Box(
                    modifier = Modifier.size(34.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${pos + 1}",
                        style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.sp),
                        color = if (isCurrent) colors.accent else colors.textSecondary,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceElevated),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Album,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
                AsyncImage(
                    model = track.toArtworkModel(),
                    imageLoader = imageLoader,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = track.title,
                    style = AcoustiQTypography.RowTitle,
                    color = if (isCurrent) colors.accent else colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${track.artist} · ${formatTimeMmSs(track.durationMs)}",
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove from queue",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(color = colors.hairline, thickness = 0.5.dp)
        }
    }
}

/**
 * Self-contained LazyColumn drag controller tracking initial element offset + total pointer delta
 * so row swaps and smooth viewport scrolling never overlap neighbors or jitter.
 */
private class QueueDragDropState(
    private val listState: LazyListState,
    private val edgeZonePx: Float,
    private val maxScrollStepPx: Float,
    private val getLocalOrder: () -> List<Int>?,
    private val getKeyForActualIndex: (Int) -> String,
    private val onBeginLocalOrder: () -> Unit,
    private val onLocalSwap: (Int, Int) -> Unit,
    private val onCommitMove: (Int, Int) -> Unit,
    private val onHapticStart: () -> Unit,
    private val onHapticSwap: () -> Unit,
) {
    var draggingItemKey by mutableStateOf<String?>(null)
        private set

    private var startIndex = -1
    private var currentIndex: Int? by mutableStateOf(null)
    private var initialItemOffset = 0
    private var draggedHeight = 0
    private var draggedDelta by mutableFloatStateOf(0f)

    val draggingItemOffset: Float
        get() {
            val key = draggingItemKey ?: return 0f
            val curInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return 0f
            return clampedVisualTop(curInfo.size) - curInfo.offset
        }

    fun onDragStart(hit: LazyListItemInfo, key: String) {
        onBeginLocalOrder()
        draggingItemKey = key
        startIndex = hit.index
        currentIndex = hit.index
        initialItemOffset = hit.offset
        draggedHeight = hit.size
        draggedDelta = 0f
        onHapticStart()
    }

    fun onDrag(dy: Float) {
        draggedDelta += dy
        // Clamp draggedDelta so visual card stays cleanly within visible list bounds.
        val layout = listState.layoutInfo
        val minDelta = (layout.viewportStartOffset - initialItemOffset).toFloat()
        val maxDelta = (layout.viewportEndOffset - draggedHeight - initialItemOffset)
            .toFloat()
            .coerceAtLeast(minDelta)
        draggedDelta = draggedDelta.coerceIn(minDelta, maxDelta)

        checkForSwap()
    }

    fun checkForSwap() {
        val key = draggingItemKey ?: return
        val order = getLocalOrder() ?: return
        val cur = order.indexOfFirst { getKeyForActualIndex(it) == key }
        if (cur < 0) return

        val visible = listState.layoutInfo.visibleItemsInfo
        val curInfo = visible.firstOrNull { it.key == key } ?: return
        // Wait for LazyColumn layout to commit the prior swap before checking another swap.
        if (curInfo.index != cur) return
        val startOffset = clampedVisualTop(curInfo.size)
        val endOffset = startOffset + curInfo.size

        val next = if (cur < order.lastIndex) visible.firstOrNull { it.index == cur + 1 } else null
        val prev = if (cur > 0) visible.firstOrNull { it.index == cur - 1 } else null

        // Use leading-edge overlap with a 10% deadband so topmost/bottommost slots swap cleanly without ping-pong.
        val target = when {
            next != null && endOffset > next.offset + next.size * 0.55f -> cur + 1
            prev != null && startOffset < prev.offset + prev.size * 0.45f -> cur - 1
            else -> null
        } ?: return

        val firstIdx = listState.firstVisibleItemIndex
        val firstOffset = listState.firstVisibleItemScrollOffset
        onLocalSwap(cur, target)
        currentIndex = target
        onHapticSwap()

        // Synchronous requestScrollToItem pins the scroll anchor without interrupting auto-scroll's scrollBy().
        if (cur == firstIdx || target == firstIdx) {
            listState.requestScrollToItem(firstIdx, firstOffset)
        }
    }

    fun computeOverscroll(): Float {
        val key = draggingItemKey ?: return 0f
        val layout = listState.layoutInfo
        val info = layout.visibleItemsInfo.firstOrNull { it.key == key } ?: return 0f
        val visualTop = clampedVisualTop(info.size)
        val visualBottom = visualTop + info.size
        val bottomThreshold = layout.viewportEndOffset - edgeZonePx
        val topThreshold = layout.viewportStartOffset + edgeZonePx

        return when {
            visualBottom > bottomThreshold && listState.canScrollForward -> {
                val depth = ((visualBottom - bottomThreshold) / edgeZonePx).coerceIn(0.15f, 1f)
                maxScrollStepPx * depth * depth
            }
            visualTop < topThreshold && listState.canScrollBackward -> {
                val depth = ((topThreshold - visualTop) / edgeZonePx).coerceIn(0.15f, 1f)
                -maxScrollStepPx * depth * depth
            }
            else -> 0f
        }
    }

    fun onDragFinish() {
        val key = draggingItemKey
        val order = getLocalOrder()
        val endIndex = if (key != null && order != null) {
            order.indexOfFirst { getKeyForActualIndex(it) == key }
        } else {
            -1
        }
        val from = startIndex
        draggingItemKey = null
        startIndex = -1
        currentIndex = null
        draggedDelta = 0f
        onCommitMove(from, endIndex)
    }

    private fun clampedVisualTop(itemHeight: Int): Float {
        val layout = listState.layoutInfo
        val minTop = layout.viewportStartOffset.toFloat()
        val maxTop = (layout.viewportEndOffset - itemHeight).toFloat().coerceAtLeast(minTop)
        return (initialItemOffset + draggedDelta).coerceIn(minTop, maxTop)
    }
}

@Composable
private fun QueueModeTogglePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (active) colors.accent else colors.surfaceElevated)
            .border(0.5.dp, if (active) colors.accent else colors.hairline, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) colors.onAccent else colors.textSecondary,
            modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = AcoustiQTypography.MonoBadge,
            color = if (active) colors.onAccent else colors.textPrimary,
            maxLines = 1,
        )
    }
}
