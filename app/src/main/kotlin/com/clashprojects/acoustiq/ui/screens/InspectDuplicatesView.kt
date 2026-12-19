package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.DeleteOutline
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.forensics.DuplicateFilter
import com.clashprojects.acoustiq.forensics.DuplicateGroupUi
import com.clashprojects.acoustiq.forensics.DuplicateRepository
import com.clashprojects.acoustiq.forensics.DuplicateSummary
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.ui.chrome.bottomChromePadding
import com.clashprojects.acoustiq.ui.components.DuplicateMatchBadge
import com.clashprojects.acoustiq.ui.components.InspectTrackThumbnail
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

/**
 * Flat, zero-blur duplicates hub (`Inspect -> Duplicates`) with compact single-row groups
 * showing copy count, reclaimed space, and one-tap Remove All cleanup with confirmation.
 */
@Composable
fun InspectDuplicatesView(
    listState: LazyListState,
    topInset: Dp,
    groups: List<DuplicateGroupUi>,
    summary: DuplicateSummary,
    isScanning: Boolean,
    hasScanned: Boolean,
    onRescan: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenGroup: (DuplicateGroupUi) -> Unit,
    onRemoveAll: () -> Unit,
    headerContent: @Composable () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    var activeFilter by remember { mutableStateOf(DuplicateFilter.ALL) }

    val filteredGroups = remember(groups, activeFilter) {
        when (activeFilter) {
            DuplicateFilter.ALL -> groups
            DuplicateFilter.EXACT -> groups.filter { it.group.isMd5Identical }
            DuplicateFilter.SIMILAR -> groups.filter { !it.group.isMd5Identical }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topInset),
    ) {
        item(key = "inspect_header") {
            headerContent()
        }

        item(key = "dup_top_section") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 16.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DuplicatesSummaryCard(
                    summary = summary,
                    isScanning = isScanning,
                    onRescan = onRescan,
                    onRemoveAll = onRemoveAll,
                )

                if (groups.isEmpty() && hasScanned && !isScanning) {
                    DuplicatesEmptyCard(onRescan = onRescan)
                }

                if (groups.isNotEmpty()) {
                    DuplicateFilterBar(
                        activeFilter = activeFilter,
                        summary = summary,
                        onSelect = { activeFilter = it },
                        onOpenGuide = onOpenGuide,
                    )
                }
            }
        }

        if (filteredGroups.isEmpty() && groups.isNotEmpty()) {
            item(key = "dup_empty_filter") {
                Text(
                    text = "No duplicate groups match this filter.",
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
                )
            }
        } else {
            items(filteredGroups, key = { it.key }) { entry ->
                DuplicateGroupRow(
                    entry = entry,
                    matchingTrack = entry.representativeTrack,
                    onClick = { onOpenGroup(entry) },
                )
            }
        }

        item(key = "dup_bottom_inset") {
            Box(modifier = Modifier.fillMaxWidth().padding(bottom = bottomChromePadding))
        }
    }
}

@Composable
private fun DuplicatesSummaryCard(
    summary: DuplicateSummary,
    isScanning: Boolean,
    onRescan: () -> Unit,
    onRemoveAll: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val groupLabel = if (summary.groupCount == 1) "Duplicate Group" else "Duplicate Groups"
    val freeText = DuplicateRepository.formatMb(summary.reclaimableMb)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (isScanning && summary.groupCount == 0) "..." else summary.groupCount.toString(),
                    style = AcoustiQTypography.MonoTelemetry.copy(
                        fontSize = 32.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = colors.textPrimary,
                )
                Text(
                    text = if (isScanning) "Checking library..." else groupLabel,
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceElevated)
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(10.dp))
                    .clickable(enabled = !isScanning, onClick = onRescan),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Re-check duplicates",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(17.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DuplicateStatTile(
                label = "GROUPS",
                value = summary.groupCount.toString(),
                valueColor = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            DuplicateStatTile(
                label = "EXTRAS",
                value = summary.extraCount.toString(),
                valueColor = if (summary.extraCount > 0) colors.suspiciousAmber else colors.textSecondary,
                modifier = Modifier.weight(1f),
            )
            DuplicateStatTile(
                label = "TO FREE",
                value = if (summary.extraCount > 0) freeText else "0.0 MB",
                valueColor = if (summary.extraCount > 0) colors.genuineEmerald else colors.textSecondary,
                modifier = Modifier.weight(1f),
            )
        }

        if (summary.extraCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(colors.fakeCoral.copy(alpha = 0.14f))
                    .clickable(onClick = onRemoveAll),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = colors.fakeCoral,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(16.dp),
                )
                Text(
                    text = "Remove All Extra Copies ($freeText)",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.fakeCoral,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DuplicateStatTile(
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
            style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Bold),
            color = valueColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun DuplicatesEmptyCard(onRescan: () -> Unit) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
            .padding(horizontal = 18.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "No duplicates found",
            style = AcoustiQTypography.RowTitle.copy(fontSize = 15.5.sp),
            color = colors.textPrimary,
        )
        Text(
            text = "Every song in your indexed library looks unique right now.",
            style = AcoustiQTypography.RowSubtitle,
            color = colors.textSecondary,
        )
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(colors.surfaceElevated)
                .border(0.5.dp, colors.hairline, RoundedCornerShape(11.dp))
                .clickable(onClick = onRescan),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Check Again",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
            )
        }
    }
}

@Composable
private fun DuplicateFilterBar(
    activeFilter: DuplicateFilter,
    summary: DuplicateSummary,
    onSelect: (DuplicateFilter) -> Unit,
    onOpenGuide: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val scrollState = rememberScrollState()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scrollState)
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DuplicateFilter.entries.forEach { filter ->
                    val count = when (filter) {
                        DuplicateFilter.ALL -> summary.groupCount
                        DuplicateFilter.EXACT -> summary.exactCount
                        DuplicateFilter.SIMILAR -> summary.similarCount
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
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .clickable(onClick = onOpenGuide),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                    contentDescription = "Exact vs Similar",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
    }
}

@Composable
private fun DuplicateGroupRow(
    entry: DuplicateGroupUi,
    matchingTrack: AudioTrack?,
    onClick: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val extraLabel = if (entry.extraCount == 1) "1 extra" else "${entry.extraCount} extras"
    val wastedText = "+${DuplicateRepository.formatMb(entry.group.wastedMb)}"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 11.dp),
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

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = entry.group.title,
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${entry.group.artist} · ${entry.copyCount} copies",
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    DuplicateMatchBadge(isExact = entry.group.isMd5Identical)
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = wastedText,
                    style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    maxLines = 1,
                )
                Text(
                    text = extraLabel,
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 10.5.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
    }
}
