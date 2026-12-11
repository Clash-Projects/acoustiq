package com.clashprojects.acoustiq.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.library.DirectoryBrowser
import com.clashprojects.acoustiq.library.LibraryFormatFilter
import com.clashprojects.acoustiq.library.LibrarySortOption
import com.clashprojects.acoustiq.library.ScanState
import com.clashprojects.acoustiq.ui.chrome.frostedPopupSurface
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import java.io.File

/**
 * In-app filesystem folder browser with clickable breadcrumbs, persistent scan status banner
 * (never auto-closes on scan), explicit Android SAF "System Files" button, and `.m3u` import.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectoryPickerSheet(
    scanState: ScanState = ScanState.Idle,
    onRescanFolder: () -> Unit,
    onImportM3u: (File) -> Unit,
    onOpenSystemFiles: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var currentPath by remember { mutableStateOf(DirectoryBrowser.defaultRootPath()) }
    val listing = remember(currentPath) { DirectoryBrowser.listDirectory(currentPath) }

    val breadcrumbSegments = remember(currentPath) {
        buildBreadcrumbs(currentPath)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .guardSheetFromContentTouches(sheetState)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (listing.parentPath != null) {
                        IconButton(
                            onClick = { currentPath = listing.parentPath },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Parent folder",
                                tint = colors.textPrimary,
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = "Music Folders",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 18.sp),
                        color = colors.textPrimary,
                    )
                }
                Box(
                    modifier = Modifier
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

            // Clickable breadcrumb bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                breadcrumbSegments.forEachIndexed { idx, (label, path) ->
                    val isLast = idx == breadcrumbSegments.lastIndex
                    Text(
                        text = label,
                        style = AcoustiQTypography.MonoBadge,
                        color = if (isLast) colors.textPrimary else colors.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isLast) colors.surfaceElevated else Color.Transparent)
                            .clickable(enabled = !isLast) { currentPath = path }
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                    )
                    if (!isLast) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            // Scan status strip (stays open during & after scan)
            if (scanState !is ScanState.Idle) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (scanState) {
                        is ScanState.Scanning -> {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = colors.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Scanning audio library (${scanState.found} found)...",
                                style = AcoustiQTypography.MonoBadge,
                                color = colors.textPrimary,
                            )
                        }
                        is ScanState.Done -> {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.genuineEmerald,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "${scanState.added} added · ${scanState.updated} updated · ${scanState.removed} removed",
                                style = AcoustiQTypography.MonoBadge,
                                color = colors.textPrimary,
                            )
                        }
                        is ScanState.Error -> {
                            Text(
                                text = scanState.message,
                                style = AcoustiQTypography.MonoBadge,
                                color = colors.fakeCoral,
                            )
                        }
                        ScanState.Idle -> Unit
                    }
                }
            }

            // Sleek tonal action bar (never auto-closes sheet)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accent.copy(alpha = 0.14f))
                        .border(0.5.dp, colors.accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .clickable { onRescanFolder() }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (scanState is ScanState.Scanning) "Scanning..." else "Rescan Library",
                        style = AcoustiQTypography.DockLabel,
                        color = colors.accent,
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
                        .clickable {
                            onDismiss()
                            onOpenSystemFiles()
                        }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CreateNewFolder,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "System Files",
                        style = AcoustiQTypography.DockLabel,
                        color = colors.textPrimary,
                    )
                }
            }

            if (!listing.canRead || listing.entries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.canvas)
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (!listing.canRead) "Folder inaccessible — use System Files" else "No audio folders or playlists here",
                        style = AcoustiQTypography.RowSubtitle,
                        color = colors.textSecondary,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.canvas),
                ) {
                    items(listing.entries, key = { it.path }) { entry ->
                        val isM3u = !entry.isDirectory &&
                            (entry.name.endsWith(".m3u", true) || entry.name.endsWith(".m3u8", true))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (entry.isDirectory) {
                                        currentPath = entry.path
                                    } else if (isM3u) {
                                        onImportM3u(File(entry.path))
                                        onDismiss()
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.AudioFile,
                                contentDescription = null,
                                tint = if (entry.isDirectory || isM3u) colors.accent else colors.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = entry.name,
                                    style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (entry.isDirectory) {
                                    val audioWord = if (entry.audioFileCount == 1) "file" else "files"
                                    val folderWord = if (entry.subFolderCount == 1) "folder" else "folders"
                                    Text(
                                        text = "${entry.audioFileCount} audio $audioWord · ${entry.subFolderCount} $folderWord",
                                        style = AcoustiQTypography.MonoBadge,
                                        color = colors.textSecondary,
                                    )
                                } else if (isM3u) {
                                    Text(
                                        text = "Tap to import playlist",
                                        style = AcoustiQTypography.MonoBadge,
                                        color = colors.accent,
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = colors.hairline, thickness = 0.5.dp)
                    }
                }
            }
        }
    }
}

private fun buildBreadcrumbs(path: String): List<Pair<String, String>> {
    val root = DirectoryBrowser.defaultRootPath().trimEnd('/')
    val clean = path.trimEnd('/')
    if (clean == root || !clean.startsWith(root)) {
        return listOf("Internal Storage" to root)
    }
    val rel = clean.removePrefix(root).trimStart('/')
    val result = mutableListOf("Internal Storage" to root)
    if (rel.isEmpty()) return result
    var acc = root
    for (segment in rel.split('/')) {
        if (segment.isBlank()) continue
        acc = "$acc/$segment"
        result += segment to acc
    }
    return result
}

/**
 * Frosted floating popover for Library sort & format filter.
 */
@Composable
fun SortFilterSheet(
    sortOption: LibrarySortOption,
    ascending: Boolean,
    formatFilter: LibraryFormatFilter,
    showFormatFilter: Boolean = true,
    onSelectSort: (LibrarySortOption, Boolean) -> Unit,
    onSelectFormatFilter: (LibraryFormatFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val enterScale by animateFloatAsState(
        targetValue = if (appeared) 1f else 0.94f,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f),
        label = "sortMenuScale",
    )
    val enterAlpha by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 420f),
        label = "sortMenuAlpha",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.48f * enterAlpha))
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
                .widthIn(max = 330.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = enterScale
                    scaleY = enterScale
                    alpha = enterAlpha
                }
                .frostedPopupSurface(shape = RoundedCornerShape(20.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(vertical = 8.dp),
        ) {
            Text(
                text = "SORT BY",
                style = AcoustiQTypography.SectionHeader.copy(fontSize = 10.sp),
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LibrarySortOption.entries.forEach { option ->
                val selected = option == sortOption
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val nextAsc = if (selected) !ascending else (option != LibrarySortOption.DATE_ADDED && option != LibrarySortOption.QUALITY)
                            onSelectSort(option, nextAsc)
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = option.label,
                        style = AcoustiQTypography.RowTitle.copy(
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = if (selected) colors.accent else colors.textPrimary,
                    )
                    if (selected) {
                        Icon(
                            imageVector = if (ascending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                            contentDescription = if (ascending) "Ascending" else "Descending",
                            tint = colors.accent,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }

            if (showFormatFilter) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    color = colors.hairline,
                    thickness = 0.5.dp,
                )
                Text(
                    text = "FORMAT FILTER",
                    style = AcoustiQTypography.SectionHeader.copy(fontSize = 10.sp),
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                LibraryFormatFilter.entries.forEach { filter ->
                    val selected = filter == formatFilter
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectFormatFilter(filter)
                                onDismiss()
                            }
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = filter.label,
                            style = AcoustiQTypography.RowTitle.copy(
                                fontSize = 14.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = if (selected) colors.accent else colors.textPrimary,
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
