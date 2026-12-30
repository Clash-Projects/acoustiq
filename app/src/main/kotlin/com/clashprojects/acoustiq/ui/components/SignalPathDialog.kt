package com.clashprojects.acoustiq.ui.components

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Output
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.clashprojects.acoustiq.playback.AudioXRayMetrics
import com.clashprojects.acoustiq.playback.EM_DASH
import com.clashprojects.acoustiq.playback.SignalPathReport
import com.clashprojects.acoustiq.playback.SignalPathVerdict
import com.clashprojects.acoustiq.playback.SignalStage
import com.clashprojects.acoustiq.playback.SignalStageKind
import com.clashprojects.acoustiq.playback.StageState
import com.clashprojects.acoustiq.ui.chrome.frostedPopupSurface
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

/**
 * AcoustiQ Signal Path inspection popup:
 * displays an honest verdict card with aligned hardware telemetry, a clean connected stage rail,
 * collapsible Bit Depth Check diagnostics, and a quick link into the Inspect tab.
 */
@Composable
fun SignalPathDialog(
    signalPath: SignalPathReport,
    isPlaying: Boolean = true,
    xRayMetrics: AudioXRayMetrics? = null,
    onInspectTrack: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val overlayActive = LocalOverlayActive.current
    val progress = rememberOverlayProgress()
    val scale = lerp(0.94f, 1f, progress)
    val alpha = progress.coerceIn(0f, 1f)
    BackHandler(enabled = overlayActive, onBack = onDismiss)

    var columnCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val stageCenters = remember { mutableStateMapOf<Int, Offset>() }

    val verdictTitle = when (signalPath.verdict) {
        SignalPathVerdict.BIT_PERFECT -> "Bit-Exact"
        SignalPathVerdict.DIRECT_TO_HAL -> "Direct HAL"
        SignalPathVerdict.MIXED_OR_LOSSY -> "System Mixer"
    }
    val verdictColor = when (signalPath.verdict) {
        SignalPathVerdict.BIT_PERFECT -> colors.genuineEmerald
        SignalPathVerdict.DIRECT_TO_HAL -> colors.accent
        SignalPathVerdict.MIXED_OR_LOSSY -> colors.textSecondary
    }
    val outputRateLabel = if (signalPath.outputRateHz > 0) {
        "${signalPath.outputBitDepth}-bit / ${signalPath.outputRateHz / 1000.0} kHz"
    } else {
        EM_DASH
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f * alpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (overlayActive) onDismiss() },
            )
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 380.dp)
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Signal Path",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 18.sp),
                        color = colors.textPrimary,
                    )
                    Text(
                        text = if (isPlaying) "Playing" else "Paused",
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                        color = colors.textSecondary,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(colors.textPrimary.copy(alpha = 0.08f))
                        .border(0.5.dp, colors.hairline, CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            HorizontalDivider(color = colors.hairline, thickness = 0.5.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Summary telemetry ledger card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.textPrimary.copy(alpha = 0.05f))
                        .border(0.5.dp, colors.hairline, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = verdictTitle,
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                            color = verdictColor,
                        )
                        Text(
                            text = outputRateLabel,
                            style = AcoustiQTypography.MonoBadge,
                            color = colors.textPrimary,
                        )
                    }
                    HorizontalDivider(color = colors.hairline, thickness = 0.5.dp)
                    SignalSummaryRow(label = "Route", value = signalPath.route.displayName)
                    SignalSummaryRow(label = "Driver", value = signalPath.driverLabel)
                    SignalSummaryRow(label = "Output", value = signalPath.endpointLabel)
                    SignalSummaryRow(
                        label = "Source",
                        value = if (!signalPath.sourceOriginLabel.isNullOrBlank()) {
                            "${signalPath.sourceOriginLabel} · ${signalPath.sourceFormatLabel}"
                        } else {
                            signalPath.sourceFormatLabel
                        },
                    )
                    if (signalPath.hardwareVolumeActive) {
                        SignalSummaryRow(label = "DAC Gain", value = "Hardware volume active")
                    }
                }

                // Connected stage rail
                Box(modifier = Modifier.fillMaxWidth()) {
                    Spacer(
                        modifier = Modifier
                            .matchParentSize()
                            .drawBehind {
                                if (stageCenters.size >= 2) {
                                    val ordered = stageCenters.entries.sortedBy { it.key }.map { it.value }
                                    val x = ordered.first().x
                                    drawLine(
                                        color = colors.hairline,
                                        start = Offset(x, ordered.first().y),
                                        end = Offset(x, ordered.last().y),
                                        strokeWidth = 1.5.dp.toPx(),
                                        cap = StrokeCap.Round,
                                    )
                                }
                            },
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { columnCoords = it },
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        signalPath.stages.forEachIndexed { idx, stage ->
                            SignalStageRow(
                                stage = stage,
                                stageIndex = idx,
                                parentCoords = columnCoords,
                                onPositioned = { i, pt ->
                                    if (stageCenters[i] != pt) stageCenters[i] = pt
                                },
                            )
                        }
                    }
                }

                // Simple 1-line Bit Depth Check
                if (xRayMetrics != null && (xRayMetrics.hasMeasuredSamples || xRayMetrics.hasDynamicsSample)) {
                    val bitSummary = when {
                        xRayMetrics.hasMeasuredSamples && xRayMetrics.isPadded16Bit -> "Padded 16-bit in 24-bit file"
                        xRayMetrics.hasMeasuredSamples -> "True ${xRayMetrics.effectiveBitDepth}-bit audio"
                        else -> "Standard 16-bit audio"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.textPrimary.copy(alpha = 0.05f))
                            .border(0.5.dp, colors.hairline, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Bit Depth Check",
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
                            color = colors.textPrimary,
                        )
                        Text(
                            text = bitSummary,
                            style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.5.sp),
                            color = colors.textSecondary,
                        )
                    }
                }

                if (onInspectTrack != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.textPrimary.copy(alpha = 0.05f))
                            .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable {
                                onDismiss()
                                onInspectTrack()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Inspect this track",
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
                            color = colors.accent,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalSummaryRow(
    label: String,
    value: String,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
            color = colors.textSecondary,
        )
        Text(
            text = value,
            style = AcoustiQTypography.MonoBadge.copy(fontSize = 12.sp),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SignalStageRow(
    stage: SignalStage,
    stageIndex: Int,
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
    val (tokenLabel, tokenColor) = when (stage.state) {
        StageState.PASSED -> "Exact" to colors.textPrimary
        StageState.ACTIVE -> "Active" to colors.textPrimary
        StageState.BYPASSED -> "Bypassed" to colors.textSecondary
        StageState.LOSSY -> "Altered" to colors.textSecondary
        StageState.UNKNOWN -> EM_DASH to colors.textSecondary
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .onGloballyPositioned { coords ->
                    val root = parentCoords ?: return@onGloballyPositioned
                    val pos = root.localPositionOf(coords, Offset.Zero)
                    val center = Offset(pos.x + coords.size.width / 2f, pos.y + coords.size.height / 2f)
                    onPositioned(stageIndex, center)
                }
                .clip(RoundedCornerShape(8.dp))
                .background(if (colors.isDark) Color(0xFF232327) else colors.surfaceElevated)
                .border(0.5.dp, colors.hairline, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textPrimary.copy(alpha = 0.85f),
                modifier = Modifier.size(14.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stage.title,
                    style = AcoustiQTypography.RowSubtitle.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = colors.textSecondary,
                    maxLines = 1,
                )
                Text(
                    text = tokenLabel,
                    style = AcoustiQTypography.MonoBadge.copy(fontSize = 10.5.sp),
                    color = tokenColor,
                    maxLines = 1,
                )
            }
            Text(
                text = stage.value,
                style = AcoustiQTypography.RowTitle.copy(
                    fontSize = 13.5.sp,
                    fontFeatureSettings = "tnum",
                ),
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
                text = "24-bit activity",
                style = AcoustiQTypography.RowSubtitle.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                ),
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
                text = "Noise floor ${"%.1f".format(metrics.theoreticalSnrDb)} dB",
                style = AcoustiQTypography.MonoBadge,
                color = colors.textSecondary,
            )
        }
    }
}
