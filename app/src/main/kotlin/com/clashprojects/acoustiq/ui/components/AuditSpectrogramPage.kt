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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.clashprojects.acoustiq.forensics.InspectRepository
import com.clashprojects.acoustiq.forensics.SpectrogramChannel
import com.clashprojects.acoustiq.forensics.SpectrogramScale
import com.clashprojects.acoustiq.forensics.TrackAuditRecord
import com.clashprojects.acoustiq.forensics.WholeTrackDecoder
import com.clashprojects.acoustiq.forensics.WholeTrackReport
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.ui.chrome.frostedPopupSurface
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlin.math.roundToInt

/**
 * Centered frosted spectrogram overlay opened cleanly over the still Audit detail sheet.
 * Reuses cached Full Scan reports instantly or decodes live and caches the result.
 */
@Composable
fun AuditSpectrogramOverlay(
    record: TrackAuditRecord,
    targetTrack: AudioTrack?,
    inspectRepository: InspectRepository,
    onDismiss: () -> Unit,
    onOpenFullReport: (WholeTrackReport?) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val context = LocalContext.current
    val overlayActive = LocalOverlayActive.current
    val progress = rememberOverlayProgress()
    val scale = lerp(0.96f, 1f, progress)
    val alpha = progress.coerceIn(0f, 1f)
    BackHandler(enabled = overlayActive, onBack = onDismiss)

    var report by remember(record.key) {
        mutableStateOf(targetTrack?.let { inspectRepository.getCachedReport(it) })
    }
    var previewGrid by remember(record.key) { mutableStateOf<ByteArray?>(null) }
    var decodedMs by remember(record.key) { mutableLongStateOf(0L) }
    var totalMs by remember(record.key) { mutableLongStateOf((targetTrack?.durationMs ?: 0L).coerceAtLeast(1_000L)) }
    var failed by remember(record.key) { mutableStateOf(targetTrack == null) }
    var retryToken by remember(record.key) { mutableIntStateOf(0) }

    LaunchedEffect(record.key, retryToken) {
        val track = targetTrack ?: run {
            failed = true
            return@LaunchedEffect
        }
        val cached = inspectRepository.getCachedReport(track)
        if (cached != null) {
            report = cached
            failed = false
            return@LaunchedEffect
        }
        failed = false
        decodedMs = 0L
        totalMs = track.durationMs.coerceAtLeast(1_000L)
        previewGrid = null
        val analyzed = WholeTrackDecoder.analyzeTrack(context, track) { dec, tot, preview ->
            decodedMs = dec
            totalMs = tot
            if (preview != null) previewGrid = preview
        }
        if (analyzed != null) {
            inspectRepository.cacheReport(track, analyzed)
            report = analyzed
        } else {
            failed = true
        }
    }

    val currentReport = report
    var specScale by remember(record.key) { mutableStateOf(SpectrogramScale.LOG) }
    var channel by remember(record.key) { mutableStateOf(SpectrogramChannel.ALL) }
    var probe by remember(currentReport) { mutableStateOf<SpectrogramProbeReading?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f * alpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (overlayActive) onDismiss() },
            )
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 500.dp)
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
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.hairline, RoundedCornerShape(10.dp))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Close spectrogram",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = record.title,
                    style = AcoustiQTypography.RowTitle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                AuditStatusBadge(kind = record.verdictKind, score = record.purityScore)
            }

            when {
                currentReport != null -> {
                    val hasStereo = currentReport.spectrogram.logLeft != null
                    val grid = currentReport.spectrogram.grid(channel, specScale) ?: currentReport.spectrogram.logAll
                    val bandwidthHz = currentReport.cutoffHz?.takeIf { it < 20_500f } ?: currentReport.reachHz

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surface)
                            .border(0.5.dp, colors.hairline, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SpectrogramCanvas(
                            grid = grid,
                            columns = currentReport.spectrogram.columns,
                            rows = currentReport.spectrogram.rows,
                            nyquistHz = currentReport.spectrogram.nyquistHz,
                            durationMs = currentReport.durationMs,
                            scale = specScale,
                            cutoffHz = currentReport.cutoffHz,
                            accentColor = colors.accent,
                            showAxes = true,
                            height = 186.dp,
                            onProbeChanged = { probe = it },
                        )
                        val currentProbe = probe
                        Text(
                            text = if (currentProbe != null) {
                                "${formatInspectDuration(currentProbe.timeMs)}  ·  ${formatHzReadable(currentProbe.freqHz)}  ·  ${currentProbe.db.roundToInt()} dB"
                            } else {
                                "Tap or drag to read frequency and volume"
                            },
                            style = if (currentProbe != null) {
                                AcoustiQTypography.MonoTelemetry
                            } else {
                                AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp)
                            },
                            color = if (currentProbe != null) colors.textPrimary else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SpectrogramFooterTabs(
                                options = listOf("Log" to SpectrogramScale.LOG, "Linear" to SpectrogramScale.LINEAR),
                                selected = specScale,
                                separator = "/",
                                onSelect = { specScale = it },
                            )
                            if (hasStereo) {
                                SpectrogramFooterTabs(
                                    options = listOf(
                                        "Mix" to SpectrogramChannel.ALL,
                                        "L" to SpectrogramChannel.LEFT,
                                        "R" to SpectrogramChannel.RIGHT,
                                    ),
                                    selected = channel,
                                    separator = null,
                                    onSelect = { channel = it },
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SpectrogramStatTile(
                            label = "BANDWIDTH",
                            value = formatHzReadable(bandwidthHz),
                            modifier = Modifier.weight(1f),
                        )
                        SpectrogramStatTile(
                            label = "BIT DEPTH",
                            value = "${currentReport.effectiveBitDepth}-bit",
                            modifier = Modifier.weight(1f),
                        )
                        SpectrogramStatTile(
                            label = "DYN. RANGE",
                            value = if (currentReport.dynamicRangeDb > 0) "DR ${currentReport.dynamicRangeDb}" else "N/A",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "Full report",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onOpenFullReport(currentReport) }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }

                failed -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surface)
                            .border(0.5.dp, colors.hairline, RoundedCornerShape(14.dp))
                            .padding(horizontal = 16.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Could not build spectrogram for this file.",
                            style = AcoustiQTypography.RowSubtitle,
                            color = colors.textSecondary,
                        )
                        if (targetTrack != null) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceElevated)
                                    .border(0.5.dp, colors.hairline, RoundedCornerShape(10.dp))
                                    .clickable { retryToken++ }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Try again",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary,
                                )
                            }
                        }
                    }
                }

                else -> {
                    val frac = (decodedMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                    val pct = (frac * 100f).roundToInt()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surface)
                            .border(0.5.dp, colors.hairline, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SpectrogramCanvas(
                            grid = previewGrid,
                            nyquistHz = (targetTrack?.sampleRate ?: 48_000) / 2f,
                            durationMs = totalMs,
                            scale = SpectrogramScale.LOG,
                            accentColor = colors.accent,
                            showAxes = false,
                            height = 186.dp,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceElevated),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac.coerceAtLeast(0.02f))
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Drawing spectrogram · $pct%",
                                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                                color = colors.textSecondary,
                            )
                            Text(
                                text = "${formatInspectDuration(decodedMs)} / ${formatInspectDuration(totalMs)}",
                                style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 11.5.sp),
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpectrogramStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(colors.surfaceElevated)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(11.dp))
            .padding(vertical = 8.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp,
            color = colors.textSecondary.copy(alpha = 0.68f),
            maxLines = 1,
        )
        Text(
            text = value,
            style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
            maxLines = 1,
        )
    }
}
