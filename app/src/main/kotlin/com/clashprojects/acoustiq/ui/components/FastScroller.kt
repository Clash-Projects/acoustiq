package com.clashprojects.acoustiq.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlin.math.roundToInt

/**
 * Handle at the right edge of a long list. It appears while the list scrolls, and dragging it jumps through
 * the list with a bubble naming the place, taken from [label] for the item index of the list.
 */
@Composable
fun FastScroller(
    listState: LazyListState,
    label: (Int) -> String?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val haptic = LocalHapticFeedback.current
    val currentLabel by rememberUpdatedState(label)
    val handlePx = with(LocalDensity.current) { HANDLE_HEIGHT.toPx() }
    var trackPx by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }
    val longEnough by remember(listState) { derivedStateOf { listState.layoutInfo.totalItemsCount >= MIN_ITEMS } }
    if (!longEnough) return

    val shown = dragging || listState.isScrollInProgress
    val visibility = animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = if (shown) tween(120) else tween(durationMillis = 260, delayMillis = 1100),
        label = "scrollerAlpha",
    )
    val reachable by remember { derivedStateOf { visibility.value > 0.05f } }

    fun listProgress(): Float {
        val info = listState.layoutInfo
        val first = info.visibleItemsInfo.firstOrNull { it.index == listState.firstVisibleItemIndex } ?: return 0f
        val last = (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(1)
        val position = first.index + listState.firstVisibleItemScrollOffset / first.size.coerceAtLeast(1).toFloat()
        return (position / last).coerceIn(0f, 1f)
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(120.dp)
            .onSizeChanged { trackPx = it.height },
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset {
                    val progress = if (dragging) dragProgress else listProgress()
                    IntOffset(0, ((trackPx - handlePx) * progress).roundToInt())
                }
                .graphicsLayer { alpha = visibility.value }
                .then(
                    if (!reachable) Modifier else Modifier.pointerInput(listState) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                dragProgress = listProgress()
                                dragging = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false },
                        ) { change, amount ->
                            change.consume()
                            val room = (trackPx - handlePx).coerceAtLeast(1f)
                            dragProgress = (dragProgress + amount / room).coerceIn(0f, 1f)
                            val info = listState.layoutInfo
                            val last = (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(0)
                            listState.requestScrollToItem((dragProgress * last).roundToInt())
                        }
                    },
                )
                .size(width = 34.dp, height = HANDLE_HEIGHT),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(
                modifier = Modifier
                    .padding(end = 5.dp)
                    .size(width = 5.dp, height = HANDLE_HEIGHT - 12.dp)
                    .clip(CircleShape)
                    .background(if (dragging) colors.accent else colors.textSecondary),
            )
        }
        if (dragging) {
            currentLabel(listState.firstVisibleItemIndex)?.let { text ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset { IntOffset(0, ((trackPx - handlePx) * dragProgress).roundToInt()) }
                        .size(HANDLE_HEIGHT)
                        .clip(CircleShape)
                        .background(colors.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = text, style = AcoustiQTypography.SectionTitle, color = colors.onAccent, maxLines = 1)
                }
            }
        }
    }
}

/** First letter for the bubble. Digits and symbols share "#". */
fun scrollLetter(name: String): String {
    val first = name.trimStart().firstOrNull() ?: return "#"
    return if (first.isLetter()) first.uppercaseChar().toString() else "#"
}

private val HANDLE_HEIGHT = 58.dp
private const val MIN_ITEMS = 40
