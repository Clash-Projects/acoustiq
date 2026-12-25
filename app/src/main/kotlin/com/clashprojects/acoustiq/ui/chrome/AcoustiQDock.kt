package com.clashprojects.acoustiq.ui.chrome

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlin.math.abs
import kotlin.math.roundToInt

enum class AcoustiQTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    LIBRARY("Library", Icons.Rounded.LibraryMusic),
    INSPECT("Inspect", Icons.Rounded.GraphicEq),
}

/**
 * Scroll connection driving the fold-on-scroll bottom bar transition cleanly.
 */
@Stable
class DockScrollState {
    var folded by mutableStateOf(false)
        private set

    private var accumDelta = 0f

    val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: androidx.compose.ui.geometry.Offset,
            available: androidx.compose.ui.geometry.Offset,
            source: NestedScrollSource,
        ): androidx.compose.ui.geometry.Offset {
            val dy = consumed.y
            if (abs(dy) < 0.5f) return androidx.compose.ui.geometry.Offset.Zero

            if ((accumDelta > 0 && dy < 0) || (accumDelta < 0 && dy > 0)) {
                accumDelta = 0f
            }
            accumDelta += dy

            if (accumDelta < -42f && !folded) {
                folded = true
                accumDelta = 0f
            } else if (accumDelta > 42f && folded) {
                folded = false
                accumDelta = 0f
            }
            return androidx.compose.ui.geometry.Offset.Zero
        }
    }

    fun expand() {
        folded = false
        accumDelta = 0f
    }
}

/**
 * Continuous spatial floating bottom chrome:
 * - Animated springs on BOTH fold/unfold AND `hasActiveTrack` state changes so dismissing
 *   the Mini-Player while folded glides `[Active Tab]` and `[Search]` smoothly to the center
 *   without snapping, and swiping Mini-Player down while expanded tucks it cleanly behind the Dock.
 */
@Composable
fun AcoustiQBottomChrome(
    controller: PlaybackController,
    selectedTab: AcoustiQTab,
    isSearchActive: Boolean,
    hasActiveTrack: Boolean,
    autoFoldDock: Boolean,
    scrollState: DockScrollState,
    glassMode: GlassMode,
    onSelectTab: (AcoustiQTab) -> Unit,
    onToggleSearch: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    // The bar folds to make room for the mini-player, so without a track there is nothing to fold for.
    val isFolded = (autoFoldDock && scrollState.folded && hasActiveTrack) || isSearchActive

    val foldProgress by animateFloatAsState(
        targetValue = if (isFolded) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f),
        label = "dockFoldProgress",
    )

    val layoutSpring = spring<Dp>(dampingRatio = 0.86f, stiffness = 360f)

    BoxWithConstraints(
        modifier = modifier
            .widthIn(max = BottomChromeMetrics.MAX_CHROME_WIDTH)
            .fillMaxWidth(),
    ) {
        val maxW = maxWidth
        val gap = BottomChromeMetrics.CHROME_GAP
        val dockH = BottomChromeMetrics.DOCK_HEIGHT
        val circleH = BottomChromeMetrics.INLINE_CIRCLE_SIZE
        val miniH = BottomChromeMetrics.MINI_PLAYER_HEIGHT

        val dockRowW = if (maxW < BottomChromeMetrics.MAX_DOCK_ROW_WIDTH) {
            maxW
        } else {
            BottomChromeMetrics.MAX_DOCK_ROW_WIDTH
        }
        val dockRowStartX = (maxW - dockRowW) / 2f
        val expandedBarW = (dockRowW - dockH - gap).coerceAtLeast(180.dp)

        val circleCenteredOffset = (dockH - circleH) / 2f
        val miniCenteredOffset = (dockH - miniH) / 2f

        val targetContainerH = if (!isFolded && hasActiveTrack) miniH + gap + dockH else dockH
        val targetBottomRowY = if (!isFolded && hasActiveTrack) miniH + gap else 0.dp
        val targetTabX = when {
            !isFolded -> dockRowStartX
            hasActiveTrack -> 0.dp
            else -> (maxW - (circleH * 2 + gap)) / 2f
        }
        val targetSearchX = when {
            !isFolded -> dockRowStartX + expandedBarW + gap
            hasActiveTrack -> maxW - circleH
            else -> targetTabX + circleH + gap
        }
        val targetTabY = targetBottomRowY + if (isFolded) circleCenteredOffset else 0.dp
        val targetTabW = if (isFolded) circleH else expandedBarW
        val targetTabH = if (isFolded) circleH else dockH
        val targetSearchY = targetTabY
        val targetSearchSize = targetTabH

        val targetMiniX = if (isFolded) circleH + gap else 0.dp
        val targetMiniY = if (isFolded) miniCenteredOffset else 0.dp
        val targetMiniW = if (isFolded) (maxW - circleH * 2 - gap * 2).coerceAtLeast(140.dp) else maxW

        val containerH by animateDpAsState(targetContainerH, layoutSpring, label = "containerH")
        val tabX by animateDpAsState(targetTabX, layoutSpring, label = "tabX")
        val tabY by animateDpAsState(targetTabY, layoutSpring, label = "tabY")
        val tabW by animateDpAsState(targetTabW, layoutSpring, label = "tabW")
        val tabH by animateDpAsState(targetTabH, layoutSpring, label = "tabH")
        val searchX by animateDpAsState(targetSearchX, layoutSpring, label = "searchX")
        val searchY by animateDpAsState(targetSearchY, layoutSpring, label = "searchY")
        val searchSize by animateDpAsState(targetSearchSize, layoutSpring, label = "searchSize")
        val miniX by animateDpAsState(targetMiniX, layoutSpring, label = "miniX")
        val miniY by animateDpAsState(targetMiniY, layoutSpring, label = "miniY")
        val miniW by animateDpAsState(targetMiniW, layoutSpring, label = "miniW")

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(containerH),
        ) {
            // 1. Mini-Player: sits BEHIND Dock when expanded so downward dismiss slides smoothly under Dock
            if (hasActiveTrack) {
                AcoustiQMiniPlayer(
                    controller = controller,
                    isCompactInline = foldProgress > 0.45f,
                    glassMode = glassMode,
                    onOpenNowPlaying = onOpenNowPlaying,
                    modifier = Modifier
                        .zIndex(if (foldProgress > 0.45f) 1f else -1f)
                        .offset {
                            IntOffset(
                                with(density) { miniX.roundToPx() },
                                with(density) { miniY.roundToPx() },
                            )
                        }
                        .width(miniW),
                )
            }

            // 2. Navigation Bar <-> Active Tab Circle (`zIndex(2f)` keeps lens overhang above Search circle)
            // Keep OpticalTabBar mounted across fold/unfold so backdrop & pill state never reset.
            val barAlpha = (1f - (foldProgress / 0.45f)).coerceIn(0f, 1f)
            val iconOnlyAlpha = ((foldProgress - 0.35f) / 0.45f).coerceIn(0f, 1f)
            val barInteractive = !isFolded && foldProgress < 0.35f

            Box(
                modifier = Modifier
                    .zIndex(2f)
                    .offset {
                        IntOffset(
                            with(density) { tabX.roundToPx() },
                            with(density) { tabY.roundToPx() },
                        )
                    }
                    .width(tabW)
                    .height(tabH),
            ) {
                OpticalTabBar(
                    selectedTab = selectedTab,
                    glassMode = glassMode,
                    interactive = barInteractive,
                    onSelectTab = onSelectTab,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = barAlpha },
                )
                if (foldProgress > 0.01f) {
                    AcoustiQChromeCircleButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (isSearchActive) {
                                onToggleSearch()
                            } else {
                                scrollState.expand()
                            }
                        },
                        glassMode = glassMode,
                        size = tabH,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = iconOnlyAlpha },
                    ) {
                        Icon(
                            imageVector = selectedTab.icon,
                            contentDescription = "Expand navigation",
                            tint = if (glassMode != GlassMode.OFF) colors.textPrimary else colors.accent,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                }
            }

            // 3. Search / Close circular action button (`zIndex(0f)` beneath Dock lens overhang)
            AcoustiQChromeCircleButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleSearch()
                },
                glassMode = glassMode,
                size = searchSize,
                modifier = Modifier
                    .zIndex(0f)
                    .offset {
                        IntOffset(
                            with(density) { searchX.roundToPx() },
                            with(density) { searchY.roundToPx() },
                        )
                    },
            ) {
                Icon(
                    imageVector = if (isSearchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = if (isSearchActive) "Close search" else "Search",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(if (foldProgress > 0.5f) 21.dp else 23.dp),
                )
            }
        }
    }
}

/**
 * Phase 3B optical 3-tab floating dock powered by [OpticalPillMotion]:
 * - Smooth 120 FPS sub-stepped spring travel, dual-axis lift, and velocity squash wobble.
 * - Keeps mounted across fold/unfold (`interactive` gated) so pill & backdrop state stay intact.
 */
@Composable
fun OpticalTabBar(
    selectedTab: AcoustiQTab,
    glassMode: GlassMode,
    interactive: Boolean = true,
    onSelectTab: (AcoustiQTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val tabs = AcoustiQTab.entries
    val selectedIdx = tabs.indexOf(selectedTab).coerceAtLeast(0)

    val pillMotion = remember(scope) { OpticalPillMotion(scope, selectedIdx) }
    val currentOnSelect by rememberUpdatedState(onSelectTab)
    val currentSelectedIdx by rememberUpdatedState(selectedIdx)
    val currentInteractive by rememberUpdatedState(interactive)

    LaunchedEffect(selectedIdx) {
        pillMotion.animateTo(selectedIdx)
    }

    val glassActive = glassMode != GlassMode.OFF && isLiquidGlassSupported()
    val barGlass = rememberLayerBackdrop()
    val tabRowBackdrop = rememberLayerBackdrop()

    var rowWidthPx by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableFloatStateOf(0f) }
    var lastHapticSlot by remember { mutableIntStateOf(selectedIdx) }

    val slotWidthPx = if (rowWidthPx > 0f) rowWidthPx / tabs.size else 0f
    LaunchedEffect(slotWidthPx, density) {
        if (slotWidthPx > 0f) {
            pillMotion.stepDp = with(density) { slotWidthPx.toDp().value }
        }
    }

    val growHeightPx = with(density) { PILL_GROW_HEIGHT.toPx() }
    val indicatorColor = if (glassActive) colors.glassIndicator else colors.flatIndicator
    val showLiftedOpticalPill = glassActive && !pillMotion.isFlat

    Box(
        modifier = modifier.height(BottomChromeMetrics.DOCK_HEIGHT),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .chromeSurface(
                    shape = CircleShape,
                    glassMode = glassMode,
                    exportedBackdrop = if (glassActive) barGlass else null,
                )
                .padding(4.dp)
                .onSizeChanged { size ->
                    rowWidthPx = size.width.toFloat()
                    rowHeightPx = size.height.toFloat()
                }
                .then(
                    if (interactive) {
                        Modifier.pointerInput(tabs.size) {
                            var dragStartX = 0f
                            var totalDx = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { startOffset ->
                                    if (!currentInteractive || size.width <= 0) return@detectHorizontalDragGestures
                                    dragStartX = startOffset.x
                                    totalDx = 0f
                                    lastHapticSlot = currentSelectedIdx
                                    pillMotion.startDrag()
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    if (!currentInteractive || size.width <= 0) return@detectHorizontalDragGestures
                                    val liveSlotW = size.width.toFloat() / tabs.size
                                    if (liveSlotW <= 0f) return@detectHorizontalDragGestures
                                    totalDx += dragAmount
                                    val currentSlot = ((dragStartX + totalDx) / liveSlotW - 0.5f)
                                        .coerceIn(-0.08f, tabs.lastIndex + 0.08f)
                                    pillMotion.dragTo(currentSlot)
                                    val snapped = currentSlot.roundToInt().coerceIn(0, tabs.lastIndex)
                                    if (snapped != lastHapticSlot) {
                                        lastHapticSlot = snapped
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                                onDragEnd = {
                                    if (!currentInteractive || size.width <= 0) return@detectHorizontalDragGestures
                                    val liveSlotW = size.width.toFloat() / tabs.size
                                    if (liveSlotW <= 0f) return@detectHorizontalDragGestures
                                    val target = ((dragStartX + totalDx) / liveSlotW - 0.5f)
                                        .roundToInt()
                                        .coerceIn(0, tabs.lastIndex)
                                    pillMotion.release(target)
                                    currentOnSelect(tabs[target])
                                },
                                onDragCancel = {
                                    pillMotion.release(currentSelectedIdx)
                                },
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            // In Matte mode, keep pill cleanly contained inside the bar on every frame;
            // in Glass mode, render resting pill when settled and lifted optical lens while moving.
            if ((!glassActive || pillMotion.isFlat) && slotWidthPx > 0f && rowHeightPx > 0f) {
                val restSize = Size(slotWidthPx, rowHeightPx)
                val clampedPos = pillMotion.position.coerceIn(0f, tabs.lastIndex.toFloat())
                val cx = (clampedPos + 0.5f) * slotWidthPx
                RestingSelectionPill(
                    fillColor = indicatorColor,
                    glassActive = glassActive,
                    modifier = Modifier.pillPlacement(
                        center = { Offset(cx, rowHeightPx / 2f) },
                        size = { restSize },
                    ),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (glassActive) Modifier.layerBackdrop(tabRowBackdrop) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { idx, tab ->
                    DockTabSlot(
                        tab = tab,
                        selected = idx == selectedIdx,
                        glassActive = glassActive,
                        enabled = interactive,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTab(tab)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }

        // Lifted optical lens capsule protruding gracefully in Glass mode during tap/drag
        if (showLiftedOpticalPill && slotWidthPx > 0f && rowHeightPx > 0f) {
            val paddingPx = with(density) { 4.dp.toPx() }
            val restSize = Size(slotWidthPx, rowHeightPx)
            val liftedSize = Size(slotWidthPx + growHeightPx * 0.45f, rowHeightPx + growHeightPx)
            val cx = paddingPx + (pillMotion.position + 0.5f) * slotWidthPx
            val cy = paddingPx + rowHeightPx / 2f

            OpticalSelectionPill(
                motion = pillMotion,
                glassMode = glassMode,
                fillColor = indicatorColor,
                barGlass = barGlass,
                tabRow = tabRowBackdrop,
                modifier = Modifier.pillPlacement(
                    center = { Offset(cx, cy) },
                    size = { pillMotion.liveSize(restSize, liftedSize) },
                ),
            )
        }
    }
}

@Composable
private fun DockTabSlot(
    tab: AcoustiQTab,
    selected: Boolean,
    glassActive: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else if (selected) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "dockTabScale",
    )
    val selectedColor = if (glassActive) colors.textPrimary else colors.accent
    val unselectedColor = if (glassActive) colors.textPrimary.copy(alpha = 0.62f) else colors.textSecondary
    val contentTint by animateColorAsState(
        targetValue = if (selected) selectedColor else unselectedColor,
        label = "dockTabTint",
    )

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics { this.selected = selected }
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = tab.label,
            tint = contentTint,
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = tab.label,
            style = AcoustiQTypography.DockLabel.copy(fontSize = 10.5.sp),
            color = contentTint,
            maxLines = 1,
        )
    }
}
