package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.library.AlbumSummary
import com.clashprojects.acoustiq.library.ArtistProfile
import com.clashprojects.acoustiq.library.ArtistSummary
import com.clashprojects.acoustiq.library.AudioFolder
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.GenreSummary
import com.clashprojects.acoustiq.library.LibraryDecade
import com.clashprojects.acoustiq.library.LibraryFormatFilter
import com.clashprojects.acoustiq.library.LibraryMediaFlags
import com.clashprojects.acoustiq.library.LibraryOrganizer
import com.clashprojects.acoustiq.library.LibrarySortOption
import com.clashprojects.acoustiq.library.Playlist
import com.clashprojects.acoustiq.library.SmartCollection
import com.clashprojects.acoustiq.network.NetworkShareConfig
import com.clashprojects.acoustiq.ui.components.CollectionArtTheme
import com.clashprojects.acoustiq.ui.components.CollectionArtTile
import com.clashprojects.acoustiq.ui.components.CoverTile
import com.clashprojects.acoustiq.ui.components.FastScroller
import com.clashprojects.acoustiq.ui.components.PillButton
import com.clashprojects.acoustiq.ui.components.SectionTitle
import com.clashprojects.acoustiq.ui.components.artTheme
import com.clashprojects.acoustiq.ui.theme.AcoustiQIcons
import com.clashprojects.acoustiq.ui.components.TrackListRow
import com.clashprojects.acoustiq.ui.components.scrollLetter
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.LocalAlbumGridColumns
import com.clashprojects.acoustiq.ui.theme.LocalOnSelectAlbumGridColumns
import com.clashprojects.acoustiq.ui.theme.LocalWindowWidthClass
import java.util.Locale

enum class AlbumSort(val label: String, val order: Comparator<AlbumSummary>) {
    TITLE("Title", compareBy { it.title.lowercase(Locale.getDefault()) }),
    ARTIST("Artist", compareBy({ it.albumArtist.lowercase(Locale.getDefault()) }, { it.title.lowercase(Locale.getDefault()) })),
    YEAR("Year", compareByDescending { album -> album.tracks.maxOf { it.year } }),
    RECENT("Recently Added", compareByDescending { album -> album.tracks.maxOf { it.dateModified } }),
}

@Composable
private fun ActionRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
fun TracksPage(
    tracks: List<AudioTrack>,
    sortOption: LibrarySortOption,
    sortAscending: Boolean,
    formatFilter: LibraryFormatFilter,
    decadeFilter: LibraryDecade? = null,
    mediaFlags: LibraryMediaFlags = LibraryMediaFlags(),
    listState: LazyListState,
    padding: PaddingValues,
    currentTrackId: Long?,
    isPlaying: Boolean,
    onSelectFormatFilter: (LibraryFormatFilter) -> Unit = {},
    onSelectDecadeFilter: (LibraryDecade?) -> Unit = {},
    onOpenSortSheet: (Rect?) -> Unit,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    var sortAnchor by remember { mutableStateOf<Rect?>(null) }
    val availableDecades = remember(tracks) { LibraryOrganizer.availableDecades(tracks) }
    val shown = remember(tracks, sortOption, sortAscending, formatFilter, decadeFilter, mediaFlags) {
        LibraryOrganizer.sortTracks(
            LibraryOrganizer.filterTracks(
                tracks = tracks,
                formatFilter = formatFilter,
                decadeFilter = decadeFilter,
                hasCover = mediaFlags::hasCover,
                hasLyrics = mediaFlags::hasLyrics,
            ),
            sortOption,
            sortAscending,
        )
    }
    val chipFilters = remember(formatFilter) {
        if (formatFilter == LibraryFormatFilter.NO_YEAR) {
            LibraryFormatFilter.QUICK_CHIPS + LibraryFormatFilter.NO_YEAR
        } else {
            LibraryFormatFilter.QUICK_CHIPS
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = padding) {
            item(key = "actions") {
                Column {
                    ActionRow {
                        if (shown.isNotEmpty()) {
                            PillButton("Play", { onPlayTracks(shown, 0, false) }, icon = Icons.Rounded.PlayArrow, filled = true)
                            PillButton("Shuffle", { onPlayTracks(shown, -1, true) }, icon = Icons.Rounded.Shuffle)
                        }
                        val activeSuffix = buildList {
                            if (formatFilter != LibraryFormatFilter.ALL) add(formatFilter.label)
                            if (decadeFilter != null) add(decadeFilter.label)
                        }.joinToString(" · ")
                        val filter = if (activeSuffix.isNotEmpty()) " · $activeSuffix" else ""
                        PillButton(
                            label = "${sortOption.label} ${if (sortAscending) "↑" else "↓"}$filter",
                            icon = Icons.Rounded.SwapVert,
                            onClick = { onOpenSortSheet(sortAnchor) },
                            modifier = Modifier.onGloballyPositioned { sortAnchor = it.boundsInWindow() },
                        )
                    }
                    // Single flat, zero-blur chip row for quick library filtering.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        chipFilters.forEach { chip ->
                            val selected = if (chip == LibraryFormatFilter.ALL) {
                                formatFilter == LibraryFormatFilter.ALL && decadeFilter == null
                            } else {
                                formatFilter == chip
                            }
                            FlatFilterChip(
                                label = chip.label,
                                selected = selected,
                                onClick = {
                                    if (chip == LibraryFormatFilter.ALL) {
                                        onSelectFormatFilter(LibraryFormatFilter.ALL)
                                        onSelectDecadeFilter(null)
                                    } else {
                                        onSelectFormatFilter(
                                            if (formatFilter == chip) LibraryFormatFilter.ALL else chip,
                                        )
                                    }
                                },
                            )
                        }
                        if (availableDecades.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(16.dp)
                                    .background(colors.hairline),
                            )
                            availableDecades.forEach { decade ->
                                val selected = decadeFilter == decade
                                FlatFilterChip(
                                    label = decade.label,
                                    selected = selected,
                                    onClick = { onSelectDecadeFilter(if (selected) null else decade) },
                                )
                            }
                        }
                    }
                }
            }
            if (shown.isEmpty()) {
                item(key = "none") {
                    Text(
                        text = "No tracks match this filter",
                        style = AcoustiQTypography.RowSubtitle,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                    )
                }
            }
            itemsIndexed(shown, key = { _, t -> t.id }) { idx, track ->
                TrackListRow(
                    track = track,
                    isCurrentTrack = currentTrackId == track.id,
                    isPlaying = isPlaying,
                    onClick = { onPlayTracks(shown, idx, false) },
                    onAnchoredOptionsClick = { rect -> onTrackOptions(track, rect) },
                    onHoldOptions = { onTrackOptions(track, null) },
                    showDivider = idx < shown.lastIndex,
                )
            }
        }
        FastScroller(
            listState = listState,
            label = { index ->
                val track = shown.getOrNull((index - 1).coerceAtLeast(0))
                when (sortOption) {
                    LibrarySortOption.TITLE -> track?.title
                    LibrarySortOption.ARTIST -> track?.artist
                    LibrarySortOption.ALBUM -> track?.album
                    else -> null
                }?.let(::scrollLetter)
            },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(padding),
        )
    }
}

@Composable
private fun FlatFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val bg = if (selected) colors.accent else colors.surface
    val fg = if (selected) colors.onAccent else colors.textPrimary
    val borderColor = if (selected) colors.accent else colors.hairline
    Text(
        text = label,
        style = AcoustiQTypography.RowSubtitle.copy(
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            fontFeatureSettings = "tnum",
        ),
        color = fg,
        maxLines = 1,
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .border(0.5.dp, borderColor, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
fun AlbumsPage(
    albums: List<AlbumSummary>,
    sort: AlbumSort,
    onSelectSort: (AlbumSort) -> Unit,
    listState: LazyListState,
    padding: PaddingValues,
    onOpenAlbum: (AlbumSummary) -> Unit,
    onAlbumHold: (AlbumSummary) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val widthClass = LocalWindowWidthClass.current
    val gridChoices = remember(widthClass) { widthClass.albumGridChoices() }
    val columns = widthClass.resolveAlbumGridColumns(LocalAlbumGridColumns.current)
    val onSelectColumns = LocalOnSelectAlbumGridColumns.current
    val gridSpacing = when {
        !widthClass.isTabletOrWide && columns >= 4 -> 10.dp
        !widthClass.isTabletOrWide && columns == 3 -> 12.dp
        widthClass.isTabletOrWide && columns >= 5 -> 12.dp
        else -> 16.dp
    }
    val showArtistSubtitle = if (widthClass.isTabletOrWide) columns < 5 else columns < 4
    var showGridMenu by remember { mutableStateOf(false) }
    val shown = remember(albums, sort) { albums.sortedWith(sort.order) }
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = padding) {
            item(key = "sort") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AlbumSort.entries.forEach { option ->
                            ChoiceChip(option.label, selected = option == sort, onClick = { onSelectSort(option) }, quiet = true)
                        }
                    }
                    Box {
                        Box(
                            modifier = Modifier
                                .width(46.dp)
                                .height(34.dp)
                                .clip(CircleShape)
                                .background(colors.surface)
                                .border(0.5.dp, colors.hairline, CircleShape)
                                .clickable { showGridMenu = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            AlbumGridSketch(columns = columns, color = colors.textPrimary, compact = true)
                        }
                        DropdownMenu(
                            expanded = showGridMenu,
                            onDismissRequest = { showGridMenu = false },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = colors.surfaceElevated,
                            shadowElevation = 10.dp,
                            border = BorderStroke(0.75.dp, colors.hairline),
                        ) {
                            gridChoices.forEach { count ->
                                val active = count == columns
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier.width(40.dp),
                                                contentAlignment = Alignment.CenterStart,
                                            ) {
                                                AlbumGridSketch(
                                                    columns = count,
                                                    color = if (active) colors.accent else colors.textSecondary,
                                                )
                                            }
                                            Text(
                                                text = "$count columns",
                                                style = AcoustiQTypography.RowSubtitle,
                                                color = if (active) colors.textPrimary else colors.textSecondary,
                                            )
                                        }
                                    },
                                    onClick = {
                                        showGridMenu = false
                                        onSelectColumns(count)
                                    },
                                )
                            }
                        }
                    }
                }
            }
            gridRows(shown, columns, key = { it.key }, spacing = gridSpacing) { album, modifier ->
                CoverTile(
                    title = album.title,
                    subtitle = if (showArtistSubtitle) album.albumArtist else "",
                    model = album.tracks.firstOrNull()?.toArtworkModel(),
                    onClick = { onOpenAlbum(album) },
                    onHold = { onAlbumHold(album) },
                    modifier = modifier,
                )
            }
        }
        FastScroller(
            listState = listState,
            label = { index ->
                val album = shown.getOrNull((index - 1).coerceAtLeast(0) * columns)
                when (sort) {
                    AlbumSort.TITLE -> album?.title
                    AlbumSort.ARTIST -> album?.albumArtist
                    else -> null
                }?.let(::scrollLetter)
            },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(padding),
        )
    }
}

@Composable
fun ArtistsPage(
    artists: List<ArtistSummary>,
    artistProfiles: Map<String, ArtistProfile>,
    listState: LazyListState,
    padding: PaddingValues,
    onOpenArtist: (ArtistSummary) -> Unit,
    onArtistHold: (ArtistSummary) -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = padding) {
            itemsIndexed(artists, key = { _, a -> a.key }) { idx, artist ->
                LibraryEntryRow(
                    title = artist.name,
                    subtitle = "${countLabel(artist.albumCount, "album")} · ${countLabel(artist.trackCount, "track")}",
                    model = rememberArtistImage(artist, artistProfiles[artist.key]),
                    fallbackIcon = Icons.Rounded.Person,
                    shape = CircleShape,
                    onClick = { onOpenArtist(artist) },
                    onHold = { onArtistHold(artist) },
                    showDivider = idx < artists.lastIndex,
                )
            }
        }
        FastScroller(
            listState = listState,
            label = { index -> artists.getOrNull(index)?.name?.let(::scrollLetter) },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(padding),
        )
    }
}

@Composable
fun GenresPage(
    genres: List<GenreSummary>,
    listState: LazyListState,
    padding: PaddingValues,
    onOpenGenre: (GenreSummary) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val columns = LocalWindowWidthClass.current.albumGridColumns
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = padding) {
        if (genres.isEmpty()) {
            item(key = "none") {
                Text(
                    text = "None of your tracks has a genre tag",
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                )
            }
        }
        item(key = "top") { Spacer(modifier = Modifier.height(10.dp)) }
        gridRows(genres, columns, key = { it.key }) { genre, modifier ->
            GenreTile(genre = genre, onClick = { onOpenGenre(genre) }, modifier = modifier)
        }
    }
}

@Composable
fun FoldersPage(
    folders: List<AudioFolder>,
    listState: LazyListState,
    padding: PaddingValues,
    networkShares: List<NetworkShareConfig> = emptyList(),
    onOpenNetworkShare: (NetworkShareConfig) -> Unit = {},
    onBrowse: () -> Unit,
    onOpenSystemFiles: () -> Unit,
    onRescan: () -> Unit,
    onOpenFolder: (AudioFolder) -> Unit,
) {
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = padding) {
        item(key = "actions") {
            ActionRow {
                PillButton("Browse", onBrowse, icon = Icons.Rounded.FolderOpen)
                PillButton("System Files", onOpenSystemFiles, icon = Icons.Rounded.FileOpen)
                PillButton("Rescan", onRescan, icon = Icons.Rounded.Refresh)
            }
        }
        itemsIndexed(networkShares, key = { _, share -> "net_${share.id}" }) { idx, share ->
            LibraryEntryRow(
                title = share.name,
                subtitle = "${share.type.label} · ${share.endpoint.removePrefix("https://").removePrefix("http://")}",
                model = null,
                fallbackIcon = Icons.Rounded.FolderOpen,
                onClick = { onOpenNetworkShare(share) },
                showDivider = idx < networkShares.lastIndex || folders.isNotEmpty(),
            )
        }
        itemsIndexed(folders, key = { _, f -> f.path }) { idx, folder ->
            FolderRow(folder = folder, onClick = { onOpenFolder(folder) }, showDivider = idx < folders.lastIndex)
        }
    }
}

@Composable
fun PlaylistsPage(
    playlists: List<Playlist>,
    likedTracks: List<AudioTrack>,
    collections: Map<SmartCollection, List<AudioTrack>>,
    listState: LazyListState,
    padding: PaddingValues,
    onCreatePlaylist: () -> Unit,
    onImportM3u: () -> Unit,
    onOpenLikedSongs: () -> Unit,
    onOpenCollection: (SmartCollection) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onPlaylistHold: (Playlist) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val automatic = remember(collections) { SmartCollection.entries.filter { !collections[it].isNullOrEmpty() } }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = padding) {
        item(key = "actions") {
            ActionRow {
                PillButton("New Playlist", onCreatePlaylist, icon = Icons.Rounded.Add, filled = true)
                PillButton("Import M3U", onImportM3u, icon = Icons.Rounded.FileOpen)
            }
        }
        item(key = "liked") {
            LibraryEntryRow(
                title = "Liked Songs",
                subtitle = countLabel(likedTracks.size, "track"),
                model = null,
                fallbackIcon = AcoustiQIcons.HeartOutline,
                onClick = onOpenLikedSongs,
                showDivider = playlists.isNotEmpty(),
                leadingArt = {
                    CollectionArtTile(
                        theme = CollectionArtTheme.LIKED,
                        icon = AcoustiQIcons.HeartOutline,
                        modifier = Modifier.size(48.dp),
                    )
                },
            )
        }
        itemsIndexed(playlists, key = { _, p -> p.id }) { idx, playlist ->
            LibraryEntryRow(
                title = playlist.name,
                subtitle = countLabel(playlist.trackCount, "track") +
                    if (playlist.description.isNotBlank()) " · ${playlist.description}" else "",
                model = playlist.coverUri?.takeIf { it.isNotBlank() },
                fallbackIcon = Icons.AutoMirrored.Rounded.QueueMusic,
                onClick = { onOpenPlaylist(playlist) },
                onHold = { onPlaylistHold(playlist) },
                showDivider = idx < playlists.lastIndex,
                leadingArt = if (playlist.coverUri.isNullOrBlank()) {
                    {
                        CollectionArtTile(
                            theme = CollectionArtTheme.PLAYLIST,
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            modifier = Modifier.size(48.dp),
                        )
                    }
                } else {
                    null
                },
            )
        }
        if (playlists.isEmpty()) {
            item(key = "none") {
                Text(
                    text = "Playlists you make appear here",
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
        }
        if (automatic.isNotEmpty()) {
            item(key = "automatic") { SectionTitle(title = "Automatic Lists") }
            itemsIndexed(automatic, key = { _, c -> c }) { idx, collection ->
                LibraryEntryRow(
                    title = collection.label,
                    subtitle = countLabel(collections[collection].orEmpty().size, "track"),
                    model = null,
                    fallbackIcon = collection.icon,
                    onClick = { onOpenCollection(collection) },
                    showDivider = idx < automatic.lastIndex,
                    leadingArt = {
                        CollectionArtTile(
                            theme = collection.artTheme(),
                            icon = collection.icon,
                            modifier = Modifier.size(48.dp),
                        )
                    },
                )
            }
        }
    }
}
