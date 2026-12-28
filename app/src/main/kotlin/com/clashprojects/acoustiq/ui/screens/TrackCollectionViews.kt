package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.clashprojects.acoustiq.library.AudioFolder
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.StorageVolumeResolver
import com.clashprojects.acoustiq.ui.chrome.formatTotalTime
import com.clashprojects.acoustiq.ui.components.CollectionArtTheme
import com.clashprojects.acoustiq.ui.components.CollectionBleedHero
import com.clashprojects.acoustiq.ui.components.CoverFan
import com.clashprojects.acoustiq.ui.components.DetailBarHeight
import com.clashprojects.acoustiq.ui.components.DetailHero
import com.clashprojects.acoustiq.ui.components.DetailScaffold
import com.clashprojects.acoustiq.ui.components.PlayShuffleRow
import com.clashprojects.acoustiq.ui.components.SectionTitle
import com.clashprojects.acoustiq.ui.components.TrackListRow
import com.clashprojects.acoustiq.ui.components.rememberCoverTint
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

/** A titled list of tracks: liked songs, a genre, or one of the automatic lists. */
@Composable
fun TrackCollectionView(
    title: String,
    tracks: List<AudioTrack>,
    emptyTitle: String,
    emptyMessage: String,
    fallbackIcon: ImageVector,
    listState: LazyListState,
    currentTrackId: Long?,
    isPlaying: Boolean,
    topInset: Dp,
    onBack: () -> Unit,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
    artTheme: CollectionArtTheme? = null,
    fanDailyMix: Boolean = false,
) {
    val cover = remember(tracks) { tracks.firstOrNull { it.hasCover }?.toArtworkModel() }
    val fanCovers = remember(tracks, fanDailyMix) {
        if (!fanDailyMix) emptyList()
        else tracks.filter { it.hasCover }
            .distinctBy { it.albumId.takeIf { id -> id > 0L } ?: it.id }
            .take(3)
            .map { it.toArtworkModel() }
    }
    val hasTracks = tracks.isNotEmpty()
    DetailScaffold(
        title = title,
        listState = listState,
        topInset = topInset,
        onBack = onBack,
        tint = if (artTheme != null) null else rememberCoverTint(cover),
    ) {
        item(key = "hero") {
            val facts = if (hasTracks) {
                "${countLabel(tracks.size, "track")} · ${formatTotalTime(tracks.sumOf { it.durationMs })}"
            } else {
                emptyTitle
            }
            val desc = if (hasTracks) "" else emptyMessage
            val playAction = if (hasTracks) ({ onPlayTracks(tracks, 0, false) }) else null
            val shuffleAction = if (hasTracks) ({ onPlayTracks(tracks, -1, true) }) else null

            if (artTheme != null) {
                CollectionBleedHero(
                    title = title,
                    facts = facts,
                    description = desc,
                    theme = artTheme,
                    icon = fallbackIcon,
                    topInset = topInset,
                    listState = listState,
                    onPlay = playAction,
                    onShuffle = shuffleAction,
                )
            } else {
                DetailHero(
                    title = title,
                    facts = facts,
                    description = desc,
                    model = cover,
                    fallbackIcon = fallbackIcon,
                    topInset = topInset,
                    listState = listState,
                    customCover = if (fanDailyMix && fanCovers.isNotEmpty()) {
                        { CoverFan(covers = fanCovers, cardSize = 148.dp, stepOffset = 28.dp) }
                    } else {
                        null
                    },
                    onPlay = playAction,
                    onShuffle = shuffleAction,
                )
            }
        }
        itemsIndexed(tracks, key = { _, t -> t.id }) { idx, track ->
            TrackListRow(
                track = track,
                isCurrentTrack = currentTrackId == track.id,
                isPlaying = isPlaying,
                onClick = { onPlayTracks(tracks, idx, false) },
                onAnchoredOptionsClick = { rect -> onTrackOptions(track, rect) },
                onHoldOptions = { onTrackOptions(track, null) },
                showDivider = idx < tracks.lastIndex,
            )
        }
    }
}

@Composable
fun FolderDetailView(
    folder: AudioFolder,
    allTracks: List<AudioTrack>,
    listState: LazyListState,
    currentTrackId: Long?,
    isPlaying: Boolean,
    topInset: Dp,
    onBack: () -> Unit,
    onOpenSubFolder: (AudioFolder) -> Unit,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val title = StorageVolumeResolver.resolveFolderTitle(folder)
    val root = folder.path.trimEnd('/')
    val subtreeTracks = remember(root, allTracks) {
        allTracks.filter { it.folderPath.trimEnd('/').let { path -> path == root || path.startsWith("$root/") } }
    }
    val directTracks = remember(root, subtreeTracks) { subtreeTracks.filter { it.folderPath.trimEnd('/') == root } }

    DetailScaffold(
        title = title,
        listState = listState,
        topInset = topInset,
        onBack = onBack,
        titleRevealOffset = 40.dp,
    ) {
        item(key = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = topInset + DetailBarHeight, bottom = 8.dp),
            ) {
                Text(
                    text = title,
                    style = AcoustiQTypography.ScreenTitle,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = StorageVolumeResolver.resolveDisplayPath(folder.path),
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtreeTracks.isNotEmpty()) {
                    PlayShuffleRow(
                        onPlay = { onPlayTracks(subtreeTracks, 0, false) },
                        onShuffle = { onPlayTracks(subtreeTracks, -1, true) },
                        modifier = Modifier.padding(top = 18.dp),
                    )
                }
            }
        }
        if (folder.subFolders.isNotEmpty()) {
            item(key = "folders") { SectionTitle(title = "Folders") }
            itemsIndexed(folder.subFolders, key = { _, sub -> sub.path }) { idx, sub ->
                FolderRow(folder = sub, onClick = { onOpenSubFolder(sub) }, showDivider = idx < folder.subFolders.lastIndex)
            }
        }
        if (directTracks.isNotEmpty()) {
            item(key = "tracks") { SectionTitle(title = "Tracks") }
            itemsIndexed(directTracks, key = { _, t -> t.id }) { idx, track ->
                TrackListRow(
                    track = track,
                    isCurrentTrack = currentTrackId == track.id,
                    isPlaying = isPlaying,
                    onClick = { onPlayTracks(directTracks, idx, false) },
                    onAnchoredOptionsClick = { rect -> onTrackOptions(track, rect) },
                    onHoldOptions = { onTrackOptions(track, null) },
                    showDivider = idx < directTracks.lastIndex,
                )
            }
        }
    }
}

@Composable
fun FolderRow(
    folder: AudioFolder,
    onClick: () -> Unit,
    showDivider: Boolean,
) {
    LibraryEntryRow(
        title = StorageVolumeResolver.resolveFolderTitle(folder),
        subtitle = countLabel(folder.totalTrackCount, "track") +
            if (folder.subFolders.isNotEmpty()) " · ${countLabel(folder.subFolders.size, "folder")}" else "",
        model = null,
        fallbackIcon = Icons.Rounded.Folder,
        onClick = onClick,
        showDivider = showDivider,
    )
}
