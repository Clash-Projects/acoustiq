package com.clashprojects.acoustiq.ui.components

import android.Manifest
import android.content.Context
import android.media.AudioManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.clashprojects.acoustiq.playback.EM_DASH
import com.clashprojects.acoustiq.playback.OutputDeviceOption
import com.clashprojects.acoustiq.playback.OutputRoute
import com.clashprojects.acoustiq.playback.SignalPathReport
import com.clashprojects.acoustiq.playback.SignalPathVerdict
import com.clashprojects.acoustiq.playback.UsbDacMonitor
import com.clashprojects.acoustiq.ui.chrome.frostedPopupSurface
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlin.math.roundToInt

/**
 * AcoustiQ Output & Gain sheet:
 * places live volume / USB DAC gain control at the top, followed by available hardware endpoints,
 * Bluetooth name permission check (Android 12+), and a direct Signal Path summary link.
 */
@Composable
fun AudioOutputSheet(
    availableOutputs: List<OutputDeviceOption>,
    signalPath: SignalPathReport,
    isEqActive: Boolean = false,
    isCrossfeedActive: Boolean = false,
    onRefreshOutputs: () -> Unit,
    onOpenEqualizer: () -> Unit = {},
    onToggleCrossfeed: () -> Unit = {},
    onOpenSignalPath: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val context = LocalContext.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val maxVol = remember(audioManager) {
        (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
    }
    var volumeFraction by remember(audioManager) {
        val current = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: maxVol
        mutableFloatStateOf((current.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f))
    }
    var hasBtPerm by remember(context) {
        mutableStateOf(UsbDacMonitor.hasBluetoothNamePermission(context))
    }
    val btPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasBtPerm = granted || UsbDacMonitor.hasBluetoothNamePermission(context)
        if (granted) onRefreshOutputs()
    }

    val overlayActive = LocalOverlayActive.current
    val progress = rememberOverlayProgress()
    val scale = lerp(0.94f, 1f, progress)
    val alpha = progress.coerceIn(0f, 1f)
    BackHandler(enabled = overlayActive, onBack = onDismiss)

    val verdictLabel = when (signalPath.verdict) {
        SignalPathVerdict.BIT_PERFECT -> "Bit-Exact"
        SignalPathVerdict.DIRECT_TO_HAL -> "Direct HAL"
        SignalPathVerdict.MIXED_OR_LOSSY -> "System Mixer"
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
                onClick = { if (overlayActive) onDismiss() },
            )
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 20.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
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
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = "Audio Output",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 18.sp),
                        color = colors.textPrimary,
                    )
                    Text(
                        text = signalPath.endpointLabel.takeIf { it != EM_DASH } ?: "Phone Speaker",
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onRefreshOutputs,
                        modifier = Modifier
                            .size(32.dp)
                            .pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh outputs",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp),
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
            }

            // 1. Volume / Hardware Gain control
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.textPrimary.copy(alpha = 0.05f))
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = if (signalPath.hardwareVolumeActive) "USB DAC hardware gain" else "Media volume",
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
                            color = colors.textPrimary,
                        )
                    }
                    Text(
                        text = "${(volumeFraction * 100f).roundToInt()}%",
                        style = AcoustiQTypography.MonoBadge,
                        color = colors.textPrimary,
                    )
                }

                TactileVolumeBar(
                    fraction = volumeFraction,
                    activeColor = colors.accent,
                    trackColor = colors.hairline,
                    onFractionChange = { next ->
                        volumeFraction = next
                        val step = (next * maxVol).roundToInt().coerceIn(0, maxVol)
                        runCatching {
                            audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, step, 0)
                        }
                    },
                )
            }

            // 2. Output endpoints
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.textPrimary.copy(alpha = 0.05f))
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(14.dp)),
            ) {
                if (availableOutputs.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.PhoneAndroid, null, tint = colors.textPrimary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Phone Speaker", style = AcoustiQTypography.RowTitle, color = colors.textPrimary)
                            Text("Internal speaker output", style = AcoustiQTypography.RowSubtitle, color = colors.textSecondary)
                        }
                        Icon(Icons.Rounded.Check, null, tint = colors.accent, modifier = Modifier.size(18.dp))
                    }
                } else {
                    availableOutputs.forEachIndexed { idx, device ->
                        val icon = when (device.route) {
                            OutputRoute.USB_DIRECT -> Icons.Rounded.Usb
                            OutputRoute.BLUETOOTH_A2DP, OutputRoute.BLUETOOTH_LE -> Icons.Rounded.Bluetooth
                            OutputRoute.WIRED_HEADSET -> Icons.Rounded.Headphones
                            OutputRoute.SPEAKER -> Icons.Rounded.PhoneAndroid
                            OutputRoute.OBOE_MMAP, OutputRoute.AUDIOTRACK_MIXER, OutputRoute.UNKNOWN -> Icons.Rounded.Speaker
                        }
                        val ratesLabel = if (device.sampleRatesHz.isNotEmpty()) {
                            device.sampleRatesHz.take(4).joinToString(" / ") { "${it / 1000}k" }
                        } else {
                            device.route.displayName
                        }
                        val latencyLabel = if (device.estimatedLatencyMs > 0) " · ~${device.estimatedLatencyMs} ms" else ""
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (device.isActive) colors.accent.copy(alpha = 0.18f) else colors.surface),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (device.isActive) colors.accent else colors.textSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                            ) {
                                Text(
                                    text = device.label,
                                    style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (device.isActive) "Active · $ratesLabel$latencyLabel" else "${device.route.displayName} · $ratesLabel",
                                    style = AcoustiQTypography.RowSubtitle.copy(
                                        fontSize = 11.5.sp,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (device.isActive) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Active",
                                    tint = colors.accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        if (idx < availableOutputs.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                color = colors.hairline,
                                thickness = 0.5.dp,
                            )
                        }
                    }
                }

                if (!hasBtPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        color = colors.hairline,
                        thickness = 0.5.dp,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { btPermLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Show Bluetooth device names",
                            style = AcoustiQTypography.RowSubtitle.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = colors.accent,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // 3. Connected quick audio controls (Equalizer + Crossfeed)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isEqActive) colors.accent else colors.textPrimary.copy(alpha = 0.05f))
                        .border(0.5.dp, if (isEqActive) colors.accent else colors.hairline, RoundedCornerShape(12.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable {
                            onDismiss()
                            onOpenEqualizer()
                        }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = if (isEqActive) colors.onAccent else colors.textPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Equalizer",
                        fontSize = 13.sp,
                        fontWeight = if (isEqActive) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isEqActive) colors.onAccent else colors.textPrimary,
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isCrossfeedActive) colors.accent else colors.textPrimary.copy(alpha = 0.05f))
                        .border(0.5.dp, if (isCrossfeedActive) colors.accent else colors.hairline, RoundedCornerShape(12.dp))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(onClick = onToggleCrossfeed)
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Headphones,
                        contentDescription = null,
                        tint = if (isCrossfeedActive) colors.onAccent else colors.textPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Crossfeed",
                        fontSize = 13.sp,
                        fontWeight = if (isCrossfeedActive) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isCrossfeedActive) colors.onAccent else colors.textPrimary,
                    )
                }
            }

            // 4. Signal Path summary link
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.textPrimary.copy(alpha = 0.05f))
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(14.dp))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable {
                        onDismiss()
                        onOpenSignalPath()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Signal Path",
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary,
                        )
                        Text(
                            text = verdictLabel,
                            style = AcoustiQTypography.MonoBadge.copy(fontSize = 10.5.sp),
                            color = verdictColor,
                        )
                    }
                    Text(
                        text = if (signalPath.outputRateHz > 0) {
                            "${signalPath.outputBitDepth}-bit PCM · ${signalPath.outputRateHz / 1000.0} kHz"
                        } else {
                            "Inspect active stages"
                        },
                        style = AcoustiQTypography.MonoBadge,
                        color = colors.textSecondary,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun TactileVolumeBar(
    fraction: Float,
    activeColor: Color,
    trackColor: Color,
    onFractionChange: (Float) -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    val barHeight by animateFloatAsState(
        targetValue = if (dragging) 12f else 8f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 460f),
        label = "volumeBarHeight",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val next = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onFractionChange(next)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val next = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onFractionChange(next)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp),
        ) {
            val h = barHeight.dp.toPx()
            val top = (size.height - h) / 2f
            val corner = CornerRadius(h / 2f, h / 2f)
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(0f, top),
                size = Size(size.width, h),
                cornerRadius = corner,
            )
            val fillW = (size.width * fraction.coerceIn(0f, 1f)).coerceAtLeast(if (fraction > 0f) h else 0f)
            if (fillW > 0f) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(0f, top),
                    size = Size(fillW, h),
                    cornerRadius = corner,
                )
            }
        }
    }
}
