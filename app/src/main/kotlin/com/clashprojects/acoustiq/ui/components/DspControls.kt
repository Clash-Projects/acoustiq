package com.clashprojects.acoustiq.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.clashprojects.acoustiq.ui.chrome.frostedPopupSurface
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Clean modal dialog card for Equalizer & Sound.
 * Uses real frosted glass when Liquid Glass is enabled (and solid matte when off).
 */
@Composable
fun DspGlassDialog(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val overlayActive = LocalOverlayActive.current
    val progress = rememberOverlayProgress()
    val scale = lerp(0.94f, 1f, progress.coerceIn(0f, 1f))
    val shape = RoundedCornerShape(20.dp)

    BackHandler(enabled = overlayActive, onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = progress.coerceIn(0f, 1f) }
            .background(Color.Black.copy(alpha = 0.60f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (overlayActive) onDismiss() },
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .frostedPopupSurface(shape = shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
fun DspPrimaryDialogButton(
    label: String,
    onClick: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.accent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.onAccent,
        )
    }
}

@Composable
fun DspLabelWithHint(
    label: String,
    onHint: (() -> Unit)?,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (onHint != null) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = "About $label",
                tint = colors.textSecondary.copy(alpha = 0.55f),
                modifier = Modifier
                    .size(16.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onHint,
                    ),
            )
        }
    }
}

@Composable
fun DspMenuTrigger(
    value: String,
    isActive: Boolean,
    onClick: (Rect?) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    var bounds by remember { mutableStateOf<Rect?>(null) }
    Row(
        modifier = Modifier
            .onGloballyPositioned { bounds = it.boundsInWindow() }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onClick(bounds) },
            )
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
            color = if (isActive) colors.accent else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = colors.textSecondary.copy(alpha = 0.65f),
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
fun DspDropdownRow(
    label: String,
    value: String,
    valueIsActive: Boolean,
    hasHint: Boolean,
    showReset: Boolean,
    onReset: () -> Unit,
    onHint: () -> Unit,
    onOpenMenu: (Rect?) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        DspLabelWithHint(label = label, onHint = if (hasHint) onHint else null)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (showReset) {
                Text(
                    text = "Reset",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.accent,
                    modifier = Modifier.clickable(onClick = onReset),
                )
            }
            DspMenuTrigger(value = value, isActive = valueIsActive, onClick = onOpenMenu)
        }
    }
}

@Composable
fun DspSwitchRow(
    label: String,
    checked: Boolean,
    onHint: () -> Unit,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        DspLabelWithHint(label = label, onHint = onHint)
        AcoustiQSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun DspMenuItem(
    label: String,
    selected: Boolean,
    leadingIcon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = label,
                fontSize = 13.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) colors.accent else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * Slim hairline slider centered at 0.0 dB (-12..+12 dB) matching AcoustiQ's quiet control aesthetic.
 */
@Composable
fun PreampHairlineSlider(
    valueDb: Float,
    onValueDbChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val latestOnChange by rememberUpdatedState(onValueDbChange)
    val trackColor = colors.hairline.copy(alpha = (colors.hairline.alpha * 1.9f).coerceAtMost(0.4f))
    val thumbFill = colors.accent
    val thumbRing = colors.surface

    Canvas(
        modifier = modifier
            .height(24.dp)
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    val frac = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val db = (((-12f + frac * 24f) * 2f).roundToInt() / 2f).coerceIn(-12f, 12f)
                    latestOnChange(db)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val db = (((-12f + frac * 24f) * 2f).roundToInt() / 2f).coerceIn(-12f, 12f)
                    latestOnChange(db)
                }
            },
    ) {
        val midY = size.height * 0.5f
        val pad = 7.dp.toPx()
        val span = (size.width - pad * 2f).coerceAtLeast(1f)
        val centerX = pad + span * 0.5f
        val frac = ((valueDb.coerceIn(-12f, 12f) + 12f) / 24f)
        val thumbX = pad + span * frac

        drawLine(
            color = trackColor,
            start = Offset(pad, midY),
            end = Offset(size.width - pad, midY),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = trackColor,
            start = Offset(centerX, midY - 4.5.dp.toPx()),
            end = Offset(centerX, midY + 4.5.dp.toPx()),
            strokeWidth = 1.dp.toPx(),
        )
        if (abs(thumbX - centerX) > 1f) {
            drawLine(
                color = colors.accent,
                start = Offset(centerX, midY),
                end = Offset(thumbX, midY),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        drawCircle(color = thumbRing, radius = 7.dp.toPx(), center = Offset(thumbX, midY))
        drawCircle(color = thumbFill, radius = 5.dp.toPx(), center = Offset(thumbX, midY))
    }
}
