package com.clashprojects.acoustiq.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import com.clashprojects.acoustiq.playback.QueueState
import com.clashprojects.acoustiq.playback.RepeatMode
import com.clashprojects.acoustiq.ui.chrome.formatTimeMmSs
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

@OptIn(ExperimentalMaterial3Api::class)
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .guardSheetFromContentTouches(sheetState)
                .navigationBarsPadding()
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
                        text = "${queueState.items.size} $trackWord · drag handle to reorder",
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

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (queueState.currentIndex - 1).coerceAtLeast(0),
    )
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragTranslationY by remember { mutableFloatStateOf(0f) }
    val latestItemsSize by rememberUpdatedState(queueState.items.size)
    val fallbackRowHeightPx = remember(density) { with(density) { 62.dp.toPx() } }

    LazyColumn(
        state = listState,
        modifier = modifier,
    ) {
        itemsIndexed(queueState.items, key = { idx, t -> "${t.id}_$idx" }) { idx, track ->
            val isCurrent = idx == queueState.currentIndex
            val isDragging = idx == draggingIndex

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 2f else 0f)
                    .graphicsLayer {
                        if (isDragging) {
                            translationY = dragTranslationY
                            scaleX = 1.015f
                            scaleY = 1.015f
                        }
                    }
                    .background(
                        when {
                            isDragging -> colors.surfaceElevated
                            isCurrent -> colors.accent.copy(alpha = 0.11f)
                            else -> colors.canvas
                        },
                    )
                    .clickable(enabled = draggingIndex == -1) { onJumpToIndex(idx) }
                    .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Dedicated vertical drag handle (`=`) for instant one-finger reorder
                val currentIdx by rememberUpdatedState(idx)
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .pointerInput(track.id) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    draggingIndex = currentIdx
                                    dragTranslationY = 0f
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragEnd = {
                                    draggingIndex = -1
                                    dragTranslationY = 0f
                                },
                                onDragCancel = {
                                    draggingIndex = -1
                                    dragTranslationY = 0f
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    val activeIdx = draggingIndex
                                    if (activeIdx < 0) return@detectVerticalDragGestures
                                    dragTranslationY += dragAmount
                                    val rowHeight = listState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.index == activeIdx }
                                        ?.size
                                        ?.toFloat()
                                        ?.takeIf { it > 0f }
                                        ?: fallbackRowHeightPx

                                    if (dragTranslationY > rowHeight * 0.6f && activeIdx < latestItemsSize - 1) {
                                        val nextIdx = activeIdx + 1
                                        onMoveItem(activeIdx, nextIdx)
                                        draggingIndex = nextIdx
                                        dragTranslationY -= rowHeight
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } else if (dragTranslationY < -rowHeight * 0.6f && activeIdx > 0) {
                                        val prevIdx = activeIdx - 1
                                        onMoveItem(activeIdx, prevIdx)
                                        draggingIndex = prevIdx
                                        dragTranslationY += rowHeight
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    val updatedIdx = draggingIndex
                                    val minY = if (updatedIdx <= 0) 0f else -(rowHeight * 1.1f)
                                    val maxY = if (updatedIdx >= latestItemsSize - 1) 0f else (rowHeight * 1.1f)
                                    dragTranslationY = dragTranslationY.coerceIn(minY, maxY)
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = "Reorder track",
                        tint = if (isDragging || isCurrent) colors.accent else colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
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
                    onClick = { onRemoveItem(idx) },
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
            if (idx < queueState.items.lastIndex) {
                HorizontalDivider(color = colors.hairline, thickness = 0.5.dp)
            }
        }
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
