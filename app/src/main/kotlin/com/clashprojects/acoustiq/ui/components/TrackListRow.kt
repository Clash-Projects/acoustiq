package com.clashprojects.acoustiq.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.ui.chrome.formatTimeMmSs
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.LocalWindowWidthClass

/**
 * Uniform flat zero-blur list row obeying ui-invariants.md Section 3:
 * - Zero BackdropFilter inside scrolling lists
 * - Max 4 visual elements: 46dp squircle art, Title + 1-line Subtitle, single mono token, compact menu
 * - Strict single-line ellipsis truncation and hairline separator
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackListRow(
    track: AudioTrack,
    isCurrentTrack: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onOptionsClick: (() -> Unit)? = null,
    onAnchoredOptionsClick: ((Rect) -> Unit)? = null,
    onHoldOptions: (() -> Unit)? = null,
    showDivider: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val widthClass = LocalWindowWidthClass.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val imageLoader = remember(context) { TrackArtworkLoader.get(context) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    var menuAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "trackRowScale",
    )

    val showDetailedSpecs = widthClass.isTabletOrWide
    val specChipLabel = remember(track.id, track.format, track.sampleRate, track.bitDepth, track.bitrateKbps, showDetailedSpecs) {
        if (!showDetailedSpecs) {
            track.format.label
        } else {
            when {
                track.format.isLossless && track.sampleRate > 0 -> {
                    val bits = if (track.bitDepth > 0) track.bitDepth else 16
                    "${track.format.label} $bits/${track.sampleRate / 1000}k"
                }
                !track.format.isLossless && track.bitrateKbps > 0 ->
                    "${track.format.label} ${track.bitrateKbps}k"
                else -> track.format.label
            }
        }
    }
    val durationLabel = remember(track.id, track.durationMs) {
        if (track.durationMs > 0L) formatTimeMmSs(track.durationMs) else ""
    }
    val isHiResSpec = track.format.isLossless && (track.bitDepth > 16 || track.sampleRate > 48_000)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
    ) {
        val holdAction = onHoldOptions ?: onOptionsClick
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    when {
                        isCurrentTrack -> colors.surface.copy(alpha = 0.72f)
                        isHovered -> colors.textPrimary.copy(alpha = 0.04f)
                        else -> Color.Transparent
                    },
                )
                .then(
                    if (holdAction != null) {
                        Modifier.onSecondaryClick(track.id) { holdAction() }
                    } else {
                        Modifier
                    },
                )
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = onClick,
                    onLongClick = holdAction?.let { openHold ->
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            openHold()
                        }
                    },
                )
                .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceElevated),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
                AsyncImage(
                    model = track.toArtworkModel(),
                    imageLoader = imageLoader,
                    contentDescription = track.album,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (isCurrentTrack) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        ActivePlayingBars(
                            color = colors.accent,
                            isAnimating = isPlaying,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = track.title,
                    style = AcoustiQTypography.RowTitle,
                    color = if (isCurrentTrack) colors.accent else colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${track.artist} · ${track.album}",
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier.padding(start = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = specChipLabel,
                    style = AcoustiQTypography.MonoBadge.copy(fontSize = 10.5.sp),
                    color = if (isHiResSpec) colors.textPrimary.copy(alpha = 0.88f) else colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.hairline, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                if (durationLabel.isNotEmpty()) {
                    Text(
                        text = durationLabel,
                        style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.sp),
                        color = colors.textSecondary.copy(alpha = 0.78f),
                        maxLines = 1,
                    )
                }
            }

            IconButton(
                onClick = {
                    val anchor = menuAnchorBounds
                    when {
                        onAnchoredOptionsClick != null && anchor != null -> onAnchoredOptionsClick(anchor)
                        onOptionsClick != null -> onOptionsClick()
                        onHoldOptions != null -> onHoldOptions()
                        else -> onClick()
                    }
                },
                modifier = Modifier
                    .size(40.dp)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .onGloballyPositioned { coords ->
                        menuAnchorBounds = coords.boundsInWindow()
                    },
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Track options",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 74.dp),
                color = colors.hairline,
                thickness = 0.5.dp,
            )
        }
    }
}

@Composable
private fun ActivePlayingBars(
    color: Color,
    isAnimating: Boolean,
) {
    if (!isAnimating) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box(Modifier.width(3.dp).height(8.dp).background(color, RoundedCornerShape(1.5.dp)))
            Box(Modifier.width(3.dp).height(14.dp).background(color, RoundedCornerShape(1.5.dp)))
            Box(Modifier.width(3.dp).height(10.dp).background(color, RoundedCornerShape(1.5.dp)))
        }
        return
    }

    val transition = rememberInfiniteTransition(label = "playingBars")
    val bar1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar1",
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(360, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar2",
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar3",
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(16.dp),
    ) {
        Box(Modifier.width(3.dp).height((16 * bar1).dp).background(color, RoundedCornerShape(1.5.dp)))
        Box(Modifier.width(3.dp).height((16 * bar2).dp).background(color, RoundedCornerShape(1.5.dp)))
        Box(Modifier.width(3.dp).height((16 * bar3).dp).background(color, RoundedCornerShape(1.5.dp)))
    }
}
