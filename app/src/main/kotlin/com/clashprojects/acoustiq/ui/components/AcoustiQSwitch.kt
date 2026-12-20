package com.clashprojects.acoustiq.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

/**
 * Slim borderless custom toggle switch (44x25dp) following the active accent color.
 * Thumb stretches subtly on press and emits a light haptic tick only on user changes.
 */
@Composable
fun AcoustiQSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(checked) {
        if (settled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        settled = true
    }

    val offTrack = if (colors.isDark) Color(0xFF272A32) else Color(0xFFD9DCE2)
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> offTrack.copy(alpha = 0.5f)
            checked -> colors.accent
            else -> offTrack
        },
        animationSpec = tween(durationMillis = 160),
        label = "switchTrack",
    )

    val thumbWidth by animateDpAsState(
        targetValue = if (pressed && enabled) 23.dp else 19.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 850f),
        label = "switchThumbW",
    )

    val thumbOffset by animateDpAsState(
        targetValue = when {
            checked && pressed -> 15.dp
            checked -> 19.dp
            else -> 0.dp
        },
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 700f),
        label = "switchThumbX",
    )

    val thumbColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.textSecondary.copy(alpha = 0.5f)
            checked -> colors.onAccent
            colors.isDark -> Color(0xFFE8EAEE)
            else -> Color.White
        },
        animationSpec = tween(durationMillis = 160),
        label = "switchThumbColor",
    )

    Box(
        modifier = modifier
            .size(width = 44.dp, height = 25.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(horizontal = 3.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(width = thumbWidth, height = 19.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(thumbColor),
        )
    }
}
