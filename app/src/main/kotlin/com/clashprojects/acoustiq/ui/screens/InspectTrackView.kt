package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.forensics.IntegrityVerifyState
import com.clashprojects.acoustiq.forensics.SpectrogramChannel
import com.clashprojects.acoustiq.forensics.SpectrogramScale
import com.clashprojects.acoustiq.forensics.TrackInspectState
import com.clashprojects.acoustiq.forensics.TrackVerdictKind
import com.clashprojects.acoustiq.forensics.WholeTrackReport
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.ui.components.InspectFailedCard
import com.clashprojects.acoustiq.ui.components.InspectPickerCard
import com.clashprojects.acoustiq.ui.components.InspectPillButton
import com.clashprojects.acoustiq.ui.components.InspectScanningCard
import com.clashprojects.acoustiq.ui.components.InspectTrackThumbnail
import com.clashprojects.acoustiq.ui.components.SpectrogramCanvas
import com.clashprojects.acoustiq.ui.components.SpectrogramFooterTabs
import com.clashprojects.acoustiq.ui.components.SpectrogramProbeReading
import com.clashprojects.acoustiq.ui.components.formatHzReadable
import com.clashprojects.acoustiq.ui.components.formatInspectDuration
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.AcoustiQWidthClass
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.LocalWindowWidthClass
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Single-track inspection view (`Inspect -> Track`) featuring a watermarked verdict hero card,
 * footer-controlled spectrogram, plain-English telemetry, and modal/sheet triggers.
 */
@Composable
fun InspectTrackView(
    state: TrackInspectState,
    integrityState: IntegrityVerifyState,
    onOpenSearchPicker: () -> Unit,
    onOpenFolderPicker: () -> Unit,
    onOpenSystemFiles: () -> Unit,
    onCancelScan: () -> Unit,
    onRescan: (AudioTrack) -> Unit,
    onVerifyIntegrity: () -> Unit,
    onPreviewCover: (AudioTrack) -> Unit,
    onPreviewLyrics: (AudioTrack) -> Unit,
    onOpenCoverAndLyrics: ((AudioTrack) -> Unit)? = null,
    onOpenGuide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (state) {
            TrackInspectState.Idle -> InspectPickerCard(
                onOpenSearchPicker = onOpenSearchPicker,
                onOpenFolderPicker = onOpenFolderPicker,
                onOpenSystemFiles = onOpenSystemFiles,
            )

            is TrackInspectState.Scanning -> InspectScanningCard(
                state = state,
                onCancel = onCancelScan,
            )

            is TrackInspectState.Failed -> InspectFailedCard(
                track = state.track,
                message = state.message,
                onRetry = { onRescan(state.track) },
                onChangeTrack = onOpenSearchPicker,
            )

            is TrackInspectState.Done -> FinishedReportLayout(
                track = state.track,
                report = state.report,
                integrityState = integrityState,
                onChangeTrack = onOpenSearchPicker,
                onRescan = { onRescan(state.track) },
                onVerifyIntegrity = onVerifyIntegrity,
                onPreviewCover = { onPreviewCover(state.track) },
                onPreviewLyrics = { onPreviewLyrics(state.track) },
                onOpenCoverAndLyrics = onOpenCoverAndLyrics?.let { cb -> { cb(state.track) } },
                onOpenGuide = onOpenGuide,
            )
        }
    }
}

@Composable
private fun FinishedReportLayout(
    track: AudioTrack,
    report: WholeTrackReport,
    integrityState: IntegrityVerifyState,
    onChangeTrack: () -> Unit,
    onRescan: () -> Unit,
    onVerifyIntegrity: () -> Unit,
    onPreviewCover: () -> Unit,
    onPreviewLyrics: () -> Unit,
    onOpenCoverAndLyrics: (() -> Unit)?,
    onOpenGuide: () -> Unit,
) {
    val isWide = LocalWindowWidthClass.current == AcoustiQWidthClass.EXPANDED

    if (isWide) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TrackHeaderCard(
                    track = track,
                    report = report,
                    onChangeTrack = onChangeTrack,
                )
                VerdictHeroCard(
                    report = report,
                    onRescan = onRescan,
                    onOpenGuide = onOpenGuide,
                )
                SpectrogramCard(report = report)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TelemetryLedgerCard(report = report)
                IntegrityAndExportCard(
                    report = report,
                    integrityState = integrityState,
                    onVerifyIntegrity = onVerifyIntegrity,
                    onPreviewCover = onPreviewCover,
                    onPreviewLyrics = onPreviewLyrics,
                    onOpenCoverAndLyrics = onOpenCoverAndLyrics,
                )
            }
        }
    } else {
        TrackHeaderCard(
            track = track,
            report = report,
            onChangeTrack = onChangeTrack,
        )
        VerdictHeroCard(
            report = report,
            onRescan = onRescan,
            onOpenGuide = onOpenGuide,
        )
        SpectrogramCard(report = report)
        TelemetryLedgerCard(report = report)
        IntegrityAndExportCard(
            report = report,
            integrityState = integrityState,
            onVerifyIntegrity = onVerifyIntegrity,
            onPreviewCover = onPreviewCover,
            onPreviewLyrics = onPreviewLyrics,
            onOpenCoverAndLyrics = onOpenCoverAndLyrics,
        )
    }
}

@Composable
private fun TrackHeaderCard(
    track: AudioTrack,
    report: WholeTrackReport,
    onChangeTrack: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        InspectTrackThumbnail(track = track, size = 44.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = report.title,
                style = AcoustiQTypography.RowTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${report.artist} · ${report.album}",
                style = AcoustiQTypography.RowSubtitle,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        InspectPillButton(label = "Change", onClick = onChangeTrack)
    }
}

@Composable
private fun VerdictHeroCard(
    report: WholeTrackReport,
    onRescan: () -> Unit,
    onOpenGuide: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val (statusWord, accentColor) = when (report.verdictKind) {
        TrackVerdictKind.GENUINE -> "Genuine" to colors.genuineEmerald
        TrackVerdictKind.SUSPICIOUS -> "Suspicious" to colors.suspiciousAmber
        TrackVerdictKind.FAKE -> "Fake" to colors.fakeCoral
        TrackVerdictKind.UNCLEAR -> "Unclear" to colors.suspiciousAmber
        TrackVerdictKind.LOSSY_EXPECTED -> "Lossy" to colors.textSecondary
    }
    val showPct = report.verdictKind != TrackVerdictKind.LOSSY_EXPECTED

    val bandwidthHint = when {
        !report.isLossless -> "Lossy bandwidth"
        report.cutoffHz != null && report.cutoffHz < 20_500f -> "Hard cutoff"
        report.reachHz >= 18_500f -> "Reaches near top"
        else -> "Natural roll-off"
    }
    val depthHint = when {
        !report.isLossless -> "Lossy stream"
        report.effectiveBitDepth < report.statedBitDepth -> "16-bit padded"
        else -> "Full depth used"
    }
    val drHint = when {
        report.dynamicRangeDb >= 12 -> "Open dynamics"
        report.dynamicRangeDb >= 8 -> "Moderate range"
        report.dynamicRangeDb >= 1 -> "Heavily compressed"
        else -> "Clip too short"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp)),
    ) {
        // Sharp, low-opacity circular seal tucked calmly below the top icon row
        VerdictWatermark(
            kind = report.verdictKind,
            tint = accentColor,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 12.dp, y = 26.dp),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Audio Check",
                    style = AcoustiQTypography.SectionHeader,
                    color = colors.textSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    QuietCardIcon(
                        onClick = onOpenGuide,
                        icon = Icons.AutoMirrored.Rounded.HelpOutline,
                    )
                    QuietCardIcon(
                        onClick = onRescan,
                        icon = Icons.Rounded.Refresh,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = statusWord,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                    )
                    if (showPct) {
                        Text(
                            text = "·",
                            style = AcoustiQTypography.RowSubtitle,
                            color = colors.textSecondary,
                        )
                        Text(
                            text = "${report.purityScore}%",
                            style = AcoustiQTypography.MonoTelemetry.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                        )
                    }
                }
                Text(
                    text = report.verdictTitle,
                    style = AcoustiQTypography.PlayerTitle.copy(fontSize = 18.sp, lineHeight = 23.sp),
                    color = colors.textPrimary,
                )
                Text(
                    text = report.verdictDetail,
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                    modifier = Modifier.fillMaxWidth(0.92f),
                )
            }

            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickStatCell(
                    label = "Bandwidth",
                    value = formatKhz(report.cutoffHz?.takeIf { it < 20_500f } ?: report.reachHz),
                    hint = bandwidthHint,
                    modifier = Modifier.weight(1f),
                )
                QuickStatCell(
                    label = "Bit Depth",
                    value = if (report.isLossless) "${report.effectiveBitDepth}-bit" else report.formatLabel,
                    hint = depthHint,
                    modifier = Modifier.weight(1f),
                )
                QuickStatCell(
                    label = "DYN. RANGE",
                    value = if (report.dynamicRangeDb > 0) "DR ${report.dynamicRangeDb}" else "N/A",
                    hint = drHint,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun QuietCardIcon(
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    val colors = LocalAcoustiQColors.current
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
private fun VerdictWatermark(
    kind: TrackVerdictKind,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(108.dp)) {
        val alphaTint = tint.copy(alpha = 0.065f)
        val strokeWidth = 2.4.dp.toPx()
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Butt, join = StrokeJoin.Miter)
        val w = size.width
        val h = size.height
        rotate(degrees = -8f) {
            drawCircle(
                color = alphaTint,
                radius = w * 0.41f,
                center = Offset(w * 0.5f, h * 0.5f),
                style = stroke,
            )
            when (kind) {
                TrackVerdictKind.GENUINE -> {
                    val path = Path().apply {
                        moveTo(w * 0.33f, h * 0.52f)
                        lineTo(w * 0.45f, h * 0.64f)
                        lineTo(w * 0.69f, h * 0.38f)
                    }
                    drawPath(path, alphaTint, style = stroke)
                }

                TrackVerdictKind.FAKE -> {
                    drawLine(alphaTint, Offset(w * 0.36f, h * 0.36f), Offset(w * 0.64f, h * 0.64f), strokeWidth = strokeWidth, cap = StrokeCap.Butt)
                    drawLine(alphaTint, Offset(w * 0.64f, h * 0.36f), Offset(w * 0.36f, h * 0.64f), strokeWidth = strokeWidth, cap = StrokeCap.Butt)
                }

                TrackVerdictKind.SUSPICIOUS, TrackVerdictKind.UNCLEAR -> {
                    drawLine(alphaTint, Offset(w * 0.5f, h * 0.30f), Offset(w * 0.5f, h * 0.56f), strokeWidth = strokeWidth, cap = StrokeCap.Butt)
                    val dot = strokeWidth * 1.15f
                    drawRect(
                        color = alphaTint,
                        topLeft = Offset(w * 0.5f - dot / 2f, h * 0.64f),
                        size = androidx.compose.ui.geometry.Size(dot, dot),
                    )
                }

                TrackVerdictKind.LOSSY_EXPECTED -> {
                    drawLine(alphaTint, Offset(w * 0.36f, h * 0.43f), Offset(w * 0.36f, h * 0.59f), strokeWidth = strokeWidth, cap = StrokeCap.Butt)
                    drawLine(alphaTint, Offset(w * 0.50f, h * 0.33f), Offset(w * 0.50f, h * 0.67f), strokeWidth = strokeWidth, cap = StrokeCap.Butt)
                    drawLine(alphaTint, Offset(w * 0.64f, h * 0.40f), Offset(w * 0.64f, h * 0.60f), strokeWidth = strokeWidth, cap = StrokeCap.Butt)
                }
            }
        }
    }
}

@Composable
private fun QuickStatCell(
    label: String,
    value: String,
    hint: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = hint,
            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.sp),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SpectrogramCard(report: WholeTrackReport) {
    val colors = LocalAcoustiQColors.current
    val hasStereo = report.spectrogram.logLeft != null
    var scale by remember(report) { mutableStateOf(SpectrogramScale.LOG) }
    var channel by remember(report) { mutableStateOf(SpectrogramChannel.ALL) }
    var probe by remember(report) { mutableStateOf<SpectrogramProbeReading?>(null) }

    val grid = report.spectrogram.grid(channel, scale) ?: report.spectrogram.logAll
    val cutoffLine = report.cutoffHz?.takeIf { it < 20_500f }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Spectrogram",
                style = AcoustiQTypography.RowTitle,
                color = colors.textPrimary,
            )
            cutoffLine?.let { hz ->
                Text(
                    text = "Cutoff ${formatKhz(hz)}",
                    style = AcoustiQTypography.MonoTelemetry,
                    color = colors.fakeCoral,
                )
            }
        }

        SpectrogramCanvas(
            grid = grid,
            columns = report.spectrogram.columns,
            rows = report.spectrogram.rows,
            nyquistHz = report.spectrogram.nyquistHz,
            durationMs = report.durationMs,
            scale = scale,
            cutoffHz = report.cutoffHz,
            accentColor = colors.accent,
            showAxes = true,
            height = 196.dp,
            onProbeChanged = { probe = it },
        )

        val currentProbe = probe
        if (currentProbe != null) {
            Text(
                text = "${formatInspectDuration(currentProbe.timeMs)}  ·  ${formatHzReadable(currentProbe.freqHz)}  ·  ${currentProbe.db.roundToInt()} dB",
                style = AcoustiQTypography.MonoTelemetry,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Text(
                text = "Tap or drag on the chart to read frequency and volume",
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpectrogramFooterTabs(
                options = listOf("Log" to SpectrogramScale.LOG, "Linear" to SpectrogramScale.LINEAR),
                selected = scale,
                separator = "/",
                onSelect = { scale = it },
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
}

@Composable
private fun TelemetryLedgerCard(report: WholeTrackReport) {
    val colors = LocalAcoustiQColors.current
    val sizeMb = report.fileSizeBytes / (1024.0 * 1024.0)
    val rateStr = String.format(Locale.US, "%.1f kHz", report.sampleRate / 1000.0)
    val bitInfo = if (report.isLossless) "${report.statedBitDepth}-bit" else "Lossy"

    val peakHint = when {
        report.clippedRuns > 0 -> "Clipped peaks (> 0 dB)"
        report.peakDb > 0f -> "Peaks past 0 dB"
        else -> "No clipping"
    }
    val stereoValue = report.stereoCorrelation?.let { String.format(Locale.US, "%+.2f", it) } ?: "1 ch"
    val stereoHint = report.stereoCorrelation?.let { c ->
        when {
            c >= 0.85f -> "Narrow stereo"
            c >= 0.25f -> "Wide stereo"
            c >= -0.1f -> "Very wide stereo"
            else -> "Out of phase"
        }
    } ?: "Mono channel"

    val md5Hash = report.audioMd5?.takeIf { it.isNotBlank() }
    val md5Text = md5Hash?.let { "${it.take(8)}...${it.takeLast(8)}" }
        ?: if (report.formatLabel == "FLAC") "Not stored" else "Not used"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Audio Telemetry",
            style = AcoustiQTypography.SectionHeader,
            color = colors.textSecondary,
        )

        LedgerRow("Format & Rate", "${report.formatLabel} · Stream specs", "$rateStr / $bitInfo")
        LedgerDivider()
        LedgerRow("Bitrate & Size", "Average file rate", "${report.bitrateKbps} kbps · ${String.format(Locale.US, "%.1f MB", sizeMb)}")
        LedgerDivider()
        LedgerRow("Loudness", "Song loudness", String.format(Locale.US, "%.1f LUFS", report.loudnessLufs))
        LedgerDivider()
        LedgerRow("True Peak & Clips", peakHint, "${String.format(Locale.US, "%+.1f dBTP", report.peakDb)} · ${report.clippedRuns} clips")
        LedgerDivider()
        LedgerRow("Stereo Phase", stereoHint, stereoValue)
        LedgerDivider()
        LedgerRow(
            label = "Audio Checksum",
            hint = if (md5Hash != null) "FLAC file fingerprint" else "File status",
            value = md5Text,
            monoValue = md5Hash != null,
        )
    }
}

@Composable
private fun IntegrityAndExportCard(
    report: WholeTrackReport,
    integrityState: IntegrityVerifyState,
    onVerifyIntegrity: () -> Unit,
    onPreviewCover: () -> Unit,
    onPreviewLyrics: () -> Unit,
    onOpenCoverAndLyrics: (() -> Unit)? = null,
) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Integrity & Export",
            style = AcoustiQTypography.SectionHeader,
            color = colors.textSecondary,
        )

        val running = integrityState is IntegrityVerifyState.Running
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (running) colors.surfaceElevated else colors.accent)
                .clickable(enabled = !running, onClick = onVerifyIntegrity)
                .padding(vertical = 11.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (running) "Checking audio frames..." else "Verify Audio Integrity",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (running) colors.textSecondary else colors.onAccent,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ExportButtonTile(
                label = "Export Cover",
                subLabel = if (report.hasCover) null else "None embedded",
                onClick = onPreviewCover,
                modifier = Modifier.weight(1f),
            )
            ExportButtonTile(
                label = "Export Lyrics",
                subLabel = if (report.hasLyrics) null else "None found",
                onClick = onPreviewLyrics,
                modifier = Modifier.weight(1f),
            )
        }

        if (onOpenCoverAndLyrics != null) {
            ExportButtonTile(
                label = "Cover & lyrics",
                subLabel = null,
                onClick = onOpenCoverAndLyrics,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ExportButtonTile(
    label: String,
    subLabel: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceElevated)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = if (subLabel == null) 11.dp else 8.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = if (subLabel == null) colors.textPrimary else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (subLabel != null) {
            Text(
                text = subLabel,
                fontSize = 10.5.sp,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LedgerRow(
    label: String,
    hint: String,
    value: String,
    monoValue: Boolean = true,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(
                text = label,
                style = AcoustiQTypography.RowSubtitle.copy(color = colors.textPrimary, fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = hint,
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = value,
            style = if (monoValue) AcoustiQTypography.MonoTelemetry else AcoustiQTypography.RowSubtitle,
            color = if (monoValue) colors.textPrimary else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LedgerDivider() {
    val colors = LocalAcoustiQColors.current
    HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
}

private fun formatKhz(hz: Float): String {
    val tenths = (hz / 100f).roundToInt()
    return "${tenths / 10}.${tenths % 10} kHz"
}
