package com.clashprojects.acoustiq.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MusicNote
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.forensics.AuditFilter
import com.clashprojects.acoustiq.forensics.AuditHelpers
import com.clashprojects.acoustiq.forensics.AuditRunState
import com.clashprojects.acoustiq.forensics.AuditSummary
import com.clashprojects.acoustiq.forensics.AuditVerdictKind
import com.clashprojects.acoustiq.forensics.TrackAuditRecord
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.ui.chrome.bottomChromePadding
import com.clashprojects.acoustiq.ui.components.AuditStatusBadge
import com.clashprojects.acoustiq.ui.components.InspectTrackThumbnail
import com.clashprojects.acoustiq.ui.components.ScanModeBadge
import com.clashprojects.acoustiq.ui.components.onSecondaryClick
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Flat, zero-blur batch audit screen (`Inspect -> Audit`) built on a LazyColumn for smooth scrolling.
 */
@Composable
fun InspectAuditView(
    listState: LazyListState,
    topInset: Dp,
    records: Map<String, TrackAuditRecord>,
    tracksByKey: Map<String, AudioTrack>,
    runState: AuditRunState,
    sourceLabel: String,
    lossySkipped: Int,
    libraryLosslessCount: Int,
    onOpenStartSheet: () -> Unit,
    onCancelScan: () -> Unit,
    onSaveCsv: () -> Unit,
    onSelectRecord: (TrackAuditRecord) -> Unit,
    onHoldRecord: (TrackAuditRecord) -> Unit,
    headerContent: @Composable () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    var activeFilter by remember { mutableStateOf(AuditFilter.ALL) }

    val sortedRecords = remember(records) {
        records.values.sortedWith(
            compareBy<TrackAuditRecord> {
                when (it.verdictKind) {
                    AuditVerdictKind.FAKE, AuditVerdictKind.ERROR -> 0
                    AuditVerdictKind.SUSPICIOUS, AuditVerdictKind.UNCLEAR -> 1
                    AuditVerdictKind.GENUINE -> 2
                }
            }.thenBy { it.purityScore }.thenBy { it.title.lowercase(Locale.US) },
        )
    }

    val summary = remember(sortedRecords, lossySkipped, sourceLabel) {
        AuditHelpers.computeSummary(sortedRecords, lossySkipped, sourceLabel)
    }

    val filteredRecords = remember(sortedRecords, activeFilter) {
        sortedRecords.filter { it.matchesFilter(activeFilter) }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topInset),
    ) {
        item(key = "inspect_header") {
            headerContent()
        }

        item(key = "audit_top_section") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 16.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (runState) {
                    is AuditRunState.Scanning -> AuditProgressCard(
                        state = runState,
                        onCancel = onCancelScan,
                    )

                    AuditRunState.Idle -> {
                        AuditSummaryCard(
                            summary = summary,
                            libraryLosslessCount = libraryLosslessCount,
                            onOpenStartSheet = onOpenStartSheet,
                            onSaveCsv = onSaveCsv,
                        )
                        if (sortedRecords.isEmpty()) {
                            AuditEmptyPromptCard(
                                onStartAudit = onOpenStartSheet,
                            )
                        }
                    }
                }

                if (sortedRecords.isNotEmpty() && runState is AuditRunState.Idle) {
                    AuditFilterBar(
                        activeFilter = activeFilter,
                        summary = summary,
                        onSelect = { activeFilter = it },
                    )
                }
            }
        }

        if (filteredRecords.isEmpty() && sortedRecords.isNotEmpty() && runState is AuditRunState.Idle) {
            item(key = "audit_empty_filter") {
                Text(
                    text = "No tracks match this filter.",
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
                )
            }
        } else {
            items(filteredRecords, key = { it.key }) { record ->
                val matchingTrack = tracksByKey[record.key]
                AuditTrackRow(
                    record = record,
                    matchingTrack = matchingTrack,
                    onClick = { onSelectRecord(record) },
                    onHold = { onHoldRecord(record) },
                )
            }
        }

        item(key = "audit_bottom_inset") {
            Box(modifier = Modifier.fillMaxWidth().padding(bottom = bottomChromePadding))
        }
    }
}

@Composable
private fun AuditSummaryCard(
    summary: AuditSummary,
    libraryLosslessCount: Int,
    onOpenStartSheet: () -> Unit,
    onSaveCsv: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val scopeText = if (summary.auditedCount == 0) {
        "$libraryLosslessCount lossless ready to check"
    } else {
        val skipPart = if (summary.lossySkippedCount > 0) {
            " · ${summary.lossySkippedCount} lossy skipped"
        } else {
            ""
        }
        "Source: ${summary.sourceLabel}$skipPart"
    }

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
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = summary.auditedCount.toString(),
                        style = AcoustiQTypography.MonoTelemetry.copy(
                            fontSize = 32.sp,
                            lineHeight = 34.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "Audited",
                        style = AcoustiQTypography.RowSubtitle,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (summary.auditedCount > 0) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                            .border(0.5.dp, colors.hairline, CircleShape)
                            .clickable(onClick = onSaveCsv)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "CSV",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textSecondary,
                            maxLines = 1,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.accent)
                        .clickable(onClick = onOpenStartSheet),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = "Choose folder or start audit",
                        tint = colors.onAccent,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = scopeText,
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            )
            if (summary.auditedCount > 0) {
                ScanModeBadge(mode = summary.overallScanMode)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AuditStatTile(
                label = "GENUINE",
                value = summary.genuineCount.toString(),
                valueColor = if (summary.auditedCount > 0) colors.genuineEmerald else colors.textSecondary,
                modifier = Modifier.weight(1f),
            )
            AuditStatTile(
                label = "SUSPECT",
                value = summary.suspiciousCount.toString(),
                valueColor = if (summary.auditedCount > 0) colors.suspiciousAmber else colors.textSecondary,
                modifier = Modifier.weight(1f),
            )
            AuditStatTile(
                label = "FAKE",
                value = summary.fakeCount.toString(),
                valueColor = if (summary.auditedCount > 0) colors.fakeCoral else colors.textSecondary,
                modifier = Modifier.weight(1f),
            )
            AuditStatTile(
                label = "AVERAGE",
                value = summary.avgScore?.let { "$it%" } ?: "N/A",
                valueColor = if (summary.avgScore != null) colors.textPrimary else colors.textSecondary,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun AuditStatTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(colors.surfaceElevated)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(11.dp))
            .padding(vertical = 8.dp, horizontal = 4.dp),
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
            style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
            color = valueColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun AuditEmptyPromptCard(onStartAudit: () -> Unit) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
            .padding(horizontal = 18.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Check your lossless library",
            style = AcoustiQTypography.RowTitle.copy(fontSize = 15.5.sp),
            color = colors.textPrimary,
        )
        Text(
            text = "Spot compressed files saved as FLAC or WAV. Lossy files are skipped automatically.",
            style = AcoustiQTypography.RowSubtitle,
            color = colors.textSecondary,
        )
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.accent)
                .clickable(onClick = onStartAudit)
                .padding(vertical = 11.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Start Audit",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onAccent,
            )
        }
    }
}

@Composable
private fun AuditProgressCard(
    state: AuditRunState.Scanning,
    onCancel: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val smoothProgress by animateFloatAsState(
        targetValue = state.progress,
        animationSpec = tween(durationMillis = 200),
        label = "auditProgress",
    )
    val etaText = if (state.etaSeconds >= 60) {
        "~${(state.etaSeconds / 60f).roundToInt()}m left"
    } else {
        "~${state.etaSeconds}s left"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Auditing ${state.sourceLabel.lowercase(Locale.US)}",
                style = AcoustiQTypography.RowTitle.copy(fontSize = 15.sp),
                color = colors.textPrimary,
            )
            Text(
                text = "${state.completedCount} / ${state.totalCount}",
                style = AcoustiQTypography.MonoTelemetry.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
            )
        }
        Text(
            text = "${state.currentTitle} · ${state.currentArtist}",
            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            modifier = Modifier
                .padding(vertical = 6.dp)
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(colors.surfaceElevated),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(smoothProgress.coerceIn(0.02f, 1f))
                    .height(4.dp)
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
                text = "${state.mode.label} · $etaText",
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp),
                color = colors.textSecondary,
            )
            Text(
                text = "Cancel",
                style = AcoustiQTypography.RowSubtitle.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                modifier = Modifier.clickable(onClick = onCancel),
            )
        }
    }
}

@Composable
private fun AuditFilterBar(
    activeFilter: AuditFilter,
    summary: AuditSummary,
    onSelect: (AuditFilter) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val scrollState = rememberScrollState()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AuditFilter.entries.forEach { filter ->
                val count = when (filter) {
                    AuditFilter.ALL -> summary.auditedCount
                    AuditFilter.GENUINE -> summary.genuineCount
                    AuditFilter.SUSPICIOUS -> summary.suspiciousCount
                    AuditFilter.FAKE -> summary.fakeCount
                }
                val active = activeFilter == filter
                Column(
                    modifier = Modifier
                        .clickable { onSelect(filter) }
                        .padding(top = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = "${filter.label} ($count)",
                        fontSize = 12.5.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) colors.textPrimary else colors.textSecondary.copy(alpha = 0.65f),
                        maxLines = 1,
                    )
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(1.5.dp)
                            .background(if (active) colors.accent else Color.Transparent, CircleShape),
                    )
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AuditTrackRow(
    record: TrackAuditRecord,
    matchingTrack: AudioTrack?,
    onClick: () -> Unit,
    onHold: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val haptic = LocalHapticFeedback.current
    val subtitle = when {
        record.verdictKind == AuditVerdictKind.FAKE && record.cutoffHz != null && record.cutoffHz < 20_500f -> {
            val tenths = (record.cutoffHz / 100f).roundToInt()
            "${record.artist} · Cutoff at ${tenths / 10}.${tenths % 10} kHz"
        }
        record.verdictKind == AuditVerdictKind.SUSPICIOUS || record.verdictKind == AuditVerdictKind.UNCLEAR -> {
            "${record.artist} · Early roll-off"
        }
        record.verdictKind == AuditVerdictKind.ERROR -> "${record.artist} · Unreadable"
        else -> record.artist
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onSecondaryClick(record.key, onHold)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onHold()
                },
            )
            .padding(horizontal = 20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (matchingTrack != null) {
                InspectTrackThumbnail(track = matchingTrack, size = 42.dp)
            } else {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceElevated),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.title,
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            AuditStatusBadge(kind = record.verdictKind, score = record.purityScore)
        }
        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
    }
}
