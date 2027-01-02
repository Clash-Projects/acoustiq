package com.clashprojects.acoustiq.ui.shell

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import com.clashprojects.acoustiq.forensics.AuditScanMode
import com.clashprojects.acoustiq.forensics.TrackAuditRecord
import com.clashprojects.acoustiq.library.AlbumSummary
import com.clashprojects.acoustiq.library.ArtistProfile
import com.clashprojects.acoustiq.library.ArtistSummary
import com.clashprojects.acoustiq.library.AudioFolder
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.LibraryDecade
import com.clashprojects.acoustiq.library.LibraryFormatFilter
import com.clashprojects.acoustiq.library.LibraryMediaFlags
import com.clashprojects.acoustiq.library.LibraryCatalog
import com.clashprojects.acoustiq.library.LibrarySortOption
import com.clashprojects.acoustiq.library.Playlist
import com.clashprojects.acoustiq.library.SmartCollection
import com.clashprojects.acoustiq.ui.chrome.AcoustiQTab
import com.clashprojects.acoustiq.ui.chrome.DockScrollState
import com.clashprojects.acoustiq.ui.components.CoverAndLyricsTarget
import com.clashprojects.acoustiq.ui.screens.AlbumSort
import com.clashprojects.acoustiq.ui.screens.LibrarySubTab
import com.clashprojects.acoustiq.ui.screens.SettingsPage

internal enum class InspectSubTab(val label: String) {
    TRACK("Track"),
    AUDIT("Audit"),
    DUPLICATES("Duplicates"),
}

internal sealed interface LibraryDetailRoute {
    data object LikedSongs : LibraryDetailRoute
    data object DailyMix : LibraryDetailRoute
    data object Stats : LibraryDetailRoute
    data class Collection(val collection: SmartCollection) : LibraryDetailRoute
    data class Genre(val key: String) : LibraryDetailRoute
    data class Album(val key: String) : LibraryDetailRoute
    data class Artist(val key: String) : LibraryDetailRoute
    data class Folder(val path: String) : LibraryDetailRoute
    data class PlaylistDetail(val playlistId: Long) : LibraryDetailRoute
}

/** What fills the area behind the dock. [depth] decides which way a page change slides. */
internal sealed interface ShellPage {
    val depth: Int

    data class Tab(val tab: AcoustiQTab) : ShellPage {
        override val depth get() = 0
    }

    data object Search : ShellPage {
        override val depth get() = 1
    }

    data class Detail(val route: LibraryDetailRoute, override val depth: Int) : ShellPage
}

/** Library data every page and menu of the shell reads. */
@Immutable
internal class ShellLibrary(
    val catalog: LibraryCatalog,
    val likedTracks: List<AudioTrack>,
    val folders: List<AudioFolder>,
    val playlists: List<Playlist>,
    val artistProfiles: Map<String, ArtistProfile>,
) {
    val tracks get() = catalog.tracks
    val albums get() = catalog.albums
    val artists get() = catalog.artists
    val genres get() = catalog.genres
    val lookup get() = catalog.lookup
}

/** Navigation, scroll positions, and open overlays of the app shell. */
@Stable
internal class ShellState(initialTab: AcoustiQTab = AcoustiQTab.HOME) {
    var selectedTab by mutableStateOf(initialTab)
        private set
    var librarySubTab by mutableStateOf(LibrarySubTab.TRACKS)
    var inspectSubTab by mutableStateOf(InspectSubTab.TRACK)

    /** Pages opened on top of the current tab or search, oldest first. */
    var detailStack by mutableStateOf(emptyList<LibraryDetailRoute>())
        private set
    var isSearchActive by mutableStateOf(false)
        private set
    var searchQuery by mutableStateOf("")

    var sortOption by mutableStateOf(LibrarySortOption.TITLE)
    var sortAscending by mutableStateOf(true)
    var albumSort by mutableStateOf(AlbumSort.TITLE)
    var formatFilter by mutableStateOf(LibraryFormatFilter.ALL)
    var decadeFilter by mutableStateOf<LibraryDecade?>(null)
    var mediaFlags by mutableStateOf(LibraryMediaFlags())

    val dockScrollState = DockScrollState()
    val homeListState = LazyListState()
    val searchListState = LazyListState()
    val auditListState = LazyListState()
    val duplicatesListState = LazyListState()
    val inspectScrollState = ScrollState(0)
    val libraryListStates = LibrarySubTab.entries.associateWith { LazyListState() }
    private val detailListStates = HashMap<ShellPage.Detail, LazyListState>()

    var showSettingsSheet by mutableStateOf(false)
    var settingsInitialPage by mutableStateOf<SettingsPage?>(null)
    var showCreditsDialog by mutableStateOf(false)
    var showNowPlaying by mutableStateOf(false)
    var openNowPlayingInCustomize by mutableStateOf(false)
    var showQueueSheet by mutableStateOf(false)
    var showAudioOutputSheet by mutableStateOf(false)
    var showDspSheet by mutableStateOf(false)
    var showSignalPathModal by mutableStateOf(false)
    var showDirectoryPicker by mutableStateOf(false)
    var showInspectSearchSheet by mutableStateOf(false)
    var showInspectFolderSheet by mutableStateOf(false)
    var showInspectGuideModal by mutableStateOf(false)
    var showStartAuditSheet by mutableStateOf(false)
    var showAuditModeGuide by mutableStateOf(false)
    var auditCustomFolderMode by mutableStateOf<AuditScanMode?>(null)
    var selectedAuditRecord by mutableStateOf<TrackAuditRecord?>(null)
    var auditSpectrogramRecord by mutableStateOf<TrackAuditRecord?>(null)
    var heldAuditRecord by mutableStateOf<TrackAuditRecord?>(null)
    var showDuplicatesGuide by mutableStateOf(false)
    var selectedDuplicateGroupKey by mutableStateOf<String?>(null)
    var pendingDuplicateDelete by mutableStateOf<Pair<List<AudioTrack>, String>?>(null)
    var showSortFilterSheet by mutableStateOf(false)
    var sortFilterAnchor by mutableStateOf<Rect?>(null)
    var selectedTrackForOptions by mutableStateOf<Pair<AudioTrack, Rect?>?>(null)
    var heldAlbum by mutableStateOf<AlbumSummary?>(null)
    var heldArtist by mutableStateOf<ArtistSummary?>(null)
    var heldPlaylist by mutableStateOf<Playlist?>(null)
    var playlistMenuTarget by mutableStateOf<Pair<Playlist, Rect?>?>(null)
    var reorderPlaylistId by mutableStateOf<Long?>(null)
    var playlistPendingDelete by mutableStateOf<Playlist?>(null)
    var trackPendingDelete by mutableStateOf<AudioTrack?>(null)
    var trackForPlaylistAdd by mutableStateOf<AudioTrack?>(null)
    var showCreatePlaylistDialog by mutableStateOf(false)
    var pendingTrackForNewPlaylist by mutableStateOf<AudioTrack?>(null)
    var editingPlaylist by mutableStateOf<Playlist?>(null)
    var pickTracksPlaylist by mutableStateOf<Playlist?>(null)
    var coverAndLyricsTarget by mutableStateOf<CoverAndLyricsTarget?>(null)
    var editInfoTarget by mutableStateOf<AudioTrack?>(null)
    var showLibraryGapsSheet by mutableStateOf(false)
    var browsingNetworkShareId by mutableStateOf<String?>(null)
    var settingsToast by mutableStateOf<String?>(null)

    val page: ShellPage
        get() {
            val route = detailStack.lastOrNull()
            return when {
                route != null -> ShellPage.Detail(route, depth = 1 + detailStack.size)
                isSearchActive -> ShellPage.Search
                else -> ShellPage.Tab(selectedTab)
            }
        }

    /** True where a page draws its own bar at the top, so the shared edge blur has to stay away. */
    val pageOwnsTopBar: Boolean
        get() = when (val current = page) {
            is ShellPage.Detail, ShellPage.Search -> true
            is ShellPage.Tab -> current.tab == AcoustiQTab.LIBRARY
        }

    val canGoBack: Boolean get() = detailStack.isNotEmpty() || isSearchActive

    fun listStateFor(page: ShellPage.Detail): LazyListState = detailListStates.getOrPut(page) { LazyListState() }

    /** List whose scroll offset drives the top edge treatment, or null on the plain scrolling Inspect page. */
    fun activeListState(): LazyListState? = when (val current = page) {
        is ShellPage.Detail -> listStateFor(current)
        ShellPage.Search -> searchListState
        is ShellPage.Tab -> when (current.tab) {
            AcoustiQTab.HOME -> homeListState
            AcoustiQTab.LIBRARY -> libraryListStates.getValue(librarySubTab)
            AcoustiQTab.INSPECT -> when (inspectSubTab) {
                InspectSubTab.TRACK -> null
                InspectSubTab.AUDIT -> auditListState
                InspectSubTab.DUPLICATES -> duplicatesListState
            }
        }
    }

    fun openDetail(route: LibraryDetailRoute) {
        if (detailStack.lastOrNull() == route) return
        browsingNetworkShareId = null
        showSettingsSheet = false
        settingsInitialPage = null
        detailStack = detailStack + route
        dockScrollState.expand()
    }

    /** Drops a page whose album, folder, or playlist no longer exists. */
    fun removeDetail(route: LibraryDetailRoute) {
        detailStack = detailStack.filterNot { it == route }
        forgetClosedScrollPositions()
    }

    fun goBack() {
        if (detailStack.isNotEmpty()) {
            detailStack = detailStack.dropLast(1)
            reorderPlaylistId = null
            forgetClosedScrollPositions()
        } else {
            closeSearch()
        }
        dockScrollState.expand()
    }

    fun selectTab(tab: AcoustiQTab) {
        closeSearch()
        closeDetails()
        selectedTab = tab
        dockScrollState.expand()
    }

    fun toggleSearch() {
        val reopenResults = isSearchActive && detailStack.isNotEmpty()
        closeDetails()
        when {
            reopenResults -> Unit
            isSearchActive -> closeSearch()
            else -> isSearchActive = true
        }
        dockScrollState.expand()
    }

    fun openInspectTrack() {
        showNowPlaying = false
        browsingNetworkShareId = null
        showSettingsSheet = false
        settingsInitialPage = null
        inspectSubTab = InspectSubTab.TRACK
        selectTab(AcoustiQTab.INSPECT)
    }

    private fun closeSearch() {
        isSearchActive = false
        searchQuery = ""
    }

    private fun closeDetails() {
        detailStack = emptyList()
        reorderPlaylistId = null
        forgetClosedScrollPositions()
    }

    private fun forgetClosedScrollPositions() {
        val open = detailStack.mapIndexed { i, route -> ShellPage.Detail(route, depth = 2 + i) }.toSet()
        detailListStates.keys.retainAll(open)
    }
}
