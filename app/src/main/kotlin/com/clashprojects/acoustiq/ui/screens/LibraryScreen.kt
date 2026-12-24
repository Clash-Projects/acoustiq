package com.clashprojects.acoustiq.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.clashprojects.acoustiq.library.AlbumSummary
import com.clashprojects.acoustiq.library.ArtistProfile
import com.clashprojects.acoustiq.library.ArtistSummary
import com.clashprojects.acoustiq.library.AudioFolder
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.LibraryFormatFilter
import com.clashprojects.acoustiq.library.LibraryOrganizer
import com.clashprojects.acoustiq.library.LibrarySortOption
import com.clashprojects.acoustiq.library.Playlist
import com.clashprojects.acoustiq.ui.chrome.bottomChromePadding
import com.clashprojects.acoustiq.ui.components.TrackArtworkLoader
import com.clashprojects.acoustiq.ui.components.TrackListRow
import com.clashprojects.acoustiq.ui.components.onSecondaryClick
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.LocalWindowWidthClass

enum class LibrarySubTab(val label: String) {
    TRACKS("Tracks"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    FOLDERS("Folders"),
    PLAYLISTS("Playlists"),
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    title: String,
    subTab: LibrarySubTab,
    onSelectSubTab: (LibrarySubTab) -> Unit,
    tracks: List<AudioTrack>,
    folders: List<AudioFolder>,
    playlists: List<Playlist>,
    artistProfiles: Map<String, ArtistProfile> = emptyMap(),
    listState: LazyListState,
    searchQuery: String,
    showSearchInput: Boolean,
    onSearchQueryChange: (String) -> Unit,
    sortOption: LibrarySortOption,
    sortAscending: Boolean,
    formatFilter: LibraryFormatFilter,
    currentTrackId: Long?,
    isPlaying: Boolean,
    hasAudioPermission: Boolean,
    topInset: Dp,
    onRescan: () -> Unit,
    onOpenDirectoryPicker: () -> Unit,
    onImportM3u: () -> Unit = onOpenDirectoryPicker,
    onOpenSystemFiles: () -> Unit,
    onOpenSortSheet: (Rect?) -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenLikedSongs: () -> Unit = {},
    onOpenAlbum: (AlbumSummary) -> Unit,
    onAlbumHold: (AlbumSummary) -> Unit = {},
    onOpenArtist: (ArtistSummary) -> Unit,
    onArtistHold: (ArtistSummary) -> Unit = {},
    onOpenFolder: (AudioFolder) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onPlaylistHold: (Playlist) -> Unit = {},
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val widthClass = LocalWindowWidthClass.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val imageLoader = remember(context) { TrackArtworkLoader.get(context) }
    val searchFocus = remember { FocusRequester() }
    var sortAnchorBounds by remember { mutableStateOf<Rect?>(null) }

    LaunchedEffect(showSearchInput) {
        if (showSearchInput) {
            runCatching { searchFocus.requestFocus() }
        }
    }

    // Scope formatFilter strictly to Tracks / Search so Albums & Artists never silently show 0 items
    val effectiveFilter = if (showSearchInput || subTab == LibrarySubTab.TRACKS) {
        formatFilter
    } else {
        LibraryFormatFilter.ALL
    }
    val organizedTracks = remember(tracks, sortOption, sortAscending, effectiveFilter) {
        val filtered = LibraryOrganizer.filterTracks(tracks, effectiveFilter)
        LibraryOrganizer.sortTracks(filtered, sortOption, sortAscending)
    }
    val albums = remember(tracks, sortAscending) {
        val built = LibraryOrganizer.buildAlbums(tracks)
        if (sortAscending) built else built.reversed()
    }
    val artists = remember(tracks, sortAscending) {
        val built = LibraryOrganizer.buildArtists(tracks)
        if (sortAscending) built else built.reversed()
    }
    val likedCount = remember(tracks) { tracks.count { it.isLiked } }
    val columns = widthClass.albumGridColumns
    val albumRows = remember(albums, columns) { albums.chunked(columns) }

    val subtitleText = when {
        showSearchInput -> "${organizedTracks.size} ${if (organizedTracks.size == 1) "result" else "results"}"
        subTab == LibrarySubTab.TRACKS -> "${organizedTracks.size} ${if (organizedTracks.size == 1) "track" else "tracks"}"
        subTab == LibrarySubTab.ALBUMS -> "${albums.size} ${if (albums.size == 1) "album" else "albums"}"
        subTab == LibrarySubTab.ARTISTS -> "${artists.size} ${if (artists.size == 1) "artist" else "artists"}"
        subTab == LibrarySubTab.FOLDERS -> "${folders.size} root ${if (folders.size == 1) "folder" else "folders"}"
        else -> "${playlists.size} ${if (playlists.size == 1) "playlist" else "playlists"}"
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topInset, bottom = bottomChromePadding),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 72.dp, top = 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        style = AcoustiQTypography.ScreenTitle,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitleText,
                        style = AcoustiQTypography.MonoBadge,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (hasAudioPermission && !showSearchInput) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HeaderPillButton(
                            icon = Icons.Rounded.FolderOpen,
                            label = "Browse",
                            onClick = onOpenDirectoryPicker,
                        )
                        HeaderPillButton(
                            icon = Icons.Rounded.Refresh,
                            label = "Rescan",
                            onClick = onRescan,
                        )
                    }
                }
            }
        }

        item {
            AnimatedVisibility(
                visible = showSearchInput,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 6.dp)
                        .focusRequester(searchFocus),
                    placeholder = {
                        Text(
                            text = "Filter title, artist, album",
                            style = AcoustiQTypography.RowSubtitle,
                            color = colors.textSecondary,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = colors.textSecondary,
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear",
                                    tint = colors.textSecondary,
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.surface,
                        unfocusedContainerColor = colors.surface,
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.hairline,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                    ),
                )
            }
        }

        if (!showSearchInput) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LibrarySubTab.entries.forEach { tab ->
                        val active = tab == subTab
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) colors.accent else colors.surfaceElevated)
                                .border(0.5.dp, if (active) colors.accent else colors.hairline, CircleShape)
                                .clickable { onSelectSubTab(tab) }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = tab.label,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) colors.onAccent else colors.textSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        if (!showSearchInput && subTab == LibrarySubTab.TRACKS && tracks.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.surface)
                            .border(0.5.dp, colors.hairline, CircleShape)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .onGloballyPositioned { coords -> sortAnchorBounds = coords.boundsInWindow() }
                            .clickable { onOpenSortSheet(sortAnchorBounds) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapVert,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        val dirArrow = if (sortAscending) "↑" else "↓"
                        val filterTag = if (formatFilter != LibraryFormatFilter.ALL) " · ${formatFilter.label}" else ""
                        Text(
                            text = "${sortOption.label} $dirArrow$filterTag",
                            style = AcoustiQTypography.MonoBadge,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        if (tracks.isEmpty() && subTab != LibrarySubTab.PLAYLISTS) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = if (hasAudioPermission) "No matching tracks" else "Audio storage permission required",
                        style = AcoustiQTypography.RowTitle,
                        color = colors.textPrimary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onRescan,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent,
                            ),
                        ) {
                            Text(
                                text = if (hasAudioPermission) "Scan Library" else "Grant Permission",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        if (hasAudioPermission) {
                            Button(
                                onClick = onOpenSystemFiles,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.surfaceElevated,
                                    contentColor = colors.textPrimary,
                                ),
                            ) {
                                Text(
                                    text = "System Files",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        } else if (showSearchInput || subTab == LibrarySubTab.TRACKS) {
            itemsIndexed(organizedTracks, key = { _, t -> t.id }) { idx, track ->
                TrackListRow(
                    track = track,
                    isCurrentTrack = currentTrackId == track.id,
                    isPlaying = isPlaying,
                    onClick = { onPlayTracks(organizedTracks, idx, false) },
                    onAnchoredOptionsClick = { rect -> onTrackOptions(track, rect) },
                    onHoldOptions = { onTrackOptions(track, null) },
                    showDivider = idx < organizedTracks.lastIndex,
                )
            }
        } else {
            when (subTab) {
                LibrarySubTab.ALBUMS -> {
                    itemsIndexed(albumRows, key = { idx, row -> "${idx}_${row.first().key}" }) { _, row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            for (col in 0 until columns) {
                                val album = row.getOrNull(col)
                                if (album != null) {
                                    AlbumGridCard(
                                        album = album,
                                        imageLoader = imageLoader,
                                        onClick = { onOpenAlbum(album) },
                                        onHold = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onAlbumHold(album)
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                LibrarySubTab.ARTISTS -> {
                    itemsIndexed(artists, key = { _, a -> a.key }) { idx, artist ->
                        val profile = artistProfiles[artist.key]
                        val fallbackArtTrack = artist.tracks.firstOrNull { it.hasCover }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSecondaryClick(artist.key) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onArtistHold(artist)
                                }
                                .combinedClickable(
                                    onClick = { onOpenArtist(artist) },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onArtistHold(artist)
                                    },
                                ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(64.dp)
                                    .padding(horizontal = 20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(colors.surfaceElevated),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    if (!profile?.customImageUri.isNullOrBlank()) {
                                        AsyncImage(
                                            model = profile?.customImageUri,
                                            contentDescription = artist.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else if (fallbackArtTrack != null) {
                                        AsyncImage(
                                            model = fallbackArtTrack.toArtworkModel(),
                                            imageLoader = imageLoader,
                                            contentDescription = artist.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = artist.name,
                                        style = AcoustiQTypography.RowTitle,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val albumWord = if (artist.albumCount == 1) "album" else "albums"
                                    val trackWord = if (artist.trackCount == 1) "track" else "tracks"
                                    Text(
                                        text = "${artist.albumCount} $albumWord · ${artist.trackCount} $trackWord",
                                        style = AcoustiQTypography.RowSubtitle,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                    )
                                }
                            }
                            if (idx < artists.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 76.dp, end = 20.dp),
                                    thickness = 0.5.dp,
                                    color = colors.hairline,
                                )
                            }
                        }
                    }
                }

                LibrarySubTab.FOLDERS -> {
                    if (folders.isEmpty()) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                HeaderPillButton(
                                    icon = Icons.Rounded.FolderOpen,
                                    label = "Browse Folders",
                                    onClick = onOpenDirectoryPicker,
                                )
                                HeaderPillButton(
                                    icon = Icons.Rounded.CreateNewFolder,
                                    label = "System Files",
                                    onClick = onOpenSystemFiles,
                                )
                            }
                        }
                    }
                    itemsIndexed(folders, key = { _, f -> f.path }) { idx, folder ->
                        FolderRow(
                            folder = folder,
                            onClick = { onOpenFolder(folder) },
                            showDivider = idx < folders.lastIndex,
                        )
                    }
                }

                LibrarySubTab.PLAYLISTS -> {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            HeaderPillButton(
                                icon = Icons.Rounded.Add,
                                label = "New Playlist",
                                accent = true,
                                onClick = onCreatePlaylist,
                            )
                            HeaderPillButton(
                                icon = Icons.Rounded.FileOpen,
                                label = "Import M3U",
                                onClick = onImportM3u,
                            )
                        }
                    }
                    // Built-in Liked Songs collection
                    item(key = "liked_songs_collection") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenLikedSongs),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(64.dp)
                                    .padding(horizontal = 20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.fakeCoral.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Favorite,
                                        contentDescription = null,
                                        tint = colors.fakeCoral,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "Liked Songs",
                                        style = AcoustiQTypography.RowTitle,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                    )
                                    val likedWord = if (likedCount == 1) "track" else "tracks"
                                    Text(
                                        text = "$likedCount $likedWord",
                                        style = AcoustiQTypography.RowSubtitle,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                    )
                                }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 76.dp, end = 20.dp),
                                thickness = 0.5.dp,
                                color = colors.hairline,
                            )
                        }
                    }
                    if (playlists.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "No custom playlists yet",
                                    style = AcoustiQTypography.RowSubtitle,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    } else {
                        itemsIndexed(playlists, key = { _, p -> p.id }) { idx, playlist ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onSecondaryClick(playlist.id) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onPlaylistHold(playlist)
                                    }
                                    .combinedClickable(
                                        onClick = { onOpenPlaylist(playlist) },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onPlaylistHold(playlist)
                                        },
                                    ),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(64.dp)
                                        .padding(horizontal = 20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colors.surfaceElevated),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (!playlist.coverUri.isNullOrBlank()) {
                                            AsyncImage(
                                                model = playlist.coverUri,
                                                contentDescription = playlist.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                                contentDescription = null,
                                                tint = colors.accent,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = playlist.name,
                                            style = AcoustiQTypography.RowTitle,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val plTrackWord = if (playlist.trackCount == 1) "track" else "tracks"
                                        val plSub = if (playlist.description.isNotBlank()) {
                                            "${playlist.trackCount} $plTrackWord · ${playlist.description}"
                                        } else {
                                            "${playlist.trackCount} $plTrackWord"
                                        }
                                        Text(
                                            text = plSub,
                                            style = AcoustiQTypography.RowSubtitle,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (idx < playlists.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 76.dp, end = 20.dp),
                                        thickness = 0.5.dp,
                                        color = colors.hairline,
                                    )
                                }
                            }
                        }
                    }
                }

                LibrarySubTab.TRACKS -> Unit
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumGridCard(
    album: AlbumSummary,
    imageLoader: coil.ImageLoader,
    onClick: () -> Unit,
    onHold: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = modifier
            .onSecondaryClick(album.key) { onHold() }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onHold,
            ),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceElevated),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Album,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(28.dp),
            )
            album.tracks.firstOrNull()?.let { first ->
                AsyncImage(
                    model = first.toArtworkModel(),
                    imageLoader = imageLoader,
                    contentDescription = album.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Text(
            text = album.title,
            style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = album.albumArtist,
            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val trackWord = if (album.trackCount == 1) "track" else "tracks"
        val badge = if (album.maxBitDepth > 16 || album.maxSampleRate > 48000) {
            "${album.trackCount} $trackWord · ${album.maxBitDepth}/${album.maxSampleRate / 1000}k"
        } else {
            "${album.trackCount} $trackWord"
        }
        Text(
            text = badge,
            style = AcoustiQTypography.MonoBadge.copy(fontSize = 10.sp),
            color = colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun HeaderPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (accent) colors.accent else colors.surfaceElevated)
            .border(0.5.dp, if (accent) colors.accent else colors.hairline, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (accent) colors.onAccent else colors.textSecondary,
            modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = AcoustiQTypography.DockLabel,
            color = if (accent) colors.onAccent else colors.textPrimary,
            maxLines = 1,
        )
    }
}
