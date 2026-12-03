package com.clashprojects.acoustiq.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

/**
 * AcoustiQ signature hardware-inspired tactile toggle switch (non-generic replacement for M3 Switch).
 * Features a 50x28dp machined track with 0.5dp border and spring-sliding pill thumb that subtly elongates under press.
 */
@Composable
fun AcoustiQSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.surfaceElevated.copy(alpha = 0.5f)
            checked -> colors.accent
            else -> colors.surfaceElevated
        },
        label = "switchTrack",
    )

    val thumbWidth by animateDpAsState(
        targetValue = if (pressed && enabled) 25.dp else 20.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "switchThumbW",
    )

    val thumbOffset by animateDpAsState(
        targetValue = when {
            checked && pressed -> 19.dp
            checked -> 24.dp
            else -> 0.dp
        },
        animationSpec = spring(
            dampingRatio = 0.68f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "switchThumbX",
    )

    val thumbColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.textSecondary.copy(alpha = 0.5f)
            checked -> colors.onAccent
            else -> colors.textPrimary
        },
        label = "switchThumbColor",
    )

    Box(
        modifier = modifier
            .size(width = 50.dp, height = 28.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(
                width = 0.5.dp,
                color = if (checked) colors.accent.copy(alpha = 0.45f) else colors.hairline,
                shape = CircleShape,
            )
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
                .size(width = thumbWidth, height = 20.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(thumbColor),
        )
    }
}
