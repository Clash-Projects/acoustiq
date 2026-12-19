package com.clashprojects.acoustiq.ui.components

import android.os.Environment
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.clashprojects.acoustiq.forensics.AuditHelpers
import com.clashprojects.acoustiq.forensics.AuditLibraryScanMode
import com.clashprojects.acoustiq.forensics.AuditScanMode
import com.clashprojects.acoustiq.forensics.AuditVerdictKind
import com.clashprojects.acoustiq.forensics.TrackAuditRecord
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.ui.chrome.frostedPopupSurface
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import java.io.File
import kotlin.math.roundToInt

private enum class AuditSourceChoice { LIBRARY, MUSIC, DOWNLOADS }

/**
 * Fixed-height bottom sheet for picking an audit source and scan depth with zero layout jumps.
 */
@Composable
fun StartAuditSheet(
    libraryLosslessTracks: List<AudioTrack>,
    libraryLossyCount: Int,
    existingRecords: Map<String, TrackAuditRecord>,
    onStartLibrary: (AuditScanMode) -> Unit,
    onForceRescanAll: (AuditScanMode) -> Unit,
    onStartFolder: (File, String, AuditScanMode) -> Unit,
    onPickCustomFolder: (AuditScanMode) -> Unit,
    onOpenModeGuide: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    var selectedSource by remember { mutableStateOf(AuditSourceChoice.LIBRARY) }
    var selectedMode by remember { mutableStateOf(AuditScanMode.QUICK) }

    val musicDir = remember {
        @Suppress("DEPRECATION")
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
    }
    val downloadsDir = remember {
        @Suppress("DEPRECATION")
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    }

    val libraryLosslessCount = libraryLosslessTracks.size
    val skipText = if (libraryLossyCount == 1) "1 lossy skipped" else "$libraryLossyCount lossy skipped"
    val rescanCtx = remember(libraryLosslessTracks, existingRecords, selectedMode) {
        AuditHelpers.computeRescanContext(libraryLosslessTracks, existingRecords, selectedMode)
    }
    val hasExistingForLibrary = rescanCtx.alreadyScanned > 0 || rescanCtx.staleCount > 0
    val showRescanAllButton = selectedSource == AuditSourceChoice.LIBRARY && hasExistingForLibrary

    val primaryButtonLabel = when {
        selectedSource != AuditSourceChoice.LIBRARY -> "Start ${selectedMode.label}"
        !hasExistingForLibrary -> "Start ${selectedMode.label}"
        rescanCtx.toScan == 0 -> "Check Library"
        else -> {
            val noun = if (rescanCtx.toScan == 1) "Track" else "Tracks"
            "Scan ${rescanCtx.toScan} New $noun"
        }
    }

    val contextHint = when (selectedSource) {
        AuditSourceChoice.LIBRARY -> when {
            !hasExistingForLibrary -> AuditHelpers.formatEstimate(libraryLosslessCount, selectedMode)
            rescanCtx.toScan == 0 -> "All $libraryLosslessCount tracks up to date"
            else -> {
                val estSec = (rescanCtx.toScan * selectedMode.estSecondsPerTrack).roundToInt().coerceAtLeast(1)
                val estLabel = if (estSec < 60) "~${estSec}s" else "~${(estSec / 60f).roundToInt()}m"
                "${rescanCtx.alreadyScanned} checked · ${rescanCtx.toScan} to scan ($estLabel)"
            }
        }
        AuditSourceChoice.MUSIC -> "Checks lossless files inside Music"
        AuditSourceChoice.DOWNLOADS -> "Checks lossless files inside Downloads"
    }

    AcoustiQModalSheet(onDismiss = onDismiss, maxWidth = 520.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Start Audio Audit",
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 17.sp),
                    color = colors.textPrimary,
                )
                Text(
                    text = "Choose a source and scan depth.",
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                )
            }

            SectionMiniLabel("SOURCE")

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SourceOptionRow(
                    icon = Icons.Rounded.LibraryMusic,
                    title = "Indexed Library",
                    subtitle = "$libraryLosslessCount lossless · $skipText",
                    selected = selectedSource == AuditSourceChoice.LIBRARY,
                    onClick = { selectedSource = AuditSourceChoice.LIBRARY },
                )
                SourceOptionRow(
                    icon = Icons.Rounded.MusicNote,
                    title = "Music Folder",
                    subtitle = musicDir.path.replace("/storage/emulated/0", ""),
                    selected = selectedSource == AuditSourceChoice.MUSIC,
                    onClick = { selectedSource = AuditSourceChoice.MUSIC },
                )
                SourceOptionRow(
                    icon = Icons.Rounded.Download,
                    title = "Downloads Folder",
                    subtitle = downloadsDir.path.replace("/storage/emulated/0", ""),
                    selected = selectedSource == AuditSourceChoice.DOWNLOADS,
                    onClick = { selectedSource = AuditSourceChoice.DOWNLOADS },
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surface)
                        .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
                        .clickable {
                            onDismiss()
                            onPickCustomFolder(selectedMode)
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SourceIconBox(icon = Icons.Rounded.FolderOpen, selected = false)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = "Choose Folder",
                            style = AcoustiQTypography.RowSubtitle.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = "Browse any device folder",
                            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp),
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionMiniLabel("SCAN DEPTH")
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable(onClick = onOpenModeGuide),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                        contentDescription = "Compare scan modes",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AuditScanMode.entries.forEach { mode ->
                    val active = selectedMode == mode
                    val modeIcon = if (mode == AuditScanMode.QUICK) Icons.Rounded.Bolt else Icons.Rounded.GraphicEq
                    val modeTint = if (mode == AuditScanMode.QUICK) colors.suspiciousAmber else colors.genuineEmerald
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surface)
                            .border(
                                width = if (active) 1.dp else 0.5.dp,
                                color = if (active) modeTint else colors.hairline,
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable { selectedMode = mode }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = modeIcon,
                            contentDescription = null,
                            tint = if (active) modeTint else colors.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = mode.label,
                                style = AcoustiQTypography.RowSubtitle.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                            )
                            Text(
                                text = if (mode == AuditScanMode.QUICK) "5 slices · ~0.5s" else "Whole · ~8s",
                                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.sp),
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showRescanAllButton) {
                        Box(
                            modifier = Modifier
                                .weight(0.38f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surfaceElevated)
                                .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
                                .clickable {
                                    onForceRescanAll(selectedMode)
                                    onDismiss()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Re-scan all",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(if (showRescanAllButton) 0.62f else 1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.accent)
                            .clickable {
                                when (selectedSource) {
                                    AuditSourceChoice.LIBRARY -> onStartLibrary(selectedMode)
                                    AuditSourceChoice.MUSIC -> onStartFolder(musicDir, "Music", selectedMode)
                                    AuditSourceChoice.DOWNLOADS -> onStartFolder(downloadsDir, "Downloads", selectedMode)
                                }
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = primaryButtonLabel,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onAccent,
                            maxLines = 1,
                        )
                    }
                }
                Text(
                    text = contextHint,
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Centered frosted dialog comparing Quick Scan vs. Full Scan without stretching the Start Audit sheet.
 */
@Composable
fun ScanModeGuideOverlay(onDismiss: () -> Unit) {
    val colors = LocalAcoustiQColors.current
    val overlayActive = LocalOverlayActive.current
    val progress = rememberOverlayProgress()
    val scale = lerp(0.95f, 1f, progress)
    val alpha = progress.coerceIn(0f, 1f)
    BackHandler(enabled = overlayActive, onBack = onDismiss)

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
            .padding(horizontal = 24.dp, vertical = 24.dp),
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
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Quick vs Full Scan",
                style = AcoustiQTypography.RowTitle.copy(fontSize = 16.5.sp),
                color = colors.textPrimary,
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GuideComparisonRow(
                    number = "1",
                    tint = colors.suspiciousAmber,
                    title = "Quick Scan",
                    detail = "Checks 5 spots per song. Fast for big libraries.",
                )
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                GuideComparisonRow(
                    number = "2",
                    tint = colors.genuineEmerald,
                    title = "Full Scan",
                    detail = "Reads every second and saves the spectrogram chart.",
                )
            }

            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.accent)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Got it",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onAccent,
                )
            }
        }
    }
}

@Composable
private fun GuideComparisonRow(
    number: String,
    tint: Color,
    title: String,
    detail: String,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = "$number.",
            style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
            color = tint,
            modifier = Modifier.padding(top = 1.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
            )
            Text(
                text = detail,
                fontSize = 12.sp,
                color = colors.textSecondary,
            )
        }
    }
}

/**
 * Calm static detail sheet for one audited track.
 * Opening the spectrogram launches a separate centered overlay so this sheet never stretches or slides.
 */
@Composable
fun AuditTrackDetailSheet(
    record: TrackAuditRecord,
    matchingTrack: AudioTrack?,
    onOpenSpectrogram: () -> Unit,
    onRescan: (AuditScanMode) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    var chosenRescanMode by remember(record.key) { mutableStateOf(record.scanMode) }

    val accentColor = when (record.verdictKind) {
        AuditVerdictKind.GENUINE -> colors.genuineEmerald
        AuditVerdictKind.SUSPICIOUS, AuditVerdictKind.UNCLEAR -> colors.suspiciousAmber
        AuditVerdictKind.FAKE, AuditVerdictKind.ERROR -> colors.fakeCoral
    }
    val cutoffText = record.cutoffHz?.takeIf { it < 20_500f }?.let { formatKhzAudit(it) }
        ?: if (record.reachHz > 0f) formatKhzAudit(record.reachHz) else "N/A"
    val md5Text = record.audioMd5?.takeIf { it.isNotBlank() }?.let {
        if (it.length > 18) "${it.take(8)}...${it.takeLast(8)}" else it
    } ?: "Not stored"
    val scanBadgeMode = if (record.scanMode == AuditScanMode.QUICK) {
        AuditLibraryScanMode.QUICK
    } else {
        AuditLibraryScanMode.FULL
    }

    AcoustiQModalSheet(onDismiss = onDismiss, maxWidth = 520.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (matchingTrack != null) {
                    InspectTrackThumbnail(track = matchingTrack, size = 44.dp)
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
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
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.title,
                        style = AcoustiQTypography.RowTitle,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${record.artist} · ${record.album}",
                        style = AcoustiQTypography.RowSubtitle,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                AuditStatusBadge(kind = record.verdictKind, score = record.purityScore)
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = record.verdictTitle,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                )
                Text(
                    text = record.verdictDetail,
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                )
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                AuditKvRow("Sound Cutoff", cutoffText, mono = cutoffText != "N/A")
                AuditKvRow("Bit Depth", "${record.effectiveBitDepth}-bit", mono = true)
                AuditKvRow("Audio Checksum", md5Text, mono = record.audioMd5 != null)
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Scan Method",
                        style = AcoustiQTypography.RowSubtitle,
                        color = colors.textSecondary,
                    )
                    ScanModeBadge(mode = scanBadgeMode)
                }
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.accent)
                    .clickable(onClick = onOpenSpectrogram),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = colors.onAccent,
                    modifier = Modifier
                        .padding(end = 7.dp)
                        .size(17.dp),
                )
                Text(
                    text = "View Spectrogram",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onAccent,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.hairline, RoundedCornerShape(10.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    MiniModePill(
                        label = "Quick",
                        selected = chosenRescanMode == AuditScanMode.QUICK,
                        isQuick = true,
                        onClick = { chosenRescanMode = AuditScanMode.QUICK },
                        modifier = Modifier.weight(1f),
                    )
                    MiniModePill(
                        label = "Full",
                        selected = chosenRescanMode == AuditScanMode.FULL,
                        isQuick = false,
                        onClick = { chosenRescanMode = AuditScanMode.FULL },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surface)
                        .border(0.5.dp, colors.hairline, RoundedCornerShape(10.dp))
                        .clickable {
                            onDismiss()
                            onRescan(chosenRescanMode)
                        }
                        .padding(horizontal = 13.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "Re-scan",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.fakeCoral.copy(alpha = 0.12f))
                        .clickable {
                            onDismiss()
                            onDelete()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete file",
                        tint = colors.fakeCoral,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniModePill(
    label: String,
    selected: Boolean,
    isQuick: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val isDark = colors.canvas.red < 0.2f
    val bg = when {
        !selected -> Color.Transparent
        isQuick && isDark -> Color(0xFF3D2B10)
        isQuick -> Color(0xFFFEF3C7)
        isDark -> Color(0xFF163827)
        else -> Color(0xFFE1F5EB)
    }
    val fg = when {
        !selected -> colors.textSecondary
        isQuick && isDark -> Color(0xFFFCD34D)
        isQuick -> Color(0xFF92400E)
        isDark -> Color(0xFF6EE7A8)
        else -> Color(0xFF146C43)
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
        )
    }
}

@Composable
private fun SourceOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .border(
                width = if (selected) 1.dp else 0.5.dp,
                color = if (selected) colors.accent else colors.hairline,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SourceIconBox(icon = icon, selected = selected)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = title,
                style = AcoustiQTypography.RowSubtitle.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!selected) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SourceIconBox(
    icon: ImageVector,
    selected: Boolean,
) {
    val colors = LocalAcoustiQColors.current
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) colors.accent.copy(alpha = 0.14f) else colors.surfaceElevated),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) colors.accent else colors.textSecondary,
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
private fun SectionMiniLabel(text: String) {
    val colors = LocalAcoustiQColors.current
    Text(
        text = text,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.5.sp,
        color = colors.textSecondary.copy(alpha = 0.68f),
        modifier = Modifier.padding(top = 2.dp),
    )
}

@Composable
private fun AuditKvRow(label: String, value: String, mono: Boolean) {
    val colors = LocalAcoustiQColors.current
    HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = AcoustiQTypography.RowSubtitle, color = colors.textSecondary)
        Text(
            text = value,
            style = if (mono) AcoustiQTypography.MonoTelemetry else AcoustiQTypography.RowSubtitle.copy(fontWeight = FontWeight.Medium),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun formatKhzAudit(hz: Float): String {
    val tenths = (hz / 100f).roundToInt()
    return "${tenths / 10}.${tenths % 10} kHz"
}
