package com.clashprojects.acoustiq.ui.shell

import android.os.Build
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clashprojects.acoustiq.dsp.CrossfeedMode
import com.clashprojects.acoustiq.dsp.DspRouteKey
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.LibraryMediaStatus
import com.clashprojects.acoustiq.library.LibraryOrganizer
import com.clashprojects.acoustiq.library.Playlist
import com.clashprojects.acoustiq.online.MediaOverrideStore
import com.clashprojects.acoustiq.online.OnlineMediaCoordinator
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.ui.screens.NetworkBrowserSheet
import com.clashprojects.acoustiq.ui.screens.NetworkSharesSection
import com.clashprojects.acoustiq.ui.chrome.AcoustiQBottomChrome
import com.clashprojects.acoustiq.ui.chrome.AcoustiQChromeCircleButton
import com.clashprojects.acoustiq.ui.chrome.AcoustiQTab
import com.clashprojects.acoustiq.ui.chrome.BottomChromeMetrics
import com.clashprojects.acoustiq.ui.chrome.LocalAppBackdrop
import com.clashprojects.acoustiq.ui.chrome.LocalBottomChromeInset
import com.clashprojects.acoustiq.ui.chrome.LocalGlassMode
import com.clashprojects.acoustiq.ui.chrome.LocalGlassPerformanceMode
import com.clashprojects.acoustiq.ui.chrome.ProgressiveEdgeScrim
import com.clashprojects.acoustiq.ui.chrome.computeBottomChromeInsetDp
import com.clashprojects.acoustiq.ui.chrome.isLiquidGlassSupported
import com.clashprojects.acoustiq.ui.components.AnimatedOverlayPresence
import com.clashprojects.acoustiq.ui.components.AudioOutputSheet
import com.clashprojects.acoustiq.ui.components.CoverAndLyricsSheet
import com.clashprojects.acoustiq.ui.components.CoverAndLyricsTarget
import com.clashprojects.acoustiq.ui.components.DirectoryPickerSheet
import com.clashprojects.acoustiq.ui.components.LibraryGapsSheet
import com.clashprojects.acoustiq.ui.components.ProvideOverArtPolarity
import com.clashprojects.acoustiq.ui.components.QueueSheet
import com.clashprojects.acoustiq.ui.components.SignalPathDialog
import com.clashprojects.acoustiq.ui.screens.CreditsOverlay
import com.clashprojects.acoustiq.ui.screens.LibrarySubTab
import com.clashprojects.acoustiq.ui.screens.DspSettingsPage
import com.clashprojects.acoustiq.ui.screens.NowPlayingScreen
import com.clashprojects.acoustiq.ui.screens.SettingsPage
import com.clashprojects.acoustiq.ui.screens.SettingsScreen
import com.clashprojects.acoustiq.ui.screens.UpdateAvailableOverlay
import com.clashprojects.acoustiq.ui.theme.AccentPreset
import com.clashprojects.acoustiq.ui.theme.AppFontOption
import com.clashprojects.acoustiq.ui.theme.AppearanceState
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.LocalAlbumGridColumns
import com.clashprojects.acoustiq.ui.theme.LocalOnSelectAlbumGridColumns
import com.clashprojects.acoustiq.ui.theme.PlayerBackgroundMode
import com.clashprojects.acoustiq.ui.theme.ThemeMode
import com.clashprojects.acoustiq.updater.UpdateStatus
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun AcoustiQAppShell(
    controller: PlaybackController,
    appearance: AppearanceState,
    hasAudioPermission: Boolean,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectAccent: (AccentPreset) -> Unit,
    onSelectGlassMode: (GlassMode) -> Unit,
    onSelectAppFont: (AppFontOption) -> Unit = {},
    onToggleProgressiveBlur: (Boolean) -> Unit,
    onToggleAutoFoldDock: (Boolean) -> Unit,
    onToggleDynamicTint: (Boolean) -> Unit,
    onSelectPlayerBackgroundMode: (PlayerBackgroundMode) -> Unit = {},
    onChangeLyricsFontScale: (Float) -> Unit = {},
    onChangeLyricsCentered: (Boolean) -> Unit = {},
    onChangeLyricsStyle: (String) -> Unit = {},
    onRequestBluetoothPermission: () -> Unit = {},
    onScanOrGrantAudio: () -> Unit,
    onOpenSystemFiles: () -> Unit = {},
    onOpenInspectSystemFiles: () -> Unit = {},
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
) {
    val initialTab = remember {
        val raw = controller.appSettings.state.value.startupTab
        AcoustiQTab.entries.firstOrNull { it.name == raw } ?: AcoustiQTab.HOME
    }
    with(remember { ShellState(initialTab = initialTab) }) {
        val colors = LocalAcoustiQColors.current
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val appSettings by controller.appSettings.state.collectAsStateWithLifecycle()
        val updateStatus by controller.updateRepository.status.collectAsStateWithLifecycle()
        val bannerDismissedTag by controller.updateRepository.bannerDismissedForTag.collectAsStateWithLifecycle()
        val signalPathForSettings by controller.signalPath.collectAsStateWithLifecycle()
        val dspState by controller.dspState.collectAsStateWithLifecycle()
        val activeOutputState by controller.activeOutput.collectAsStateWithLifecycle()
        val activeDspRoute = remember(activeOutputState.route, signalPathForSettings.route) {
            val route = if (activeOutputState.usbDevice != null) activeOutputState.route else signalPathForSettings.route
            DspRouteKey.fromOutputRoute(route)
        }
        val isUsbConnectedNow = activeOutputState.usbDevice != null
        val hasUpdateDot = updateStatus is UpdateStatus.Available || updateStatus is UpdateStatus.Ready

        LaunchedEffect(Unit) {
            controller.updateRepository.checkOnceOnLaunch(
                channel = appSettings.updateChannel,
                skippedVersion = appSettings.skippedUpdateTag,
            )
        }
        val allTracks by controller.libraryRepository.tracks.collectAsStateWithLifecycle(initialValue = emptyList())
        val catalog by controller.catalog.collectAsStateWithLifecycle()
        val tracks = catalog.tracks
        val likedTracks by controller.libraryRepository.likedTracks.collectAsStateWithLifecycle(initialValue = emptyList())
        val artistProfiles by controller.libraryRepository.artistProfiles.collectAsStateWithLifecycle(initialValue = emptyMap())
        val scanState by controller.libraryRepository.scanState.collectAsStateWithLifecycle()
        val folders by controller.libraryRepository.folderTree.collectAsStateWithLifecycle(initialValue = emptyList())
        val playlists by controller.libraryRepository.playlists.collectAsStateWithLifecycle(initialValue = emptyList())
        val networkSharesList by controller.networkShares.shares.collectAsStateWithLifecycle()
        val currentTrack by controller.currentTrack.collectAsStateWithLifecycle()
        val isPlaying by remember(controller) {
            controller.snapshot.map { it.isPlaying }.distinctUntilChanged()
        }.collectAsStateWithLifecycle(initialValue = false)

        val m3uPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val content = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull()
                if (content.isNullOrBlank()) {
                    Toast.makeText(context, "Could not read playlist file", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val displayName = runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Imported Playlist"
                val playlistName = displayName.substringBeforeLast('.').ifBlank { "Imported Playlist" }
                val (plId, matchedCount) = controller.libraryRepository.importM3uContent(
                    content = content,
                    baseDir = null,
                    playlistName = playlistName,
                )
                if (plId > 0L && matchedCount > 0) {
                    Toast.makeText(context, "Imported $matchedCount tracks", Toast.LENGTH_SHORT).show()
                    openDetail(LibraryDetailRoute.PlaylistDetail(plId))
                } else {
                    Toast.makeText(context, "No matching library tracks found in playlist", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val library = remember(catalog, likedTracks, folders, playlists, artistProfiles) {
            ShellLibrary(catalog, likedTracks, folders, playlists, artistProfiles)
        }

        val coverRevs by MediaOverrideStore.coverRevisions.collectAsStateWithLifecycle()
        val lyricsRevs by MediaOverrideStore.lyricsRevisions.collectAsStateWithLifecycle()
        LaunchedEffect(tracks, coverRevs, lyricsRevs) {
            mediaFlags = LibraryMediaStatus.scan(context, tracks)
        }
        val libraryGaps = remember(tracks, mediaFlags) {
            LibraryOrganizer.computeGaps(
                tracks = tracks,
                hasCover = mediaFlags::hasCover,
                hasLyrics = mediaFlags::hasLyrics,
            )
        }
        val batchCoverState by OnlineMediaCoordinator.batchCoverState.collectAsStateWithLifecycle()

        val rawScrollBlurFraction by remember {
            derivedStateOf {
                activeListState()?.let(::listScrollBlurFraction)
                    ?: (inspectScrollState.value / 48f).coerceIn(0f, 1f)
            }
        }
        val topBlurFraction by animateFloatAsState(
            targetValue = if (pageOwnsTopBar) 0f else rawScrollBlurFraction,
            label = "topEdgeBlurFraction",
        )
        val settingsHeaderVisible = !canGoBack && rawScrollBlurFraction < 0.25f
        val settingsReveal by animateFloatAsState(
            targetValue = if (settingsHeaderVisible) 1f else 0f,
            label = "settingsHeaderReveal",
        )

        val glassActive = appearance.isLiquidGlass && isLiquidGlassSupported()
        val backdrop = rememberLayerBackdrop()
        val playerBackdrop = rememberLayerBackdrop()
        val settingsBackdrop = rememberLayerBackdrop()
        val networkBrowserBackdrop = rememberLayerBackdrop()

        val navBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val statusTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val bottomInsetDp = computeBottomChromeInsetDp(
            navBarBottomDp = navBottomDp.value,
            hasMiniPlayer = currentTrack != null,
        ).dp

        BackHandler(enabled = canGoBack) { goBack() }

        CompositionLocalProvider(
            LocalBottomChromeInset provides bottomInsetDp,
            LocalAppBackdrop provides when {
                !glassActive -> null
                showNowPlaying && currentTrack != null -> playerBackdrop
                showSettingsSheet -> settingsBackdrop
                else -> backdrop
            },
            LocalGlassMode provides appearance.glassMode,
            LocalGlassPerformanceMode provides appearance.betterGlassPerformance,
            LocalAlbumGridColumns provides appSettings.albumGridColumns,
            LocalOnSelectAlbumGridColumns provides { controller.appSettings.setAlbumGridColumns(it) },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.canvas),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (glassActive) Modifier.layerBackdrop(backdrop) else Modifier)
                        .background(colors.canvas)
                        .nestedScroll(dockScrollState.nestedScrollConnection),
                ) {
                    ShellContent(
                        controller = controller,
                        library = library,
                        currentTrack = currentTrack,
                        isPlaying = isPlaying,
                        hasAudioPermission = hasAudioPermission,
                        topInset = statusTopDp,
                        actions = ShellActions(
                            onScanOrGrantAudio = onScanOrGrantAudio,
                            onOpenSystemFiles = onOpenSystemFiles,
                            onOpenInspectSystemFiles = onOpenInspectSystemFiles,
                            onImportM3u = { m3uPickerLauncher.launch(M3U_MIME_TYPES) },
                            onPlayTracks = onPlayTracks,
                            networkShares = networkSharesList,
                            onOpenNetworkShare = { share -> browsingNetworkShareId = share.id },
                        ),
                    )
                }

                ProgressiveEdgeScrim(
                    enabled = appearance.progressiveBlurEnabled,
                    isTop = true,
                    height = statusTopDp + 58.dp,
                    glassMode = appearance.glassMode,
                    topBlurFraction = topBlurFraction,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
                ProgressiveEdgeScrim(
                    enabled = appearance.progressiveBlurEnabled,
                    isTop = false,
                    height = bottomInsetDp * 1.15f,
                    glassMode = appearance.glassMode,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )

                if (settingsReveal > 0.02f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(top = 10.dp, end = 18.dp)
                            .graphicsLayer {
                                alpha = settingsReveal
                                translationY = -(1f - settingsReveal) * 14.dp.toPx()
                            },
                    ) {
                        AcoustiQChromeCircleButton(
                            onClick = { showSettingsSheet = true },
                            glassMode = appearance.glassMode,
                            size = 44.dp,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Settings",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        if (hasUpdateDot) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 6.dp, end = 6.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(colors.genuineEmerald),
                            )
                        }
                    }
                }

                AcoustiQBottomChrome(
                    controller = controller,
                    selectedTab = selectedTab,
                    isSearchActive = isSearchActive,
                    hasActiveTrack = currentTrack != null,
                    autoFoldDock = appearance.autoFoldDock,
                    scrollState = dockScrollState,
                    glassMode = appearance.glassMode,
                    onSelectTab = { tab ->
                        val scrollToTop = tab == selectedTab && !canGoBack
                        selectTab(tab)
                        if (scrollToTop) scope.launch { activeListState()?.animateScrollToItem(0) }
                    },
                    onToggleSearch = { toggleSearch() },
                    onOpenNowPlaying = { showNowPlaying = true },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            start = BottomChromeMetrics.HORIZONTAL_MARGIN,
                            end = BottomChromeMetrics.HORIZONTAL_MARGIN,
                            bottom = navBottomDp + BottomChromeMetrics.CHROME_GAP,
                        ),
                )
            }

            AnimatedOverlayPresence(visible = showSettingsSheet) {
                val verInfo = remember { controller.updateRepository.currentVersionInfo }
                val rateKhz = if (signalPathForSettings.outputRateHz > 0) {
                    "${signalPathForSettings.outputRateHz / 1000}k"
                } else {
                    "48k"
                }
                val depthLabel = if (signalPathForSettings.outputBitDepth > 0) {
                    "${signalPathForSettings.outputBitDepth}/"
                } else {
                    ""
                }
                val rawDriver = signalPathForSettings.driverLabel.trim()
                val cleanDriver = if (rawDriver.isBlank() || rawDriver == "-" || rawDriver == "\u2014") {
                    "AAudio"
                } else {
                    rawDriver
                }
                val routeLabel = "$cleanDriver · $depthLabel$rateKhz"
                // Capture Settings as its own backdrop so frosted popups blur Settings instead of Home.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (glassActive) Modifier.layerBackdrop(settingsBackdrop) else Modifier),
                ) {
                    SettingsScreen(
                        appearance = appearance,
                        appSettings = appSettings,
                        dspState = dspState,
                        activeDspRoute = activeDspRoute,
                        isUsbConnected = isUsbConnectedNow,
                        tracks = allTracks,
                        folders = folders,
                        activeRouteLabel = routeLabel,
                        signalPath = signalPathForSettings,
                        currentVersionName = verInfo.versionName,
                        currentVersionCode = verInfo.versionCode,
                        updateStatus = updateStatus,
                        canInstallUpdates = controller.updateRepository.canRequestPackageInstalls(),
                        onSelectThemeMode = onSelectThemeMode,
                        onSelectAccent = onSelectAccent,
                        onSelectGlassMode = onSelectGlassMode,
                        onSelectAppFont = onSelectAppFont,
                        onToggleProgressiveBlur = onToggleProgressiveBlur,
                        onToggleAutoFoldDock = onToggleAutoFoldDock,
                        onToggleDynamicTint = onToggleDynamicTint,
                        onSelectPlayerBackgroundMode = onSelectPlayerBackgroundMode,
                        onCustomizeNowPlaying = {
                            if (currentTrack != null) {
                                showSettingsSheet = false
                                settingsInitialPage = null
                                openNowPlayingInCustomize = true
                                showNowPlaying = true
                            } else {
                                settingsToast = "Play a song first to customize the player"
                            }
                        },
                        onToggleAutoWatch = { controller.appSettings.setAutoWatchFolders(it) },
                        onToggleExcludedFolder = { controller.appSettings.toggleExcludedFolder(it) },
                        onClearExcludedFolders = { controller.appSettings.clearExcludedFolders() },
                        onSelectStartupTab = { controller.appSettings.setStartupTab(it) },
                        onSelectAlbumGridColumns = { controller.appSettings.setAlbumGridColumns(it) },
                        onToggleKeepPlaying = { controller.appSettings.setKeepPlayingWhenClosed(it) },
                        onToggleRestoreQueue = { controller.appSettings.setRestoreQueueOnOpen(it) },
                        onTogglePauseUnplugged = { controller.appSettings.setPauseWhenUnplugged(it) },
                        onToggleUsbDirect = { controller.appSettings.setUsbDirectEnabled(it) },
                        onToggleHardwareVolume = { controller.appSettings.setHardwareVolumeKeysEnabled(it) },
                        onToggleOnlineMedia = { enabled ->
                            controller.appSettings.setOnlineMediaEnabled(enabled)
                            settingsToast = if (enabled) "Online lookup enabled" else "Back in offline mode"
                        },
                        onToggleAutoFetchCovers = { controller.appSettings.setAutoFetchCovers(it) },
                        onToggleAutoFetchLyrics = { controller.appSettings.setAutoFetchLyrics(it) },
                        onToggleOnlineWifiOnly = { controller.appSettings.setOnlineWifiOnly(it) },
                        onSetPreferOnlineLyrics = { controller.appSettings.setPreferOnlineLyrics(it) },
                        onToggleExpFillMissingInfo = { controller.appSettings.setExpFillMissingInfo(it) },
                        onToggleExpOfferHiResCovers = { controller.appSettings.setExpOfferHiResCovers(it) },
                        onToggleExpFetchArtistProfiles = { controller.appSettings.setExpFetchArtistProfiles(it) },
                        onToggleExpFilenameGuesser = { controller.appSettings.setExpFilenameTagGuesser(it) },
                        onUpdateDspProfile = { route, cfg, presetName ->
                            controller.dspPreferences.updateProfile(route, cfg, presetName)
                        },
                        onSetReplayGainMode = { controller.dspPreferences.setReplayGainMode(it) },
                        onSetReplayGainPreampDb = { controller.dspPreferences.setReplayGainPreampDb(it) },
                        onSetAllowDspOnBitPerfect = { controller.dspPreferences.setAllowDspOnBitPerfect(it) },
                        onSaveCustomPreset = { controller.dspPreferences.saveCustomPreset(it) },
                        onDspMessage = { msg -> settingsToast = msg },
                        onAddFolder = { showDirectoryPicker = true },
                        onRescanLibrary = {
                            onScanOrGrantAudio()
                            settingsToast = "Rescanning library"
                        },
                        libraryGaps = libraryGaps,
                        onOpenLibraryGaps = { showLibraryGapsSheet = true },
                        networkSharesSection = {
                            NetworkSharesSection(
                                shares = networkSharesList,
                                manager = controller.networkShares,
                                onBrowseShare = { share -> browsingNetworkShareId = share.id },
                                onMessage = { msg -> settingsToast = msg },
                            )
                        },
                        onOpenSignalPath = { showSignalPathModal = true },
                        onSelectUpdateChannel = { ch ->
                            controller.appSettings.setUpdateChannel(ch)
                            controller.updateRepository.checkForUpdates(ch, appSettings.skippedUpdateTag, silent = false)
                        },
                        onCheckUpdates = {
                            controller.updateRepository.checkForUpdates(
                                channel = appSettings.updateChannel,
                                skippedVersion = null,
                                silent = false,
                            )
                        },
                        onDownloadUpdate = { release -> controller.updateRepository.downloadUpdate(release) },
                        onCancelDownload = { release -> controller.updateRepository.cancelDownload(release) },
                        onInstallUpdate = { path, release -> controller.updateRepository.installDownloaded(path, release) },
                        onSkipUpdate = { release ->
                            controller.appSettings.setSkippedUpdateTag(release.tag)
                            controller.updateRepository.markSkipped()
                        },
                        onOpenReleasePage = { url -> controller.updateRepository.openReleasePage(url) },
                        onOpenInstallPermission = { controller.updateRepository.openUnknownSourcesSettings() },
                        onOpenCredits = { showCreditsDialog = true },
                        diagnosticsHeader = buildString {
                            val sp = signalPathForSettings
                            appendLine("AcoustiQ v${verInfo.versionName} (${verInfo.versionCode})")
                            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                            appendLine("Output: $routeLabel")
                            appendLine("Signal: ${sp.verdict.name} · ${sp.driverLabel} (${sp.outputRateHz}Hz/${sp.outputBitDepth}b, hwVol=${sp.hardwareVolumeActive})")
                            appendLine("Tracks: ${tracks.size} (${tracks.count { it.format.isLossless }} lossless)")
                        },
                        onDismiss = {
                            showSettingsSheet = false
                            settingsInitialPage = null
                        },
                        initialPage = settingsInitialPage,
                    )
                }
            }

            AnimatedOverlayPresence(visible = showCreditsDialog) {
                CreditsOverlay(onDismiss = { showCreditsDialog = false })
            }

            val pendingUpdateRelease = (updateStatus as? UpdateStatus.Available)?.release
            val showUpdatePrompt = pendingUpdateRelease != null &&
                bannerDismissedTag != pendingUpdateRelease.tag &&
                !showSettingsSheet &&
                !showCreditsDialog &&
                !showSignalPathModal &&
                !showDirectoryPicker &&
                !showAudioOutputSheet
            var lastPromptRelease by remember { mutableStateOf(pendingUpdateRelease) }
            if (pendingUpdateRelease != null) lastPromptRelease = pendingUpdateRelease
            AnimatedOverlayPresence(visible = showUpdatePrompt) {
                val release = lastPromptRelease ?: return@AnimatedOverlayPresence
                val verInfo = remember { controller.updateRepository.currentVersionInfo }
                UpdateAvailableOverlay(
                    release = release,
                    currentVersionName = verInfo.versionName,
                    onDownload = {
                        controller.updateRepository.dismissBanner(release.tag)
                        controller.updateRepository.downloadUpdate(release)
                        settingsInitialPage = SettingsPage.UPDATES
                        showSettingsSheet = true
                    },
                    onLater = {
                        controller.updateRepository.dismissBanner(release.tag)
                    },
                    onSkip = {
                        controller.appSettings.setSkippedUpdateTag(release.tag)
                        controller.updateRepository.dismissBanner(release.tag)
                        controller.updateRepository.markSkipped()
                    },
                )
            }

            val overNowPlaying = showNowPlaying && currentTrack != null

            // Keep NetworkBrowserSheet above Settings and NowPlayingScreen above both so
            // opening Now Playing from the browser keeps the user's folder stack intact.
            com.clashprojects.acoustiq.ui.components.AnimatedNullableOverlay(
                value = networkSharesList.firstOrNull { it.id == browsingNetworkShareId },
            ) { share ->
                NetworkBrowserSheet(
                    share = share,
                    controller = controller,
                    browserBackdrop = if (glassActive) networkBrowserBackdrop else null,
                    currentTrackPath = currentTrack?.filePath,
                    isPlaying = isPlaying,
                    allowOnlineCovers = appSettings.onlineMediaEnabled && appSettings.autoFetchCovers,
                    wifiOnlyCovers = appSettings.onlineWifiOnly,
                    onPlayEntry = { entry, onProgress ->
                        controller.playNetworkTrack(share, entry, onProgress).map { }
                    },
                    onQueueEntry = { entry, playNext, onProgress ->
                        controller.enqueueNetworkTrack(share, entry, playNext, onProgress).map { track ->
                            settingsToast = if (playNext) "Playing next: ${track.title}" else "Added to queue: ${track.title}"
                        }
                    },
                    onSaveEntry = { entry, onProgress ->
                        controller.saveNetworkTrackOffline(share, entry, onProgress = onProgress).map { res ->
                            settingsToast = when (res) {
                                is com.clashprojects.acoustiq.network.OfflineSaver.SaveResult.Saved ->
                                    "Saved to ${res.location}"
                                is com.clashprojects.acoustiq.network.OfflineSaver.SaveResult.AlreadySaved ->
                                    "Already saved in ${res.location}"
                            }
                        }
                    },
                    onInspectEntry = { entry, onProgress ->
                        controller.cacheNetworkTrackForInspect(share, entry, onProgress).map { track ->
                            controller.inspectRepository.inspectTrack(track)
                            browsingNetworkShareId = null
                            showSettingsSheet = false
                            settingsInitialPage = null
                            openInspectTrack()
                        }
                    },
                    onOpenNowPlaying = {
                        showNowPlaying = true
                    },
                    onMessage = { msg -> settingsToast = msg },
                    onDismiss = { browsingNetworkShareId = null },
                )
            }

            if (showNowPlaying && currentTrack != null) {
                NowPlayingScreen(
                    controller = controller,
                    appearance = appearance,
                    playerBackdrop = if (glassActive) playerBackdrop else null,
                    startInCustomize = openNowPlayingInCustomize,
                    onCustomizeEntered = { openNowPlayingInCustomize = false },
                    onChangeLyricsFontScale = onChangeLyricsFontScale,
                    onChangeLyricsCentered = onChangeLyricsCentered,
                    onChangeLyricsStyle = onChangeLyricsStyle,
                    onOpenSignalPath = { showSignalPathModal = true },
                    onOpenAudioOutput = {
                        onRequestBluetoothPermission()
                        controller.refreshAudioOutputs()
                        showAudioOutputSheet = true
                    },
                    onOpenQueueSheet = { showQueueSheet = true },
                    onOpenTrackOptions = { track, anchor -> selectedTrackForOptions = track to anchor },
                    onOpenCoverAndLyrics = { track -> coverAndLyricsTarget = CoverAndLyricsTarget(track) },
                    onEditInfo = { track -> editInfoTarget = track },
                    onSearchLyricsOnline = { track ->
                        coverAndLyricsTarget = CoverAndLyricsTarget(track, autoSearchLyrics = true)
                    },
                    onlineMediaEnabled = appSettings.onlineMediaEnabled,
                    onEnableOnlineMedia = {
                        controller.appSettings.setOnlineMediaEnabled(true)
                        settingsToast = "Online lookup enabled"
                    },
                    onOpenAlbum = { track ->
                        library.lookup.albumByTrackId[track.id]?.let { album ->
                            showNowPlaying = false
                            browsingNetworkShareId = null
                            showSettingsSheet = false
                            openDetail(LibraryDetailRoute.Album(album.key))
                        }
                    },
                    onOpenArtist = { track ->
                        library.lookup.artistByTrackId[track.id]?.let { artist ->
                            showNowPlaying = false
                            browsingNetworkShareId = null
                            showSettingsSheet = false
                            openDetail(LibraryDetailRoute.Artist(artist.key))
                        }
                    },
                    onClose = { showNowPlaying = false },
                )
            }

            ProvideOverArtPolarity(
                overNowPlaying = overNowPlaying,
                accentPreset = appearance.accentPreset,
            ) {
                AnimatedOverlayPresence(visible = showAudioOutputSheet) {
                    val availableOutputs by controller.availableOutputs.collectAsStateWithLifecycle()
                    val signalPath by controller.signalPath.collectAsStateWithLifecycle()
                    val activeProfile = dspState.profileFor(activeDspRoute)
                    val isUsbProtected = activeDspRoute == DspRouteKey.USB_DAC && !dspState.allowDspOnBitPerfect
                    AudioOutputSheet(
                        availableOutputs = availableOutputs,
                        signalPath = signalPath,
                        isEqActive = !isUsbProtected && activeProfile.eqEnabled,
                        isCrossfeedActive = !isUsbProtected && activeProfile.crossfeed != CrossfeedMode.OFF,
                        onRefreshOutputs = {
                            onRequestBluetoothPermission()
                            controller.refreshAudioOutputs()
                        },
                        onOpenEqualizer = {
                            showAudioOutputSheet = false
                            showDspSheet = true
                        },
                        onToggleCrossfeed = {
                            if (isUsbProtected) {
                                showAudioOutputSheet = false
                                showDspSheet = true
                            } else {
                                val next = if (activeProfile.crossfeed == CrossfeedMode.OFF) {
                                    CrossfeedMode.BS2B
                                } else {
                                    CrossfeedMode.OFF
                                }
                                controller.dspPreferences.updateProfile(
                                    activeDspRoute,
                                    activeProfile.copy(crossfeed = next),
                                    dspState.presetNameFor(activeDspRoute),
                                )
                            }
                        },
                        onOpenSignalPath = {
                            showAudioOutputSheet = false
                            showSignalPathModal = true
                        },
                        onDismiss = { showAudioOutputSheet = false },
                    )
                }

                AnimatedOverlayPresence(visible = showDspSheet) {
                    DspSettingsPage(
                        dspState = dspState,
                        activeRoute = activeDspRoute,
                        isUsbConnected = isUsbConnectedNow,
                        showBack = false,
                        onBack = { showDspSheet = false },
                        onUpdateProfile = { route, cfg, presetName ->
                            controller.dspPreferences.updateProfile(route, cfg, presetName)
                        },
                        onSetReplayGainMode = { controller.dspPreferences.setReplayGainMode(it) },
                        onSetReplayGainPreampDb = { controller.dspPreferences.setReplayGainPreampDb(it) },
                        onSetAllowDspOnBitPerfect = { controller.dspPreferences.setAllowDspOnBitPerfect(it) },
                        onSaveCustomPreset = { controller.dspPreferences.saveCustomPreset(it) },
                        onShowMessage = { msg -> settingsToast = msg },
                        asSheet = true,
                    )
                }

                AnimatedOverlayPresence(visible = showSignalPathModal) {
                    val snapshot by controller.snapshot.collectAsStateWithLifecycle()
                    val signalPath by controller.signalPath.collectAsStateWithLifecycle()
                    val xRayMetrics by controller.xRayMetrics.collectAsStateWithLifecycle()
                    SignalPathDialog(
                        signalPath = signalPath,
                        isPlaying = snapshot.isPlaying,
                        xRayMetrics = xRayMetrics,
                        onInspectTrack = if (showSettingsSheet && !showNowPlaying) null else {
                            {
                                currentTrack?.let { controller.inspectRepository.inspectTrack(it) }
                                showSignalPathModal = false
                                openInspectTrack()
                            }
                        },
                        onDismiss = { showSignalPathModal = false },
                    )
                }

                AnimatedOverlayPresence(visible = showQueueSheet) {
                    val queueState by controller.queueState.collectAsStateWithLifecycle()
                    QueueSheet(
                        queueState = queueState,
                        onJumpToIndex = { controller.jumpToQueueIndex(it) },
                        onMoveItem = { from, to -> controller.moveQueueTrack(from, to) },
                        onRemoveItem = { controller.removeQueueTrackAt(it) },
                        onToggleShuffle = { controller.toggleShuffle() },
                        onCycleRepeat = { controller.cycleRepeatMode() },
                        onDismiss = { showQueueSheet = false },
                    )
                }
            }

            AnimatedOverlayPresence(visible = showDirectoryPicker) {
                DirectoryPickerSheet(
                    scanState = scanState,
                    onRescanFolder = onScanOrGrantAudio,
                    onImportM3u = { m3uFile ->
                        scope.launch {
                            val (plId, matchedCount) = controller.libraryRepository.importM3uFile(m3uFile)
                            if (plId > 0L && matchedCount > 0) {
                                Toast.makeText(context, "Imported $matchedCount tracks", Toast.LENGTH_SHORT).show()
                                openDetail(LibraryDetailRoute.PlaylistDetail(plId))
                            } else {
                                Toast.makeText(context, "No matching library tracks found in playlist", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onOpenSystemFiles = onOpenSystemFiles,
                    onDismiss = { showDirectoryPicker = false },
                )
            }

            LibraryOverlays(
                controller = controller,
                library = library,
                currentTrack = currentTrack,
                overNowPlaying = overNowPlaying,
                accentPreset = appearance.accentPreset,
                onPlayTracks = onPlayTracks,
            )

            com.clashprojects.acoustiq.ui.components.AnimatedNullableOverlay(value = coverAndLyricsTarget) { target ->
                CoverAndLyricsSheet(
                    target = target,
                    settings = appSettings,
                    onEnableOnlineMedia = {
                        controller.appSettings.setOnlineMediaEnabled(true)
                        settingsToast = "Online lookup enabled"
                    },
                    onOpenExperimentalSettings = {
                        coverAndLyricsTarget = null
                        settingsInitialPage = SettingsPage.EXPERIMENTAL
                        showSettingsSheet = true
                    },
                    onMessage = { settingsToast = it },
                    onDismiss = { coverAndLyricsTarget = null },
                )
            }
            com.clashprojects.acoustiq.ui.components.AnimatedNullableOverlay(value = editInfoTarget) { target ->
                var hasOverride by remember(target.id) { mutableStateOf(false) }
                LaunchedEffect(target.id) {
                    hasOverride = controller.libraryRepository.hasTagOverride(target.id)
                }
                com.clashprojects.acoustiq.ui.components.EditTrackInfoDialog(
                    track = target,
                    hasOverride = hasOverride,
                    onSave = { input ->
                        editInfoTarget = null
                        scope.launch {
                            controller.libraryRepository.saveManualTagOverrides(
                                trackId = target.id,
                                title = input.title,
                                artist = input.artist,
                                album = input.album,
                                albumArtist = input.albumArtist,
                                genre = input.genre,
                                year = input.year,
                                trackNumber = input.trackNumber,
                            )
                            settingsToast = "Song info saved"
                        }
                    },
                    onResetToFileInfo = {
                        editInfoTarget = null
                        scope.launch {
                            controller.libraryRepository.clearTagOverrides(target.id)
                            settingsToast = "Reset to file info"
                        }
                    },
                    onDismiss = { editInfoTarget = null },
                )
            }
            AnimatedOverlayPresence(visible = showLibraryGapsSheet) {
                LibraryGapsSheet(
                    gaps = libraryGaps,
                    onlineMediaEnabled = appSettings.onlineMediaEnabled,
                    batchCoverState = batchCoverState,
                    onJumpToFilter = { filter ->
                        showLibraryGapsSheet = false
                        showSettingsSheet = false
                        settingsInitialPage = null
                        formatFilter = filter
                        decadeFilter = null
                        librarySubTab = LibrarySubTab.TRACKS
                        selectTab(AcoustiQTab.LIBRARY)
                    },
                    onFetchMissingCovers = {
                        OnlineMediaCoordinator.startBatchFetchMissingCovers(context, tracks, appSettings)
                    },
                    onDismiss = { showLibraryGapsSheet = false },
                )
            }
            InspectOverlays(
                controller = controller,
                tracks = tracks,
                onOpenSystemFiles = onOpenInspectSystemFiles,
                onPlayTracks = onPlayTracks,
            )

            val inspectToast by controller.inspectRepository.actionMessage.collectAsStateWithLifecycle()
            val auditToast by controller.auditRepository.actionMessage.collectAsStateWithLifecycle()
            val duplicateToast by controller.duplicateRepository.actionMessage.collectAsStateWithLifecycle()
            val updateToast by controller.updateRepository.actionMessage.collectAsStateWithLifecycle()
            val playbackToast by controller.lastError.collectAsStateWithLifecycle()
            val activeToast = inspectToast ?: auditToast ?: duplicateToast ?: updateToast ?: playbackToast ?: settingsToast
            // Hold last visible text so the exit fade/slide never flashes an empty pill
            var lastToastText by remember { mutableStateOf("") }
            if (!activeToast.isNullOrBlank()) {
                lastToastText = activeToast
            }

            LaunchedEffect(activeToast) {
                if (!activeToast.isNullOrBlank()) {
                    delay(2_500L)
                    if (inspectToast == activeToast) controller.inspectRepository.clearMessage()
                    if (auditToast == activeToast) controller.auditRepository.clearMessage()
                    if (duplicateToast == activeToast) controller.duplicateRepository.clearMessage()
                    if (updateToast == activeToast) controller.updateRepository.clearMessage()
                    if (playbackToast == activeToast) controller.clearLastError()
                    if (settingsToast == activeToast) settingsToast = null
                }
            }

            val bottomChromeHidden = showSettingsSheet ||
                browsingNetworkShareId != null ||
                (showNowPlaying && currentTrack != null) ||
                selectedDuplicateGroupKey != null ||
                auditSpectrogramRecord != null
            val toastBottomPadding by animateDpAsState(
                targetValue = if (bottomChromeHidden) navBottomDp + 24.dp else bottomInsetDp,
                label = "toastBottomPadding",
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = toastBottomPadding),
                contentAlignment = Alignment.BottomCenter,
            ) {
                AnimatedVisibility(
                    visible = !activeToast.isNullOrBlank(),
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 },
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                            .border(0.5.dp, colors.hairline, CircleShape)
                            .clickable {
                                controller.inspectRepository.clearMessage()
                                controller.auditRepository.clearMessage()
                                controller.duplicateRepository.clearMessage()
                                controller.updateRepository.clearMessage()
                                controller.clearLastError()
                                settingsToast = null
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = lastToastText,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private fun listScrollBlurFraction(state: LazyListState): Float {
    val px = state.firstVisibleItemIndex * 160 + state.firstVisibleItemScrollOffset
    return (px / 56f).coerceIn(0f, 1f)
}

private val M3U_MIME_TYPES = arrayOf(
    "audio/x-mpegurl",
    "application/vnd.apple.mpegurl",
    "audio/mpegurl",
    "text/plain",
    "*/*",
)
