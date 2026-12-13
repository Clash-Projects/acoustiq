package com.clashprojects.acoustiq.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import coil.compose.AsyncImage
import com.clashprojects.acoustiq.ui.chrome.frostedPopupSurface
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlin.math.roundToInt

data class ContextMenuAction(
    val icon: ImageVector,
    val label: String,
    val subtitle: String? = null,
    val tint: Color? = null,
    val onClick: () -> Unit,
)

data class HeldPreviewHeader(
    val title: String,
    val subtitle: String,
    val trailingLabel: String? = null,
    val artworkModel: Any? = null,
    val fallbackIcon: ImageVector = Icons.Rounded.MusicNote,
    val isCircleArt: Boolean = false,
)

/**
 * Triggers [onSecondaryClick] on mouse right-click without interfering with touch taps.
 */
fun Modifier.onSecondaryClick(
    key: Any? = Unit,
    onSecondaryClick: () -> Unit,
): Modifier = this
    .pointerHoverIcon(PointerIcon.Hand)
    .pointerInput(key) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                    event.changes.forEach { it.consume() }
                    onSecondaryClick()
                }
            }
        }
    }

/**
 * Translates vertical mouse-wheel scrolling into horizontal scrolling for [LazyListState].
 */
fun Modifier.horizontalMouseWheelScroll(
    listState: LazyListState,
): Modifier = pointerInput(listState) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            if (event.type == PointerEventType.Scroll) {
                val change = event.changes.firstOrNull() ?: continue
                val delta = if (change.scrollDelta.x != 0f) change.scrollDelta.x else change.scrollDelta.y
                if (delta != 0f) {
                    change.consume()
                    listState.dispatchRawDelta(delta * 64f)
                }
            }
        }
    }
}

/**
 * Compact frosted popover anchored near [anchorBoundsInWindow] (for `⋮` taps and filter chips).
 * Lives inside the same layout tree as `LocalAppBackdrop` so live blur stays active on Glass ON.
 */
@Composable
fun AnchoredFrostPopover(
    anchorBoundsInWindow: Rect?,
    onDismiss: () -> Unit,
    width: Dp = 252.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val overlayActive = LocalOverlayActive.current
    val progressValue = rememberOverlayProgress()
    BackHandler(enabled = overlayActive, onBack = onDismiss)

    var overlayOffset by remember { mutableStateOf(Offset.Zero) }
    val insets = WindowInsets.safeDrawing

    Layout(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { overlayOffset = it.positionInWindow() },
        content = {
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = progressValue.coerceIn(0f, 1f) }
                    .background(Color.Black.copy(alpha = 0.24f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (overlayActive) onDismiss() },
                    ),
            )
            Column(
                modifier = Modifier
                    .widthIn(max = width)
                    .fillMaxWidth()
                    .frostedPopupSurface(shape = RoundedCornerShape(16.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                content = content,
            )
        },
    ) { measurables, constraints ->
        val screenW = constraints.maxWidth
        val screenH = constraints.maxHeight
        val marginPx = 12.dp.roundToPx()
        val gapPx = 6.dp.roundToPx()
        val topSafe = insets.getTop(this) + 8.dp.roundToPx()
        val bottomSafe = screenH - insets.getBottom(this) - 8.dp.roundToPx()

        val scrimPlaceable = measurables[0].measure(Constraints.fixed(screenW, screenH))
        val targetWidth = width.roundToPx().coerceAtMost((screenW - marginPx * 2).coerceAtLeast(1))
        val maxMenuHeight = (bottomSafe - topSafe).coerceAtLeast(120)
        val menuPlaceable = measurables[1].measure(
            Constraints(
                minWidth = targetWidth,
                maxWidth = targetWidth,
                maxHeight = maxMenuHeight,
            ),
        )

        val anchor = anchorBoundsInWindow?.translate(-overlayOffset)
        val alignEnd = anchor != null && anchor.center.x > screenW / 2f
        val menuX = if (anchor != null) {
            val rawX = if (alignEnd) anchor.right - menuPlaceable.width else anchor.left
            rawX.roundToInt().coerceIn(marginPx, (screenW - marginPx - menuPlaceable.width).coerceAtLeast(marginPx))
        } else {
            ((screenW - menuPlaceable.width) / 2f).roundToInt()
        }

        var openBelow = true
        val menuY = if (anchor != null) {
            val spaceBelow = bottomSafe - anchor.bottom - gapPx
            val spaceAbove = anchor.top - topSafe - gapPx
            if (menuPlaceable.height <= spaceBelow || spaceBelow >= spaceAbove) {
                openBelow = true
                (anchor.bottom + gapPx).roundToInt()
                    .coerceIn(topSafe, (bottomSafe - menuPlaceable.height).coerceAtLeast(topSafe))
            } else {
                openBelow = false
                (anchor.top - gapPx - menuPlaceable.height).roundToInt()
                    .coerceIn(topSafe, (bottomSafe - menuPlaceable.height).coerceAtLeast(topSafe))
            }
        } else {
            ((screenH - menuPlaceable.height) / 2f).roundToInt()
        }

        layout(screenW, screenH) {
            scrimPlaceable.place(0, 0)
            menuPlaceable.placeWithLayer(menuX, menuY) {
                val p = progressValue
                alpha = p.coerceIn(0f, 1f)
                val scale = lerp(0.90f, 1f, p)
                scaleX = scale
                scaleY = scale
                transformOrigin = if (anchor != null) {
                    TransformOrigin(
                        pivotFractionX = if (alignEnd) 1f else 0f,
                        pivotFractionY = if (openBelow) 0f else 1f,
                    )
                } else {
                    TransformOrigin.Center
                }
            }
        }
    }
}

/**
 * Lifted frosted context menu for long-press and mouse right-click:
 * lifts the selected item plate at the top, displays up to 2 quick-action squircles,
 * and stacks remaining hairline-separated actions below.
 */
@Composable
fun HeldContextMenu(
    header: HeldPreviewHeader,
    quickActions: List<ContextMenuAction>,
    listActions: List<ContextMenuAction>,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val context = LocalContext.current
    val imageLoader = remember(context) { TrackArtworkLoader.get(context) }

    val overlayActive = LocalOverlayActive.current
    val progressValue = rememberOverlayProgress()
    BackHandler(enabled = overlayActive, onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = progressValue.coerceIn(0f, 1f) }
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (overlayActive) onDismiss() },
            )
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val s = lerp(0.93f, 1f, progressValue)
                    scaleX = s
                    scaleY = s
                    alpha = progressValue.coerceIn(0f, 1f)
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Lifted item preview header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .frostedPopupSurface(shape = RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val artShape = if (header.isCircleArt) CircleShape else RoundedCornerShape(10.dp)
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(artShape)
                        .background(colors.surfaceElevated),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = header.fallbackIcon,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    if (header.artworkModel != null) {
                        AsyncImage(
                            model = header.artworkModel,
                            imageLoader = imageLoader,
                            contentDescription = header.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = header.title,
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 15.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = header.subtitle,
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!header.trailingLabel.isNullOrBlank()) {
                    Text(
                        text = header.trailingLabel,
                        style = AcoustiQTypography.MonoBadge,
                        color = colors.textSecondary,
                    )
                }
            }

            // Frosted actions sheet
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .frostedPopupSurface(shape = RoundedCornerShape(18.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
            ) {
                if (quickActions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        quickActions.take(2).forEach { action ->
                            val actionTint = action.tint ?: colors.textPrimary
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.textPrimary.copy(alpha = 0.08f))
                                    .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable {
                                        onDismiss()
                                        action.onClick()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = action.icon,
                                    contentDescription = null,
                                    tint = actionTint,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = action.label,
                                    style = AcoustiQTypography.RowTitle.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = actionTint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (listActions.isNotEmpty()) {
                        PopupMenuDivider(modifier = Modifier.padding(top = 4.dp))
                    }
                }

                listActions.forEachIndexed { idx, action ->
                    PopupMenuActionRow(
                        icon = action.icon,
                        label = action.label,
                        subtitle = action.subtitle,
                        tint = action.tint,
                        onClick = {
                            onDismiss()
                            action.onClick()
                        },
                    )
                    if (idx < listActions.lastIndex && action.tint == colors.fakeCoral) {
                        // Separate destructive action cleanly when preceded by standard items
                    }
                }
            }
        }
    }
}

@Composable
fun PopupMenuDivider(modifier: Modifier = Modifier) {
    val colors = LocalAcoustiQColors.current
    HorizontalDivider(
        modifier = modifier.padding(horizontal = 14.dp),
        color = colors.hairline,
        thickness = 0.5.dp,
    )
}

@Composable
fun PopupMenuActionRow(
    icon: ImageVector,
    label: String,
    subtitle: String? = null,
    tint: Color? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val resolvedTint = tint ?: colors.textPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = resolvedTint,
            modifier = Modifier.size(19.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = label,
                style = AcoustiQTypography.RowTitle.copy(
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = resolvedTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
    }
}
