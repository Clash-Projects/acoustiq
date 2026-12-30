package com.clashprojects.acoustiq.ui.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clashprojects.acoustiq.library.AudioFolder
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.network.NetworkShareConfig
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.ui.chrome.AcoustiQTab
import com.clashprojects.acoustiq.ui.components.CollectionArtTheme
import com.clashprojects.acoustiq.ui.components.artTheme
import com.clashprojects.acoustiq.ui.screens.AlbumDetailView
import com.clashprojects.acoustiq.ui.screens.AlbumsPage
import com.clashprojects.acoustiq.ui.screens.ArtistDetailView
import com.clashprojects.acoustiq.ui.screens.ArtistsPage
import com.clashprojects.acoustiq.ui.screens.EmptyLibrary
import com.clashprojects.acoustiq.ui.screens.FolderDetailView
import com.clashprojects.acoustiq.ui.screens.FoldersPage
import com.clashprojects.acoustiq.ui.screens.GenresPage
import com.clashprojects.acoustiq.ui.screens.HomeScreen
import com.clashprojects.acoustiq.ui.screens.LibraryScreen
import com.clashprojects.acoustiq.ui.screens.LibrarySubTab
import com.clashprojects.acoustiq.ui.screens.PlaylistDetailView
import com.clashprojects.acoustiq.ui.screens.PlaylistsPage
import com.clashprojects.acoustiq.ui.screens.SearchScreen
import com.clashprojects.acoustiq.ui.screens.StatsScreen
import com.clashprojects.acoustiq.ui.screens.TrackCollectionView
import com.clashprojects.acoustiq.ui.screens.TracksPage
import com.clashprojects.acoustiq.ui.screens.countLabel
import com.clashprojects.acoustiq.ui.screens.icon
import com.clashprojects.acoustiq.ui.theme.AcoustiQIcons
import kotlinx.coroutines.launch

/** Actions of the shell that need an Android launcher or permission from the activity. */
internal class ShellActions(
    val onScanOrGrantAudio: () -> Unit,
    val onOpenSystemFiles: () -> Unit,
    val onOpenInspectSystemFiles: () -> Unit,
    val onImportM3u: () -> Unit,
    val onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    val networkShares: List<NetworkShareConfig> = emptyList(),
    val onOpenNetworkShare: (NetworkShareConfig) -> Unit = {},
)

/** The current tab, search, or detail page. Deeper pages slide in from the right, going back reverses it. */
@Composable
internal fun ShellState.ShellContent(
    controller: PlaybackController,
    library: ShellLibrary,
    currentTrack: AudioTrack?,
    isPlaying: Boolean,
    hasAudioPermission: Boolean,
    topInset: Dp,
    actions: ShellActions,
) {
    val onTrackOptions = { track: AudioTrack, anchor: Rect? ->
        selectedTrackForOptions = track to anchor
    }
    AnimatedContent(
        targetState = page,
        transitionSpec = { pageTransition() },
        label = "shellPage",
    ) { shown ->
        when (shown) {
            is ShellPage.Detail -> DetailPage(
                page = shown,
                controller = controller,
                library = library,
                currentTrackId = currentTrack?.id,
                isPlaying = isPlaying,
                topInset = topInset,
                onPlayTracks = actions.onPlayTracks,
                onTrackOptions = onTrackOptions,
            )

            ShellPage.Search -> SearchPage(controller, library, currentTrack, isPlaying, topInset, actions, onTrackOptions)

            is ShellPage.Tab -> when (shown.tab) {
                AcoustiQTab.HOME -> HomeScreen(
                    controller = controller,
                    catalog = library.catalog,
                    likedCount = library.likedTracks.size,
                    listState = homeListState,
                    currentTrack = currentTrack,
                    isPlaying = isPlaying,
                    hasAudioPermission = hasAudioPermission,
                    topInset = topInset,
                    onOpenSignalPath = { showSignalPathModal = true },
                    onOpenLikedSongs = { openDetail(LibraryDetailRoute.LikedSongs) },
                    onOpenDailyMix = { openDetail(LibraryDetailRoute.DailyMix) },
                    onOpenStats = { openDetail(LibraryDetailRoute.Stats) },
                    onOpenCollection = { openDetail(LibraryDetailRoute.Collection(it)) },
                    onOpenGenre = { genre -> openDetail(LibraryDetailRoute.Genre(genre.key)) },
                    onOpenAlbum = { album -> openDetail(LibraryDetailRoute.Album(album.key)) },
                    onAlbumHold = { album -> heldAlbum = album },
                    onScanOrGrant = actions.onScanOrGrantAudio,
                    onPlayTracks = actions.onPlayTracks,
                    onTrackOptions = onTrackOptions,
                )

                AcoustiQTab.LIBRARY -> LibraryPage(library, currentTrack, isPlaying, hasAudioPermission, topInset, actions, onTrackOptions)

                AcoustiQTab.INSPECT -> InspectTabContent(
                    controller = controller,
                    tracks = library.tracks,
                    subTab = inspectSubTab,
                    onSelectSubTab = { inspectSubTab = it },
                    scrollState = inspectScrollState,
                    auditListState = auditListState,
                    duplicatesListState = duplicatesListState,
                    topInset = topInset,
                    onOpenSearchPicker = { showInspectSearchSheet = true },
                    onOpenFolderPicker = { showInspectFolderSheet = true },
                    onOpenSystemFiles = actions.onOpenInspectSystemFiles,
                    onOpenCoverAndLyrics = { track ->
                        coverAndLyricsTarget = com.clashprojects.acoustiq.ui.components.CoverAndLyricsTarget(track)
                    },
                    onOpenGuide = { showInspectGuideModal = true },
                    onOpenStartAudit = { showStartAuditSheet = true },
                    onSelectAuditRecord = { record -> selectedAuditRecord = record },
                    onHoldAuditRecord = { heldAuditRecord = it },
                    onOpenDuplicatesGuide = { showDuplicatesGuide = true },
                    onOpenDuplicateGroup = { entry -> selectedDuplicateGroupKey = entry.key },
                    onRemoveAllDuplicates = { extraTracks, label ->
                        if (extraTracks.isNotEmpty()) pendingDuplicateDelete = extraTracks to label
                    },
                )
            }
        }
    }
}

private fun AnimatedContentTransitionScope<ShellPage>.pageTransition(): ContentTransform {
    val from = initialState
    val to = targetState
    val forward = if (from is ShellPage.Tab && to is ShellPage.Tab) {
        to.tab.ordinal > from.tab.ordinal
    } else {
        to.depth > from.depth
    }
    val direction = if (forward) 1 else -1
    val slide = tween<IntOffset>(PAGE_SLIDE_MS, easing = FastOutSlowInEasing)
    return (
        fadeIn(tween(PAGE_SLIDE_MS, delayMillis = PAGE_FADE_OUT_MS / 2)) +
            slideInHorizontally(slide) { width -> direction * width / 10 }
        ) togetherWith (
        fadeOut(tween(PAGE_FADE_OUT_MS)) +
            slideOutHorizontally(slide) { width -> -direction * width / 16 }
        )
}

@Composable
private fun ShellState.LibraryPage(
    library: ShellLibrary,
    currentTrack: AudioTrack?,
    isPlaying: Boolean,
    hasAudioPermission: Boolean,
    topInset: Dp,
    actions: ShellActions,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
) {
    LibraryScreen(
        subTab = librarySubTab,
        onSelectSubTab = { librarySubTab = it },
        listStates = libraryListStates,
        subtitle = { tab ->
            when (tab) {
                LibrarySubTab.TRACKS -> countLabel(library.tracks.size, "track")
                LibrarySubTab.ALBUMS -> countLabel(library.albums.size, "album")
                LibrarySubTab.ARTISTS -> countLabel(library.artists.size, "artist")
                LibrarySubTab.GENRES -> countLabel(library.genres.size, "genre")
                LibrarySubTab.FOLDERS -> countLabel(library.folders.size, "folder")
                LibrarySubTab.PLAYLISTS -> countLabel(library.playlists.size, "playlist")
            }
        },
        topInset = topInset,
    ) { tab, listState, padding ->
        if (library.tracks.isEmpty() && tab != LibrarySubTab.PLAYLISTS && tab != LibrarySubTab.FOLDERS) {
            if (library.catalog.isLoaded || !hasAudioPermission) {
                EmptyLibrary(hasAudioPermission, actions.onScanOrGrantAudio, Modifier.padding(padding))
            }
            return@LibraryScreen
        }
        when (tab) {
            LibrarySubTab.TRACKS -> TracksPage(
                tracks = library.tracks,
                sortOption = sortOption,
                sortAscending = sortAscending,
                formatFilter = formatFilter,
                listState = listState,
                padding = padding,
                currentTrackId = currentTrack?.id,
                isPlaying = isPlaying,
                onOpenSortSheet = { anchor ->
                    sortFilterAnchor = anchor
                    showSortFilterSheet = true
                },
                onPlayTracks = actions.onPlayTracks,
                onTrackOptions = onTrackOptions,
            )

            LibrarySubTab.ALBUMS -> AlbumsPage(
                albums = library.albums,
                sort = albumSort,
                onSelectSort = { albumSort = it },
                listState = listState,
                padding = padding,
                onOpenAlbum = { album -> openDetail(LibraryDetailRoute.Album(album.key)) },
                onAlbumHold = { album -> heldAlbum = album },
            )

            LibrarySubTab.ARTISTS -> ArtistsPage(
                artists = library.artists,
                artistProfiles = library.artistProfiles,
                listState = listState,
                padding = padding,
                onOpenArtist = { artist -> openDetail(LibraryDetailRoute.Artist(artist.key)) },
                onArtistHold = { artist -> heldArtist = artist },
            )

            LibrarySubTab.GENRES -> GenresPage(
                genres = library.genres,
                listState = listState,
                padding = padding,
                onOpenGenre = { genre -> openDetail(LibraryDetailRoute.Genre(genre.key)) },
            )

            LibrarySubTab.FOLDERS -> FoldersPage(
                folders = library.folders,
                listState = listState,
                padding = padding,
                networkShares = actions.networkShares,
                onOpenNetworkShare = actions.onOpenNetworkShare,
                onBrowse = { showDirectoryPicker = true },
                onOpenSystemFiles = actions.onOpenSystemFiles,
                onRescan = actions.onScanOrGrantAudio,
                onOpenFolder = { folder -> openDetail(LibraryDetailRoute.Folder(folder.path)) },
            )

            LibrarySubTab.PLAYLISTS -> PlaylistsPage(
                playlists = library.playlists,
                likedTracks = library.likedTracks,
                collections = library.catalog.collections,
                listState = listState,
                padding = padding,
                onCreatePlaylist = { showCreatePlaylistDialog = true },
                onImportM3u = actions.onImportM3u,
                onOpenLikedSongs = { openDetail(LibraryDetailRoute.LikedSongs) },
                onOpenCollection = { openDetail(LibraryDetailRoute.Collection(it)) },
                onOpenPlaylist = { playlist -> openDetail(LibraryDetailRoute.PlaylistDetail(playlist.id)) },
                onPlaylistHold = { playlist -> heldPlaylist = playlist },
            )
        }
    }
}

@Composable
private fun ShellState.SearchPage(
    controller: PlaybackController,
    library: ShellLibrary,
    currentTrack: AudioTrack?,
    isPlaying: Boolean,
    topInset: Dp,
    actions: ShellActions,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
) {
    val settings by controller.appSettings.state.collectAsStateWithLifecycle()
    SearchScreen(
        query = searchQuery,
        onQueryChange = { searchQuery = it },
        catalog = library.catalog,
        playlists = library.playlists,
        artistProfiles = library.artistProfiles,
        recentSearches = settings.recentSearches,
        onRememberSearch = controller.appSettings::addRecentSearch,
        onClearRecentSearches = { controller.appSettings.clearRecentSearches() },
        listState = searchListState,
        currentTrackId = currentTrack?.id,
        isPlaying = isPlaying,
        topInset = topInset,
        onOpenAlbum = { album -> openDetail(LibraryDetailRoute.Album(album.key)) },
        onAlbumHold = { album -> heldAlbum = album },
        onOpenArtist = { artist -> openDetail(LibraryDetailRoute.Artist(artist.key)) },
        onArtistHold = { artist -> heldArtist = artist },
        onOpenGenre = { genre -> openDetail(LibraryDetailRoute.Genre(genre.key)) },
        onOpenPlaylist = { playlist -> openDetail(LibraryDetailRoute.PlaylistDetail(playlist.id)) },
        onPlaylistHold = { playlist -> heldPlaylist = playlist },
        onPlayTracks = actions.onPlayTracks,
        onTrackOptions = onTrackOptions,
    )
}

@Composable
private fun ShellState.DetailPage(
    page: ShellPage.Detail,
    controller: PlaybackController,
    library: ShellLibrary,
    currentTrackId: Long?,
    isPlaying: Boolean,
    topInset: Dp,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val listState = remember(page) { listStateFor(page) }
    val collection: @Composable (String, List<AudioTrack>, ImageVector, String, String, CollectionArtTheme?, Boolean) -> Unit =
        { title, tracks, icon, emptyTitle, emptyMessage, artTheme, fanDailyMix ->
            TrackCollectionView(
                title = title,
                tracks = tracks,
                emptyTitle = emptyTitle,
                emptyMessage = emptyMessage,
                fallbackIcon = icon,
                listState = listState,
                currentTrackId = currentTrackId,
                isPlaying = isPlaying,
                topInset = topInset,
                onBack = { goBack() },
                onPlayTracks = onPlayTracks,
                onTrackOptions = onTrackOptions,
                artTheme = artTheme,
                fanDailyMix = fanDailyMix,
            )
        }
    when (val route = page.route) {
        LibraryDetailRoute.LikedSongs -> collection(
            "Liked Songs", library.likedTracks, AcoustiQIcons.HeartOutline,
            "No liked songs yet", "Tap the heart on a track and it is kept here.",
            CollectionArtTheme.LIKED, false,
        )

        LibraryDetailRoute.DailyMix -> collection(
            "Daily Mix", library.catalog.dailyMix, Icons.Rounded.Shuffle,
            "Nothing to mix yet", "Add music to your library first.",
            null, true,
        )

        is LibraryDetailRoute.Collection -> collection(
            route.collection.label, library.catalog.collections[route.collection].orEmpty(), route.collection.icon,
            "No tracks here yet", "This list fills by itself as you listen.",
            route.collection.artTheme(), false,
        )

        is LibraryDetailRoute.Genre -> {
            val genre = library.genres.firstOrNull { it.key == route.key } ?: return MissingDetail(route)
            collection(genre.name, genre.tracks, Icons.Rounded.MusicNote, "", "", null, false)
        }

        LibraryDetailRoute.Stats -> StatsScreen(
            stats = library.catalog.stats,
            artistProfiles = library.artistProfiles,
            listState = listState,
            currentTrackId = currentTrackId,
            isPlaying = isPlaying,
            topInset = topInset,
            onBack = { goBack() },
            onOpenArtist = { artist -> openDetail(LibraryDetailRoute.Artist(artist.key)) },
            onOpenAlbum = { album -> openDetail(LibraryDetailRoute.Album(album.key)) },
            onAlbumHold = { album -> heldAlbum = album },
            onOpenGenre = { genre -> openDetail(LibraryDetailRoute.Genre(genre.key)) },
            onPlayTracks = onPlayTracks,
            onTrackOptions = onTrackOptions,
        )

        is LibraryDetailRoute.Album -> {
            val album = library.lookup.albumsByKey[route.key] ?: return MissingDetail(route)
            AlbumDetailView(
                album = album,
                listState = listState,
                currentTrackId = currentTrackId,
                isPlaying = isPlaying,
                topInset = topInset,
                onBack = { goBack() },
                onOpenArtist = {
                    val artist = album.tracks.firstNotNullOfOrNull { library.lookup.artistByTrackId[it.id] }
                    if (artist != null) openDetail(LibraryDetailRoute.Artist(artist.key))
                },
                onPlayTracks = onPlayTracks,
                onTrackOptions = onTrackOptions,
            )
        }

        is LibraryDetailRoute.Artist -> {
            val artist = library.lookup.artistsByKey[route.key] ?: return MissingDetail(route)
            val settings by controller.appSettings.state.collectAsStateWithLifecycle()
            ArtistDetailView(
                artist = artist,
                profile = library.artistProfiles[artist.key],
                listState = listState,
                currentTrackId = currentTrackId,
                isPlaying = isPlaying,
                topInset = topInset,
                onBack = { goBack() },
                settings = settings,
                onEnableOnlineMedia = { controller.appSettings.setOnlineMediaEnabled(true) },
                onSaveProfile = { customImageUri, bio ->
                    scope.launch {
                        controller.libraryRepository.saveArtistProfile(
                            artistKey = artist.key,
                            displayName = artist.name,
                            customImageUri = customImageUri,
                            bio = bio,
                        )
                    }
                },
                onOpenAlbum = { album -> openDetail(LibraryDetailRoute.Album(album.key)) },
                onAlbumHold = { album -> heldAlbum = album },
                onPlayTracks = onPlayTracks,
                onTrackOptions = onTrackOptions,
            )
        }

        is LibraryDetailRoute.Folder -> {
            val folder = findFolderByPath(library.folders, route.path) ?: return MissingDetail(route)
            FolderDetailView(
                folder = folder,
                allTracks = library.tracks,
                listState = listState,
                currentTrackId = currentTrackId,
                isPlaying = isPlaying,
                topInset = topInset,
                onBack = { goBack() },
                onOpenSubFolder = { sub -> openDetail(LibraryDetailRoute.Folder(sub.path)) },
                onPlayTracks = onPlayTracks,
                onTrackOptions = onTrackOptions,
            )
        }

        is LibraryDetailRoute.PlaylistDetail -> {
            // A new playlist opens before the list of playlists has caught up, so wait instead of leaving.
            val playlist = library.playlists.firstOrNull { it.id == route.playlistId } ?: return
            val playlistTracks by remember(playlist.id) {
                controller.libraryRepository.observePlaylistTracks(playlist.id)
            }.collectAsStateWithLifecycle(initialValue = emptyList())
            PlaylistDetailView(
                playlist = playlist,
                tracks = playlistTracks,
                listState = listState,
                currentTrackId = currentTrackId,
                isPlaying = isPlaying,
                topInset = topInset,
                showReorderControls = reorderPlaylistId == playlist.id,
                onBack = { goBack() },
                onOpenPlaylistMenu = { anchor -> playlistMenuTarget = playlist to anchor },
                onEditPlaylist = { editingPlaylist = playlist },
                onAddTracks = { pickTracksPlaylist = playlist },
                onMoveTrack = { track, newPos ->
                    scope.launch {
                        controller.libraryRepository.reorderPlaylistTrack(playlist.id, track.id, newPos)
                    }
                },
                onRemoveTrack = { track ->
                    scope.launch {
                        controller.libraryRepository.removeTrackFromPlaylist(playlist.id, track.id)
                    }
                },
                onPlayTracks = onPlayTracks,
                onTrackOptions = onTrackOptions,
            )
        }
    }
}

@Composable
private fun ShellState.MissingDetail(route: LibraryDetailRoute) {
    LaunchedEffect(route) { removeDetail(route) }
}

private fun findFolderByPath(nodes: List<AudioFolder>, targetPath: String): AudioFolder? {
    for (node in nodes) {
        if (node.path == targetPath) return node
        findFolderByPath(node.subFolders, targetPath)?.let { return it }
    }
    return null
}

private const val PAGE_SLIDE_MS = 280
private const val PAGE_FADE_OUT_MS = 110
