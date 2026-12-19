package com.clashprojects.acoustiq.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.clashprojects.acoustiq.forensics.AuditVerdictKind
import com.clashprojects.acoustiq.forensics.DuplicateGroupUi
import com.clashprojects.acoustiq.forensics.DuplicateItem
import com.clashprojects.acoustiq.forensics.DuplicateRepository
import com.clashprojects.acoustiq.ui.chrome.frostedPopupSurface
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Compact borderless solid fill badge matching `ScanModeBadge` (`Exact` or `Similar`).
 */
@Composable
fun DuplicateMatchBadge(
    isExact: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val isDark = colors.canvas.red < 0.2f
    val (label, bg, fg) = if (isExact) {
        if (isDark) Triple("Exact", Color(0xFF163827), Color(0xFF6EE7A8))
        else Triple("Exact", Color(0xFFE1F5EB), Color(0xFF146C43))
    } else {
        if (isDark) Triple("Similar", Color(0xFF3D2B10), Color(0xFFFCD34D))
        else Triple("Similar", Color(0xFFFEF3C7), Color(0xFF92400E))
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .padding(horizontal = 6.5.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 11.sp,
            color = fg,
            maxLines = 1,
        )
    }
}

/**
 * Centered frosted dialog explaining Exact vs Similar duplicate matches in plain English.
 */
@Composable
fun ExactVsSimilarGuideOverlay(onDismiss: () -> Unit) {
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
                text = "Exact vs Similar",
                style = AcoustiQTypography.RowTitle.copy(fontSize = 16.5.sp),
                color = colors.textPrimary,
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                    DuplicateMatchBadge(isExact = true, modifier = Modifier.padding(top = 2.dp))
                    Text(
                        text = "Same audio inside both files (matching MD5 checksum). Zero sound difference, safe to remove extra copies.",
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                    DuplicateMatchBadge(isExact = false, modifier = Modifier.padding(top = 2.dp))
                    Text(
                        text = "Same song title, artist, and length (within 4s), but audio is not proven identical. Check quality before deleting.",
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                }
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

private data class DiffPropertyRow(
    val label: String,
    val values: List<String>,
    val boolValues: List<Boolean>? = null,
) {
    val differs: Boolean
        get() = values.any { it != values.first() }
}

/**
 * Full-screen Compare Copies view with zero layout shift on Keep changes, pinned Property column
 * for 4+ copies, and check/cross icons strictly on binary yes/no differing rows.
 */
@Composable
fun DuplicateCompareOverlay(
    entry: DuplicateGroupUi,
    onSelectKeep: (String) -> Unit,
    onRequestDeleteExtras: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val isDark = colors.canvas.red < 0.2f
    val overlayActive = LocalOverlayActive.current
    val progress = rememberOverlayProgress()
    val alpha = progress.coerceIn(0f, 1f)
    BackHandler(enabled = overlayActive, onBack = onDismiss)

    val items = entry.group.items
    val keptIndex = items.indexOfFirst { it.isUserKept }.coerceAtLeast(0)
    val keptItem = items[keptIndex]
    val keepBg = if (isDark) Color(0xFF163827) else Color(0xFFE1F5EB)
    val keepFg = if (isDark) Color(0xFF6EE7A8) else Color(0xFF146C43)
    val winTint = if (isDark) Color(0x1A22C55E) else Color(0x14146C43)
    val diffRowBg = if (isDark) Color(0x0BFFFFFF) else Color(0x0A000000)

    val propertyRows = remember(entry) { buildPropertyRows(entry, items) }
    val extrasCount = entry.extraCount
    val wastedText = DuplicateRepository.formatMb(entry.group.wastedMb)
    val reasonText = if (keptItem.isAcoustiqPick) {
        "Keep Copy ${keptIndex + 1}: ${keptItem.reason}"
    } else {
        "Keep Copy ${keptIndex + 1}: Your pick"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha }
            .background(colors.canvas)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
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
                        contentDescription = "Back",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.group.title,
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 16.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${entry.group.artist} · ${items.size} copies",
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                DuplicateMatchBadge(isExact = entry.group.isMd5Identical)
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "KEEP COPY",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    color = colors.textSecondary.copy(alpha = 0.68f),
                )
                KeepSelectorRow(
                    count = items.size,
                    keptIndex = keptIndex,
                    keepBg = keepBg,
                    keepFg = keepFg,
                    onSelect = { idx -> onSelectKeep(items[idx].info.filePath) },
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(keepBg.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = reasonText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = keepFg,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                ComparisonTable(
                    copyCount = items.size,
                    keptIndex = keptIndex,
                    rows = propertyRows,
                    keepFg = keepFg,
                    winTint = winTint,
                    diffRowBg = diffRowBg,
                )
            }

            if (extrasCount > 0) {
                val noun = if (extrasCount == 1) "Copy" else "Copies"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.fakeCoral.copy(alpha = 0.14f))
                        .clickable(onClick = onRequestDeleteExtras),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = colors.fakeCoral,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(17.dp),
                    )
                    Text(
                        text = "Remove $extrasCount Extra $noun ($wastedText)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.fakeCoral,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun KeepSelectorRow(
    count: Int,
    keptIndex: Int,
    keepBg: Color,
    keepFg: Color,
    onSelect: (Int) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    if (count <= 3) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(count) { idx ->
                val active = idx == keptIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) keepBg else colors.surface)
                        .then(
                            if (active) Modifier
                            else Modifier.border(0.5.dp, colors.hairline, RoundedCornerShape(10.dp)),
                        )
                        .clickable { onSelect(idx) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Copy ${idx + 1}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) keepFg else colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(count) { idx ->
                val active = idx == keptIndex
                Box(
                    modifier = Modifier
                        .width(78.dp)
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) keepBg else colors.surface)
                        .then(
                            if (active) Modifier
                            else Modifier.border(0.5.dp, colors.hairline, RoundedCornerShape(10.dp)),
                        )
                        .clickable { onSelect(idx) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Copy ${idx + 1}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) keepFg else colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ComparisonTable(
    copyCount: Int,
    keptIndex: Int,
    rows: List<DiffPropertyRow>,
    keepFg: Color,
    winTint: Color,
    diffRowBg: Color,
) {
    val colors = LocalAcoustiQColors.current
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(14.dp)),
    ) {
        val propWidth: Dp = 84.dp
        val minColWidth = 104.dp
        val needsHorizontalScroll = (maxWidth - propWidth) < (minColWidth * copyCount)
        val colWidth: Dp = if (needsHorizontalScroll) {
            minColWidth
        } else {
            (maxWidth - propWidth) / copyCount
        }

        Column(modifier = Modifier.verticalScroll(verticalScroll)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                // Pinned left Property column (never shifts or scrolls horizontally)
                Column(
                    modifier = Modifier
                        .width(propWidth)
                        .background(colors.surface),
                ) {
                    TableHeaderCell(
                        text = "Property",
                        width = propWidth,
                        color = colors.textSecondary.copy(alpha = 0.72f),
                        background = colors.surfaceElevated,
                        drawEndLine = true,
                        lineColor = colors.hairline,
                    )
                    rows.forEach { row ->
                        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                        Box(
                            modifier = Modifier
                                .width(propWidth)
                                .height(38.dp)
                                .background(if (row.differs) diffRowBg else Color.Transparent)
                                .drawEndHairline(colors.hairline)
                                .padding(horizontal = 9.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                text = row.label,
                                fontSize = 11.sp,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .then(if (needsHorizontalScroll) Modifier.horizontalScroll(horizontalScroll) else Modifier),
                ) {
                    Row {
                        repeat(copyCount) { idx ->
                            TableHeaderCell(
                                text = "Copy ${idx + 1}",
                                width = colWidth,
                                color = if (idx == keptIndex) keepFg else colors.textSecondary,
                                background = colors.surfaceElevated,
                                drawEndLine = idx < copyCount - 1,
                                lineColor = colors.hairline,
                            )
                        }
                    }
                    rows.forEach { row ->
                        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                        Row {
                            repeat(copyCount) { idx ->
                                val isKeep = idx == keptIndex
                                val bg = when {
                                    row.differs && isKeep -> winTint
                                    row.differs -> diffRowBg
                                    else -> Color.Transparent
                                }
                                val fg = when {
                                    row.differs && isKeep -> keepFg
                                    row.differs -> colors.textSecondary
                                    else -> colors.textPrimary
                                }
                                val boolVal = if (row.differs) row.boolValues?.getOrNull(idx) else null
                                Row(
                                    modifier = Modifier
                                        .width(colWidth)
                                        .height(38.dp)
                                        .background(bg)
                                        .then(
                                            if (idx < copyCount - 1) Modifier.drawEndHairline(colors.hairline)
                                            else Modifier,
                                        )
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (boolVal != null) {
                                        SharpBoolMark(
                                            present = boolVal,
                                            tint = if (boolVal) keepFg else colors.fakeCoral,
                                        )
                                    }
                                    Text(
                                        text = row.values[idx],
                                        style = AcoustiQTypography.MonoTelemetry.copy(
                                            fontSize = 10.5.sp,
                                            fontWeight = if (row.differs && isKeep) FontWeight.Bold else FontWeight.Normal,
                                        ),
                                        color = fg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TableHeaderCell(
    text: String,
    width: Dp,
    color: Color,
    background: Color,
    drawEndLine: Boolean,
    lineColor: Color,
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(34.dp)
            .background(background)
            .then(if (drawEndLine) Modifier.drawEndHairline(lineColor) else Modifier)
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = text,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
        )
    }
}

private fun Modifier.drawEndHairline(color: Color): Modifier = drawBehind {
    val strokePx = 0.5.dp.toPx()
    val x = size.width - strokePx / 2f
    drawLine(
        color = color,
        start = Offset(x, 0f),
        end = Offset(x, size.height),
        strokeWidth = strokePx,
    )
}

@Composable
private fun SharpBoolMark(present: Boolean, tint: Color) {
    Canvas(modifier = Modifier.size(11.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Butt, join = StrokeJoin.Miter)
        if (present) {
            val path = Path().apply {
                moveTo(w * 0.14f, h * 0.52f)
                lineTo(w * 0.40f, h * 0.78f)
                lineTo(w * 0.88f, h * 0.24f)
            }
            drawPath(path, tint, style = stroke)
        } else {
            drawLine(tint, Offset(w * 0.22f, h * 0.22f), Offset(w * 0.78f, h * 0.78f), strokeWidth = stroke.width, cap = StrokeCap.Butt)
            drawLine(tint, Offset(w * 0.78f, h * 0.22f), Offset(w * 0.22f, h * 0.78f), strokeWidth = stroke.width, cap = StrokeCap.Butt)
        }
    }
}

private fun buildPropertyRows(
    entry: DuplicateGroupUi,
    items: List<DuplicateItem>,
): List<DiffPropertyRow> {
    val tracks = items.map { entry.tracksByPath[it.info.filePath] }
    val audits = items.map { entry.auditByPath[it.info.filePath] }

    val formats = items.mapIndexed { i, it -> tracks[i]?.format?.label ?: it.info.verdict }
    val qualities = items.mapIndexed { i, it ->
        val track = tracks[i]
        if (track != null && !track.format.isLossless) {
            if (track.bitrateKbps > 0) "${track.bitrateKbps}k" else "Lossy"
        } else {
            val sr = it.info.sampleRate / 1000.0
            val srStr = if (sr % 1.0 == 0.0) sr.roundToInt().toString() else String.format(Locale.US, "%.1f", sr)
            "${it.info.bitDepth}/$srStr"
        }
    }
    val bitrates = items.map { if (it.info.bitrateKbps > 0) "${it.info.bitrateKbps}k" else "N/A" }
    val durations = items.map { formatShortDuration(it.info.durationSec) }
    val sizes = items.map { DuplicateRepository.formatMb(it.info.fileSizeMb) }
    val hasLyrics = items.map { it.info.hasLyrics }
    val lyricsLabels = hasLyrics.map { if (it) "Synced" else "None" }
    val hasCover = items.map { it.info.hasCover }
    val coverLabels = hasCover.map { if (it) "Yes" else "None" }
    val auditLabels = items.mapIndexed { i, _ ->
        val track = tracks[i]
        val audit = audits[i]
        when {
            track != null && !track.format.isLossless -> "Lossy"
            audit == null -> "Pending"
            audit.verdictKind == AuditVerdictKind.ERROR -> "ERR"
            else -> "${audit.purityScore}%"
        }
    }
    val folders = items.mapIndexed { i, it ->
        val folder = tracks[i]?.folderPath?.ifBlank { it.info.filePath.substringBeforeLast('/') }
            ?: it.info.filePath.substringBeforeLast('/')
        folder.replace("/storage/emulated/0", "").ifBlank { "/" }
    }

    return listOf(
        DiffPropertyRow("Format", formats),
        DiffPropertyRow("Quality", qualities),
        DiffPropertyRow("Bitrate", bitrates),
        DiffPropertyRow("Duration", durations),
        DiffPropertyRow("File Size", sizes),
        DiffPropertyRow("Lyrics", lyricsLabels, boolValues = hasLyrics),
        DiffPropertyRow("Cover Art", coverLabels, boolValues = hasCover),
        DiffPropertyRow("Audit", auditLabels),
        DiffPropertyRow("Folder", folders),
    )
}

private fun formatShortDuration(sec: Double): String {
    val total = sec.roundToInt().coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}
