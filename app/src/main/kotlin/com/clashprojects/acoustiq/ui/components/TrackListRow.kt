package com.clashprojects.acoustiq.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.isHiRes
import com.clashprojects.acoustiq.ui.chrome.formatTimeMmSs
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.LocalWindowWidthClass
import kotlin.math.PI
import kotlin.math.sin

/**
 * The one track row of the app (ui-invariants.md, section 3): flat, one height, single-line text.
 * [leadingNumber] replaces the cover on album pages, where every row would repeat the same one.
 * On phones the format shows only when it differs from plain lossless.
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
    leadingNumber: Int? = null,
    subtitle: String = "${track.artist} · ${track.album}",
) {
    val colors = LocalAcoustiQColors.current
    val widthClass = LocalWindowWidthClass.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    var menuAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    val showDetailedSpecs = widthClass.isTabletOrWide
    val isHiRes = track.isHiRes
    val hasOptions = onOptionsClick != null || onAnchoredOptionsClick != null || onHoldOptions != null
    val specChipLabel = remember(track, showDetailedSpecs) {
        val lossless = track.format.isLossless
        when {
            lossless && !showDetailedSpecs ->
                if (isHiRes) "${track.bitDepth.coerceAtLeast(16)}/${track.sampleRate / 1000}k" else null
            lossless && track.sampleRate > 0 ->
                "${track.format.label} ${track.bitDepth.coerceAtLeast(16)}/${track.sampleRate / 1000}k"
            showDetailedSpecs && track.bitrateKbps > 0 -> "${track.format.label} ${track.bitrateKbps}k"
            else -> track.format.label
        }
    }
    val durationLabel = remember(track.id, track.durationMs) {
        if (track.durationMs > 0L) formatTimeMmSs(track.durationMs) else ""
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.985f),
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
                .padding(start = 20.dp, end = if (hasOptions) 8.dp else 20.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingNumber != null) {
                Box(modifier = Modifier.size(width = 28.dp, height = 46.dp), contentAlignment = Alignment.CenterStart) {
                    if (isCurrentTrack) {
                        ActivePlayingBars(color = colors.accent, isAnimating = isPlaying)
                    } else {
                        Text(
                            text = leadingNumber.toString(),
                            style = AcoustiQTypography.MonoBadge.copy(fontSize = 14.sp),
                            color = colors.textSecondary,
                            maxLines = 1,
                        )
                    }
                }
            } else {
                Box(contentAlignment = Alignment.Center) {
                    CoverArt(
                        model = track.toArtworkModel(),
                        contentDescription = null,
                        shape = RoundedCornerShape(10.dp),
                        fallbackIcon = Icons.Rounded.MusicNote,
                        modifier = Modifier.size(46.dp),
                    )
                    if (isCurrentTrack) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black.copy(alpha = 0.5f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            // The scrim is dark in every theme, so the bars cannot use a light theme's dark accent.
                            ActivePlayingBars(color = Color.White, isAnimating = isPlaying)
                        }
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
                    text = subtitle,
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
                if (specChipLabel != null) {
                    Text(
                        text = specChipLabel,
                        style = AcoustiQTypography.MonoBadge.copy(fontSize = 10.5.sp),
                        color = if (isHiRes) colors.textPrimary.copy(alpha = 0.88f) else colors.textSecondary,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.surfaceElevated)
                            .border(0.5.dp, colors.hairline, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (durationLabel.isNotEmpty()) {
                    Text(
                        text = durationLabel,
                        style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.sp),
                        color = colors.textSecondary.copy(alpha = 0.78f),
                        maxLines = 1,
                    )
                }
            }

            if (hasOptions) {
                IconButton(
                    onClick = {
                        val anchor = menuAnchorBounds
                        when {
                            onAnchoredOptionsClick != null && anchor != null -> onAnchoredOptionsClick(anchor)
                            onOptionsClick != null -> onOptionsClick()
                            onHoldOptions != null -> onHoldOptions()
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
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = if (leadingNumber != null) 60.dp else 78.dp, end = 20.dp),
                color = colors.hairline,
                thickness = 0.5.dp,
            )
        }
    }
}

/** Three bars that dance while music plays and rest while it is paused. */
@Composable
internal fun ActivePlayingBars(
    color: Color,
    isAnimating: Boolean,
    modifier: Modifier = Modifier,
) {
    val phase = if (isAnimating) {
        rememberInfiniteTransition(label = "playingBars").animateFloat(
            initialValue = 0f,
            targetValue = 2f * PI.toFloat(),
            animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
            label = "phase",
        )
    } else {
        null
    }
    Canvas(modifier = modifier.size(width = 15.dp, height = 16.dp)) {
        val barWidth = 3.5.dp.toPx()
        val gap = (size.width - 3 * barWidth) / 2f
        for (bar in 0..2) {
            // Whole multiples of the phase, so the loop has no visible seam.
            val level = phase?.let { 0.62f + 0.36f * sin(it.value * (bar + 1) + bar * 2.1f) }
                ?: floatArrayOf(0.5f, 0.85f, 0.62f)[bar]
            val height = size.height * level
            drawRoundRect(
                color = color,
                topLeft = Offset(bar * (barWidth + gap), size.height - height),
                size = Size(barWidth, height),
                cornerRadius = CornerRadius(barWidth / 2f),
            )
        }
    }
}
