package com.clashprojects.acoustiq.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.DirectoryBrowser
import com.clashprojects.acoustiq.library.LibraryFormatFilter
import com.clashprojects.acoustiq.library.LibraryOrganizer
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import java.io.File

/**
 * In-app library track search sheet for picking a song to inspect.
 */
@Composable
fun InspectSearchSheet(
    tracks: List<AudioTrack>,
    onSelectTrack: (AudioTrack) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(tracks, query) {
        LibraryOrganizer.filterTracks(tracks, LibraryFormatFilter.ALL, query)
    }

    AcoustiQModalSheet(onDismiss = onDismiss, maxWidth = 540.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeaderRow(title = "Search Library", onDismiss = onDismiss)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceElevated)
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = AcoustiQTypography.RowTitle.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accent),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text(
                                text = "Title, artist, or album...",
                                style = AcoustiQTypography.RowSubtitle,
                                color = colors.textSecondary,
                            )
                        }
                        inner()
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            if (filtered.isEmpty()) {
                Text(
                    text = if (tracks.isEmpty()) "No indexed tracks found yet." else "No matching tracks.",
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(vertical = 18.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                ) {
                    items(filtered, key = { it.id }) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectTrack(track)
                                    onDismiss()
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            InspectTrackThumbnail(track = track, size = 42.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = AcoustiQTypography.RowTitle,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${track.artist} · ${track.album}",
                                    style = AcoustiQTypography.RowSubtitle,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = track.format.label,
                                style = AcoustiQTypography.MonoBadge,
                                color = colors.textSecondary,
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                    }
                }
            }
        }
    }
}

/**
 * In-app folder and audio file browser for inspecting any local audio file directly.
 */
@Composable
fun InspectFolderFileSheet(
    onPickFile: (File) -> Unit,
    onOpenSystemFiles: () -> Unit,
    onDismiss: () -> Unit,
    onSelectFolder: ((File) -> Unit)? = null,
) {
    val colors = LocalAcoustiQColors.current
    var currentPath by remember { mutableStateOf(DirectoryBrowser.defaultRootPath()) }
    val listing = remember(currentPath) {
        DirectoryBrowser.listDirectory(currentPath, includePlaylists = false)
    }

    AcoustiQModalSheet(onDismiss = onDismiss, maxWidth = 540.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Parent folder",
                                tint = colors.textPrimary,
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = listing.displayTitle,
                        style = AcoustiQTypography.RowTitle,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                CloseCircleButton(onClick = onDismiss)
            }

            if (!listing.canRead || listing.entries.isEmpty()) {
                Text(
                    text = if (!listing.canRead) "Storage permission needed to read this folder." else "No audio files in this folder.",
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                ) {
                    items(listing.entries, key = { it.path }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (entry.isDirectory) {
                                        currentPath = entry.path
                                    } else if (onSelectFolder == null) {
                                        onPickFile(File(entry.path))
                                        onDismiss()
                                    }
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.AudioFile,
                                contentDescription = null,
                                tint = if (entry.isDirectory) colors.accent else colors.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.name,
                                    style = AcoustiQTypography.RowTitle,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (entry.isDirectory) {
                                    val countText = buildString {
                                        if (entry.audioFileCount > 0) append("${entry.audioFileCount} audio")
                                        if (entry.subFolderCount > 0) {
                                            if (isNotEmpty()) append(" · ")
                                            append("${entry.subFolderCount} folders")
                                        }
                                    }
                                    if (countText.isNotEmpty()) {
                                        Text(
                                            text = countText,
                                            style = AcoustiQTypography.RowSubtitle,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                            if (entry.isDirectory) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                    }
                }
            }

            if (onSelectFolder != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accent)
                        .clickable {
                            onDismiss()
                            onSelectFolder(File(currentPath))
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Audit This Folder",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onAccent,
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
                        .clickable {
                            onDismiss()
                            onOpenSystemFiles()
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "System Files",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetHeaderRow(title: String, onDismiss: () -> Unit) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = AcoustiQTypography.RowTitle.copy(fontSize = 18.sp),
            color = colors.textPrimary,
        )
        CloseCircleButton(onClick = onDismiss)
    }
}

@Composable
private fun CloseCircleButton(onClick: () -> Unit) {
    val colors = LocalAcoustiQColors.current
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(colors.textPrimary.copy(alpha = 0.08f))
            .border(0.5.dp, colors.hairline, CircleShape)
            .clickable(onClick = onClick),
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
