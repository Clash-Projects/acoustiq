package com.clashprojects.acoustiq.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Output
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.playback.AudioXRayMetrics
import com.clashprojects.acoustiq.playback.SignalPathReport
import com.clashprojects.acoustiq.playback.SignalPathVerdict
import com.clashprojects.acoustiq.playback.SignalStage
import com.clashprojects.acoustiq.playback.SignalStageKind
import com.clashprojects.acoustiq.ui.chrome.frostedPopupSurface
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlinx.coroutines.isActive
import kotlin.math.abs

/**
 * Centered frosted Audio Pipeline modal with monochrome stage badges, animated timeline flow
 * pulse during active playback, honest bit-exact verdict, and collapsible live Audio X-Ray.
 */
@Composable
fun SignalPathDialog(
    signalPath: SignalPathReport,
    isPlaying: Boolean = true,
    xRayMetrics: AudioXRayMetrics? = null,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val density = LocalDensity.current

    var appeared by remember { mutableStateOf(false) }
    var showXRayExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val scale by animateFloatAsState(
        targetValue = if (appeared) 1f else 0.94f,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f),
        label = "pipelineScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 420f),
        label = "pipelineAlpha",
    )

    val flowAlpha by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 360),
        label = "pipelineFlowAlpha",
    )
    var pulseProgress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) {
            pulseProgress = 0f
            return@LaunchedEffect
        }
        val anim = Animatable(0f)
        while (isActive) {
            anim.snapTo(0f)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 2400, easing = LinearEasing),
            ) {
                pulseProgress = value
            }
        }
    }

    var columnCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val stageCenters = remember { mutableStateMapOf<Int, Offset>() }
    val interactionRadiusPx = with(density) { 26.dp.toPx() }

    val verdictLine = when (signalPath.verdict) {
        SignalPathVerdict.BIT_PERFECT -> "Bit-Exact · ${signalPath.outputBitDepth}-bit / ${signalPath.outputRateHz / 1000.0} kHz"
        SignalPathVerdict.DIRECT_TO_HAL -> "Direct HAL · ${signalPath.outputBitDepth}-bit / ${signalPath.outputRateHz / 1000.0} kHz"
        SignalPathVerdict.MIXED_OR_LOSSY -> "System Mixer · ${signalPath.outputBitDepth}-bit / ${signalPath.outputRateHz / 1000.0} kHz"
    }
    val verdictColor = when (signalPath.verdict) {
        SignalPathVerdict.BIT_PERFECT -> colors.genuineEmerald
        SignalPathVerdict.DIRECT_TO_HAL -> colors.accent
        SignalPathVerdict.MIXED_OR_LOSSY -> colors.textSecondary
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.50f * alpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 350.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                }
                .frostedPopupSurface(shape = RoundedCornerShape(22.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            // Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = "Audio Pipeline",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 18.sp),
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = verdictLine,
                        style = AcoustiQTypography.RowSubtitle.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                        color = verdictColor,
                        textAlign = TextAlign.Center,
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.textPrimary.copy(alpha = 0.08f))
                        .border(0.5.dp, colors.hairline, CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            HorizontalDivider(color = colors.hairline, thickness = 0.5.dp)

            // Scrolling spine + stages
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Spacer(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer {}
                            .drawBehind {
                                if (stageCenters.size >= 2) {
                                    val ordered = stageCenters.entries.sortedBy { it.key }.map { it.value }
                                    val startY = ordered.first().y
                                    val endY = ordered.last().y
                                    val x = ordered.first().x
                                    drawLine(
                                        color = colors.hairline,
                                        start = Offset(x, startY),
                                        end = Offset(x, endY),
                                        strokeWidth = 1.5.dp.toPx(),
                                    )
                                    if (flowAlpha > 0.01f && endY > startY) {
                                        val pulseY = startY + (endY - startY) * pulseProgress
                                        val span = 34.dp.toPx()
                                        drawLine(
                                            brush = Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    Color.White.copy(alpha = 0.85f * flowAlpha),
                                                    Color.Transparent,
                                                ),
                                                startY = pulseY - span,
                                                endY = pulseY + span,
                                            ),
                                            start = Offset(x, (pulseY - span).coerceAtLeast(startY)),
                                            end = Offset(x, (pulseY + span).coerceAtMost(endY)),
                                            strokeWidth = 2.5.dp.toPx(),
                                            cap = StrokeCap.Round,
                                        )
                                    }
                                }
                            },
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { columnCoords = it },
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        signalPath.stages.forEachIndexed { idx, stage ->
                            val center = stageCenters[idx]
                            val activation = if (center != null && stageCenters.size >= 2 && flowAlpha > 0f) {
                                val minY = stageCenters.values.minOf { it.y }
                                val maxY = stageCenters.values.maxOf { it.y }
                                val pulseY = minY + (maxY - minY) * pulseProgress
                                val dist = abs(pulseY - center.y)
                                ((1f - dist / interactionRadiusPx).coerceIn(0f, 1f)) * flowAlpha
                            } else 0f

                            MonochromePipelineStageRow(
                                stage = stage,
                                stageIndex = idx,
                                activation = activation,
                                parentCoords = columnCoords,
                                onPositioned = { i, pt ->
                                    if (stageCenters[i] != pt) stageCenters[i] = pt
                                },
                            )
                        }
                    }
                }

                // Collapsible Audio X-Ray Diagnostic inside Pipeline
                if (xRayMetrics != null && (xRayMetrics.hasMeasuredSamples || xRayMetrics.hasDynamicsSample)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surfaceElevated.copy(alpha = 0.55f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showXRayExpanded = !showXRayExpanded }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Live PCM Bit X-Ray",
                                style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
                                color = colors.textPrimary,
                            )
                            Icon(
                                imageVector = if (showXRayExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        AnimatedVisibility(visible = showXRayExpanded) {
                            AudioXRayPanel(
                                metrics = xRayMetrics,
                                modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 10.dp),
                            )
                        }
                    }
                }
            }

        }
    }
}

@Composable
private fun MonochromePipelineStageRow(
    stage: SignalStage,
    stageIndex: Int,
    activation: Float,
    parentCoords: LayoutCoordinates?,
    onPositioned: (Int, Offset) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val icon: ImageVector = when (stage.kind) {
        SignalStageKind.SOURCE -> Icons.Rounded.AudioFile
        SignalStageKind.DECODER -> Icons.Rounded.Memory
        SignalStageKind.RESAMPLER -> Icons.Rounded.Tune
        SignalStageKind.DSP, SignalStageKind.AUDIO_XRAY -> Icons.Rounded.GraphicEq
        SignalStageKind.GAIN_VOLUME -> Icons.AutoMirrored.Rounded.VolumeUp
        SignalStageKind.TRANSPORT, SignalStageKind.OUTPUT -> Icons.Rounded.Output
    }
    val ringAlpha = 0.12f + activation * 0.28f
    val iconTint = Color.White.copy(alpha = (0.65f + activation * 0.35f).coerceIn(0f, 1f))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .onGloballyPositioned { coords ->
                    val root = parentCoords ?: return@onGloballyPositioned
                    val pos = root.localPositionOf(coords, Offset.Zero)
                    val center = Offset(pos.x + coords.size.width / 2f, pos.y + coords.size.height / 2f)
                    onPositioned(stageIndex, center)
                }
                .clip(CircleShape)
                .background(if (colors.isDark) Color(0xFF26262A) else colors.surfaceElevated)
                .border(0.5.dp, Color.White.copy(alpha = ringAlpha), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (colors.isDark) iconTint else colors.textPrimary,
                modifier = Modifier.size(14.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stage.title.uppercase(),
                style = AcoustiQTypography.SectionHeader.copy(fontSize = 10.sp),
                color = colors.textSecondary,
                maxLines = 1,
            )
            Text(
                text = stage.value,
                style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stage.detail,
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp),
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun AudioXRayPanel(
    metrics: AudioXRayMetrics,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "24-BIT ACTIVITY MASK",
                style = AcoustiQTypography.SectionHeader.copy(fontSize = 10.sp),
                color = colors.textSecondary,
            )
            Text(
                text = when {
                    metrics.isPadded16Bit -> "Padded 16-bit"
                    metrics.hasMeasuredSamples -> "${metrics.effectiveBitDepth}-bit Active"
                    else -> "16-bit PCM"
                },
                style = AcoustiQTypography.RowTitle.copy(
                    fontSize = 11.5.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = if (metrics.isPadded16Bit) colors.suspiciousAmber else colors.genuineEmerald,
            )
        }

        // 24-bit activity strip (MSB 23 down to LSB 0)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for (bit in 23 downTo 0) {
                val active = metrics.bitGrid.getOrElse(bit) { (metrics.activeBitsMask and (1 shl bit)) != 0 }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(
                            when {
                                active && bit < 8 -> colors.genuineEmerald
                                active -> colors.accent
                                else -> colors.hairline
                            },
                        ),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Crest ${"%.1f".format(metrics.crestFactorDb)} dB",
                style = AcoustiQTypography.MonoBadge,
                color = colors.textSecondary,
            )
            Text(
                text = "Floor ${"%.1f".format(metrics.theoreticalSnrDb)} dB SNR",
                style = AcoustiQTypography.MonoBadge,
                color = colors.textSecondary,
            )
        }
    }
}
