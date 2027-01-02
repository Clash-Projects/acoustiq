package com.clashprojects.acoustiq.ui.shell

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.Playlist
import com.clashprojects.acoustiq.network.NetworkSharePaths
import com.clashprojects.acoustiq.network.OfflineSaver
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.ui.components.AddToPlaylistSheet
import com.clashprojects.acoustiq.ui.components.AnchoredFrostPopover
import com.clashprojects.acoustiq.ui.components.AnimatedNullableOverlay
import com.clashprojects.acoustiq.ui.components.AnimatedOverlayPresence
import com.clashprojects.acoustiq.ui.components.CollectionContextMenu
import com.clashprojects.acoustiq.ui.components.ConfirmActionDialog
import com.clashprojects.acoustiq.ui.components.CoverAndLyricsTarget
import com.clashprojects.acoustiq.ui.components.CreateOrRenamePlaylistDialog
import com.clashprojects.acoustiq.ui.components.EditPlaylistMetadataDialog
import com.clashprojects.acoustiq.ui.components.PickTrackForPlaylistSheet
import com.clashprojects.acoustiq.ui.components.PopupMenuActionRow
import com.clashprojects.acoustiq.ui.components.PopupMenuDivider
import com.clashprojects.acoustiq.ui.components.ProvideOverArtPolarity
import com.clashprojects.acoustiq.ui.components.SortFilterSheet
import com.clashprojects.acoustiq.ui.components.TrackOptionsSheet
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.screens.LibrarySubTab
import com.clashprojects.acoustiq.ui.theme.AccentPreset
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.kyant.backdrop.backdrops.layerBackdrop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Menus, dialogs, and sheets that act on tracks, albums, artists, and playlists. */
@Composable
internal fun ShellState.LibraryOverlays(
    controller: PlaybackController,
    library: ShellLibrary,
    currentTrack: AudioTrack?,
    overNowPlaying: Boolean,
    accentPreset: AccentPreset,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val tracks = library.tracks
    val lookupIndex = library.lookup
    val scope = rememberCoroutineScope()

    AnimatedOverlayPresence(visible = showSortFilterSheet) {
        SortFilterSheet(
            sortOption = sortOption,
            ascending = sortAscending,
            formatFilter = formatFilter,
            anchorBounds = sortFilterAnchor,
            showFormatFilter = librarySubTab == LibrarySubTab.TRACKS && !isSearchActive,
            onSelectSort = { opt, asc ->
                sortOption = opt
                sortAscending = asc
            },
            onSelectFormatFilter = { formatFilter = it },
            onDismiss = { showSortFilterSheet = false },
        )
    }

    ProvideOverArtPolarity(
        overNowPlaying = overNowPlaying,
        accentPreset = accentPreset,
    ) {
        AnimatedNullableOverlay(value = selectedTrackForOptions) { (track, anchorBounds) ->
            val liveTrack = lookupIndex.tracksById[track.id] ?: track
            val isTempNetwork = NetworkSharePaths.isTemporaryTrackId(liveTrack.id)
            val matchingAlbum = lookupIndex.albumByTrackId[liveTrack.id]
            val matchingArtist = lookupIndex.artistByTrackId[liveTrack.id]
            TrackOptionsSheet(
                track = liveTrack,
                isCurrentlyPlaying = liveTrack.id == currentTrack?.id,
                anchorBounds = anchorBounds,
                onPlay = {
                    val idx = lookupIndex.trackIndexById[liveTrack.id] ?: 0
                    onPlayTracks(tracks, idx, false)
                    selectedTrackForOptions = null
                },
                onToggleLike = if (isTempNetwork) null else {
                    {
                        controller.toggleLikeTrack(liveTrack)
                        selectedTrackForOptions = null
                    }
                },
                onPlayNext = {
                    controller.enqueueNext(liveTrack)
                    selectedTrackForOptions = null
                },
                onAddToQueue = {
                    controller.enqueueEnd(liveTrack)
                    selectedTrackForOptions = null
                },
                onAddToPlaylist = if (isTempNetwork) null else {
                    {
                        selectedTrackForOptions = null
                        trackForPlaylistAdd = liveTrack
                    }
                },
                onOpenAlbum = matchingAlbum?.let { album ->
                    {
                        selectedTrackForOptions = null
                        showNowPlaying = false
                        openDetail(LibraryDetailRoute.Album(album.key))
                    }
                },
                onOpenArtist = matchingArtist?.let { artist ->
                    {
                        selectedTrackForOptions = null
                        showNowPlaying = false
                        openDetail(LibraryDetailRoute.Artist(artist.key))
                    }
                },
                onCoverAndLyrics = {
                    selectedTrackForOptions = null
                    coverAndLyricsTarget = CoverAndLyricsTarget(liveTrack)
                },
                onEditInfo = if (isTempNetwork) null else {
                    {
                        selectedTrackForOptions = null
                        editInfoTarget = liveTrack
                    }
                },
                onSaveToDevice = if (!isTempNetwork) null else {
                    {
                        selectedTrackForOptions = null
                        scope.launch {
                            controller.saveCachedTrackOffline(liveTrack)
                                .onSuccess { res ->
                                    val msg = when (res) {
                                        is OfflineSaver.SaveResult.Saved -> "Saved to ${res.location}"
                                        is OfflineSaver.SaveResult.AlreadySaved -> "Already saved in ${res.location}"
                                    }
                                    settingsToast = msg
                                }
                                .onFailure { err ->
                                    settingsToast = err.message ?: "Could not save track"
                                }
                        }
                    }
                },
                onInspectDetails = {
                    controller.inspectRepository.inspectTrack(liveTrack)
                    selectedTrackForOptions = null
                    openInspectTrack()
                },
                onDeleteTrack = if (isTempNetwork) null else {
                    {
                        selectedTrackForOptions = null
                        trackPendingDelete = liveTrack
                    }
                },
                onDismiss = { selectedTrackForOptions = null },
            )
        }

        trackPendingDelete?.let { pending ->
            ConfirmActionDialog(
                title = "Delete audio file?",
                message = "\"${pending.title}\" will be removed from your library and deleted from storage if permitted.",
                confirmLabel = "Delete",
                destructive = true,
                onConfirm = {
                    controller.deleteTrack(pending)
                    controller.auditRepository.removeRecordForTrack(pending)
                },
                onDismiss = { trackPendingDelete = null },
            )
        }
    }

    AnimatedNullableOverlay(value = heldAlbum) { album ->
        val trackWord = if (album.trackCount == 1) "track" else "tracks"
        CollectionContextMenu(
            title = album.title,
            subtitle = "${album.albumArtist} · ${album.trackCount} $trackWord",
            artworkModel = album.tracks.firstOrNull()?.toArtworkModel(),
            fallbackIcon = Icons.Rounded.Album,
            onPlay = { onPlayTracks(album.tracks, 0, false) },
            onShuffle = { onPlayTracks(album.tracks, -1, true) },
            onAddToQueue = { album.tracks.forEach { controller.enqueueEnd(it) } },
            onOpen = {
                openDetail(LibraryDetailRoute.Album(album.key))
            },
            onCoverAndLyrics = album.tracks.firstOrNull()?.let { leadTrack ->
                {
                    heldAlbum = null
                    coverAndLyricsTarget = CoverAndLyricsTarget(
                        track = leadTrack,
                        albumTracks = album.tracks,
                        titleOverride = album.title,
                    )
                }
            },
            onDismiss = { heldAlbum = null },
        )
    }

    AnimatedNullableOverlay(value = heldArtist) { artist ->
        val trackWord = if (artist.trackCount == 1) "track" else "tracks"
        val profile = library.artistProfiles[artist.key]
        val artModel: Any? = profile?.customImageUri?.takeIf { it.isNotBlank() }
            ?: artist.tracks.firstOrNull { it.hasCover }?.toArtworkModel()
        CollectionContextMenu(
            title = artist.name,
            subtitle = "${artist.trackCount} $trackWord",
            artworkModel = artModel,
            fallbackIcon = Icons.Rounded.Person,
            isCircleArt = true,
            onPlay = { onPlayTracks(artist.tracks, 0, false) },
            onShuffle = { onPlayTracks(artist.tracks, -1, true) },
            onAddToQueue = { artist.tracks.forEach { controller.enqueueEnd(it) } },
            onOpen = {
                openDetail(LibraryDetailRoute.Artist(artist.key))
            },
            onDismiss = { heldArtist = null },
        )
    }

    AnimatedNullableOverlay(value = heldPlaylist) { playlist ->
        val playlistTracks by remember(playlist.id) {
            controller.libraryRepository.observePlaylistTracks(playlist.id)
        }.collectAsStateWithLifecycle(initialValue = emptyList())
        val trackWord = if (playlist.trackCount == 1) "track" else "tracks"
        CollectionContextMenu(
            title = playlist.name,
            subtitle = "${playlist.trackCount} $trackWord",
            artworkModel = playlist.coverUri?.takeIf { it.isNotBlank() },
            fallbackIcon = Icons.AutoMirrored.Rounded.QueueMusic,
            onPlay = {
                scope.launch {
                    val loaded = playlistTracks.ifEmpty {
                        controller.libraryRepository.observePlaylistTracks(playlist.id).first()
                    }
                    if (loaded.isNotEmpty()) onPlayTracks(loaded, 0, false)
                }
            },
            onShuffle = {
                scope.launch {
                    val loaded = playlistTracks.ifEmpty {
                        controller.libraryRepository.observePlaylistTracks(playlist.id).first()
                    }
                    if (loaded.isNotEmpty()) onPlayTracks(loaded, -1, true)
                }
            },
            onAddToQueue = {
                scope.launch {
                    val loaded = playlistTracks.ifEmpty {
                        controller.libraryRepository.observePlaylistTracks(playlist.id).first()
                    }
                    loaded.forEach { controller.enqueueEnd(it) }
                }
            },
            onOpen = {
                openDetail(LibraryDetailRoute.PlaylistDetail(playlist.id))
            },
            onEdit = { editingPlaylist = playlist },
            onDelete = { playlistPendingDelete = playlist },
            onDismiss = { heldPlaylist = null },
        )
    }

    playlistPendingDelete?.let { pending ->
        ConfirmActionDialog(
            title = "Delete playlist?",
            message = "This will permanently remove \"${pending.name}\". Audio files on your device will not be deleted.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                scope.launch {
                    controller.libraryRepository.deletePlaylist(pending.id)
                    removeDetail(LibraryDetailRoute.PlaylistDetail(pending.id))
                }
            },
            onDismiss = { playlistPendingDelete = null },
        )
    }

    ProvideOverArtPolarity(
        overNowPlaying = overNowPlaying,
        accentPreset = accentPreset,
    ) {
        AnimatedNullableOverlay(value = trackForPlaylistAdd) { track ->
            AddToPlaylistSheet(
                track = track,
                playlists = library.playlists,
                onSelectPlaylist = { pl ->
                    scope.launch {
                        controller.libraryRepository.addTracksToPlaylist(pl.id, listOf(track.id))
                    }
                },
                onCreateNewAndAdd = {
                    pendingTrackForNewPlaylist = track
                    showCreatePlaylistDialog = true
                },
                onDismiss = { trackForPlaylistAdd = null },
            )
        }

        if (showCreatePlaylistDialog) {
            CreateOrRenamePlaylistDialog(
                title = "New Playlist",
                confirmLabel = "Create",
                onConfirm = { name ->
                    scope.launch {
                        val newId = controller.libraryRepository.createPlaylist(name)
                        pendingTrackForNewPlaylist?.let { t ->
                            controller.libraryRepository.addTracksToPlaylist(newId, listOf(t.id))
                            pendingTrackForNewPlaylist = null
                        }
                        openDetail(LibraryDetailRoute.PlaylistDetail(newId))
                    }
                },
                onDismiss = {
                    pendingTrackForNewPlaylist = null
                    showCreatePlaylistDialog = false
                },
            )
        }
    }

    editingPlaylist?.let { pl ->
        EditPlaylistMetadataDialog(
            playlist = pl,
            onSave = { newName, description, coverUri ->
                scope.launch {
                    controller.libraryRepository.updatePlaylistMetadata(
                        id = pl.id,
                        name = newName,
                        description = description,
                        coverUri = coverUri,
                    )
                }
            },
            onDismiss = { editingPlaylist = null },
        )
    }
    AnimatedNullableOverlay(value = pickTracksPlaylist) { pl ->
        PickTrackForPlaylistSheet(
            playlistName = pl.name,
            allTracks = tracks,
            onAddTrack = { track ->
                scope.launch {
                    controller.libraryRepository.addTracksToPlaylist(pl.id, listOf(track.id))
                }
            },
            onDismiss = { pickTracksPlaylist = null },
        )
    }

    // Hoisted outside layerBackdrop(backdrop) so frosted popup blur never recurses on itself
    AnimatedNullableOverlay(value = playlistMenuTarget) { (playlist, anchor) ->
        val isReordering = reorderPlaylistId == playlist.id
        AnchoredFrostPopover(
            anchorBoundsInWindow = anchor,
            onDismiss = { playlistMenuTarget = null },
            width = 236.dp,
        ) {
            PopupMenuActionRow(
                icon = Icons.Rounded.Add,
                label = "Add tracks",
                tint = colors.accent,
                onClick = {
                    playlistMenuTarget = null
                    pickTracksPlaylist = playlist
                },
            )
            PopupMenuActionRow(
                icon = Icons.Rounded.DragHandle,
                label = if (isReordering) "Done rearranging" else "Rearrange tracks",
                onClick = {
                    playlistMenuTarget = null
                    reorderPlaylistId = if (isReordering) null else playlist.id
                },
            )
            PopupMenuActionRow(
                icon = Icons.Rounded.Edit,
                label = "Edit details & cover",
                onClick = {
                    playlistMenuTarget = null
                    editingPlaylist = playlist
                },
            )
            PopupMenuDivider()
            PopupMenuActionRow(
                icon = Icons.Rounded.DeleteOutline,
                label = "Delete playlist",
                tint = colors.fakeCoral,
                onClick = {
                    playlistMenuTarget = null
                    playlistPendingDelete = playlist
                },
            )
        }
    }
}
