package com.clashprojects.acoustiq.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import com.clashprojects.acoustiq.ui.components.PAGE_FADE_OUT_MS
import com.clashprojects.acoustiq.ui.components.PAGE_SLIDE_MS
import com.clashprojects.acoustiq.ui.components.acoustiQPageTransition
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.dsp.DspConfig
import com.clashprojects.acoustiq.dsp.DspPreferencesState
import com.clashprojects.acoustiq.dsp.DspRouteKey
import com.clashprojects.acoustiq.dsp.EqPreset
import com.clashprojects.acoustiq.dsp.ReplayGainMode
import com.clashprojects.acoustiq.library.AudioFolder
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.LibraryGapsSummary
import com.clashprojects.acoustiq.settings.AppSettingsState
import com.clashprojects.acoustiq.ui.components.LocalOverlayActive
import com.clashprojects.acoustiq.ui.components.rememberOverlayProgress
import com.clashprojects.acoustiq.ui.theme.AccentPreset
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.AcoustiQWidthClass
import com.clashprojects.acoustiq.ui.theme.AppFontOption
import com.clashprojects.acoustiq.ui.theme.AppearanceState
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.LocalWindowWidthClass
import com.clashprojects.acoustiq.ui.theme.PlayerBackgroundMode
import com.clashprojects.acoustiq.ui.theme.ThemeMode
import com.clashprojects.acoustiq.updater.ReleaseInfo
import com.clashprojects.acoustiq.updater.UpdateChannel
import com.clashprojects.acoustiq.updater.UpdateStatus

enum class SettingsPage(val title: String) {
    LIBRARY("Library & Folders"),
    AUDIO("Audio & Playback"),
    DSP("Equalizer & Sound"),
    COVERS_LYRICS("Covers & Lyrics"),
    APPEARANCE("Appearance"),
    STORAGE("Storage"),
    EXPERIMENTAL("Experimental"),
    UPDATES("Updates"),
    ABOUT("About"),
}

/**
 * Full-screen two-level flat Settings hub with bare icon-only back arrows.
 * Displays side-by-side split panes on wide tablet screens (`EXPANDED`).
 */
@Composable
fun SettingsScreen(
    appearance: AppearanceState,
    appSettings: AppSettingsState,
    dspState: DspPreferencesState,
    activeDspRoute: DspRouteKey,
    isUsbConnected: Boolean,
    tracks: List<AudioTrack>,
    folders: List<AudioFolder>,
    activeRouteLabel: String,
    signalPath: com.clashprojects.acoustiq.playback.SignalPathReport = com.clashprojects.acoustiq.playback.SignalPathReport.idle(),
    currentVersionName: String,
    currentVersionCode: Long,
    updateStatus: UpdateStatus,
    canInstallUpdates: Boolean,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectAccent: (AccentPreset) -> Unit,
    onSelectGlassMode: (GlassMode) -> Unit,
    onSelectAppFont: (AppFontOption) -> Unit,
    onToggleProgressiveBlur: (Boolean) -> Unit,
    onToggleAutoFoldDock: (Boolean) -> Unit,
    onToggleDynamicTint: (Boolean) -> Unit,
    onSelectPlayerBackgroundMode: (PlayerBackgroundMode) -> Unit = {},
    onCustomizeNowPlaying: (() -> Unit)? = null,
    onToggleAutoWatch: (Boolean) -> Unit,
    onToggleExcludedFolder: (String) -> Unit = {},
    onClearExcludedFolders: () -> Unit = {},
    onSelectStartupTab: (String) -> Unit = {},
    onSelectAlbumGridColumns: (Int) -> Unit = {},
    onToggleKeepPlaying: (Boolean) -> Unit,
    onToggleRestoreQueue: (Boolean) -> Unit,
    onTogglePauseUnplugged: (Boolean) -> Unit,
    onToggleUsbDirect: (Boolean) -> Unit,
    onToggleHardwareVolume: (Boolean) -> Unit,
    onToggleOnlineMedia: (Boolean) -> Unit = {},
    onToggleAutoFetchCovers: (Boolean) -> Unit = {},
    onToggleAutoFetchLyrics: (Boolean) -> Unit = {},
    onToggleOnlineWifiOnly: (Boolean) -> Unit = {},
    onSetPreferOnlineLyrics: (Boolean) -> Unit = {},
    onToggleExpFillMissingInfo: (Boolean) -> Unit = {},
    onToggleExpOfferHiResCovers: (Boolean) -> Unit = {},
    onToggleExpFetchArtistProfiles: (Boolean) -> Unit = {},
    onToggleExpFilenameGuesser: (Boolean) -> Unit = {},
    onUpdateDspProfile: (DspRouteKey, DspConfig, String) -> Unit,
    onSetReplayGainMode: (ReplayGainMode) -> Unit,
    onSetReplayGainPreampDb: (Float) -> Unit,
    onSetAllowDspOnBitPerfect: (Boolean) -> Unit,
    onSaveCustomPreset: (EqPreset) -> Unit,
    onDspMessage: (String) -> Unit,
    onAddFolder: () -> Unit,
    onRescanLibrary: () -> Unit,
    libraryGaps: LibraryGapsSummary = LibraryGapsSummary(),
    onOpenLibraryGaps: () -> Unit = {},
    networkSharesSection: @Composable () -> Unit = {},
    onOpenSignalPath: () -> Unit,
    onSelectUpdateChannel: (UpdateChannel) -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: (ReleaseInfo) -> Unit,
    onCancelDownload: (ReleaseInfo) -> Unit,
    onInstallUpdate: (String, ReleaseInfo) -> Unit,
    onSkipUpdate: (ReleaseInfo) -> Unit,
    onOpenReleasePage: (String) -> Unit,
    onOpenInstallPermission: () -> Unit,
    onOpenCredits: () -> Unit,
    diagnosticsHeader: String = "",
    onDismiss: () -> Unit,
    initialPage: SettingsPage? = null,
) {
    val colors = LocalAcoustiQColors.current
    val overlayActive = LocalOverlayActive.current
    val progress = rememberOverlayProgress()
    val alpha = progress.coerceIn(0f, 1f)
    val isExpanded = LocalWindowWidthClass.current == AcoustiQWidthClass.EXPANDED

    var activePage by remember { mutableStateOf<SettingsPage?>(initialPage ?: if (isExpanded) SettingsPage.AUDIO else null) }
    var searchQuery by remember { mutableStateOf("") }
    val searchResults = remember(searchQuery) { SettingsSearchIndex.filter(searchQuery) }
    LaunchedEffect(initialPage) {
        if (initialPage != null) activePage = initialPage
    }

    BackHandler(enabled = overlayActive) {
        if (!isExpanded && activePage != null) {
            activePage = null
        } else {
            onDismiss()
        }
    }

    val hasUpdate = updateStatus is UpdateStatus.Available || updateStatus is UpdateStatus.Ready
    val updateValueText = when (updateStatus) {
        is UpdateStatus.Available -> "v${updateStatus.release.version}"
        is UpdateStatus.Ready -> "Ready"
        is UpdateStatus.Downloading -> "${(updateStatus.fraction * 100f).toInt()}%"
        is UpdateStatus.Checking -> "Checking"
        else -> "Up to date"
    }
    val audioValueText = activeRouteLabel
        .substringBefore(" ·")
        .trim()
        .takeIf { it.isNotBlank() && it != "\u2014" && it != "-" }
        ?: "AAudio"

    val renderSubPage: @Composable (SettingsPage, Boolean) -> Unit = { page, showBack ->
        when (page) {
            SettingsPage.LIBRARY -> LibrarySettingsPage(
                tracks = tracks,
                folders = folders,
                autoWatch = appSettings.autoWatchFolders,
                excludedFolders = appSettings.excludedFolders,
                startupTab = appSettings.startupTab,
                showBack = showBack,
                onBack = { activePage = null },
                onToggleAutoWatch = onToggleAutoWatch,
                onToggleExcludedFolder = onToggleExcludedFolder,
                onClearExcludedFolders = onClearExcludedFolders,
                onSelectStartupTab = onSelectStartupTab,
                onAddFolder = onAddFolder,
                onRescanLibrary = onRescanLibrary,
                libraryGaps = libraryGaps,
                onOpenLibraryGaps = onOpenLibraryGaps,
                onMessage = onDspMessage,
                networkSharesSection = networkSharesSection,
            )

            SettingsPage.AUDIO -> AudioPlaybackSettingsPage(
                settings = appSettings,
                dspState = dspState,
                activeDspRoute = activeDspRoute,
                activeRouteLabel = activeRouteLabel,
                signalPath = signalPath,
                showBack = showBack,
                onBack = { activePage = null },
                onToggleKeepPlaying = onToggleKeepPlaying,
                onToggleRestoreQueue = onToggleRestoreQueue,
                onTogglePauseUnplugged = onTogglePauseUnplugged,
                onToggleUsbDirect = onToggleUsbDirect,
                onToggleHardwareVolume = onToggleHardwareVolume,
                onOpenDsp = { activePage = SettingsPage.DSP },
                onOpenSignalPath = onOpenSignalPath,
            )

            SettingsPage.DSP -> DspSettingsPage(
                dspState = dspState,
                activeRoute = activeDspRoute,
                isUsbConnected = isUsbConnected,
                showBack = true,
                onBack = { activePage = SettingsPage.AUDIO },
                onUpdateProfile = onUpdateDspProfile,
                onSetReplayGainMode = onSetReplayGainMode,
                onSetReplayGainPreampDb = onSetReplayGainPreampDb,
                onSetAllowDspOnBitPerfect = onSetAllowDspOnBitPerfect,
                onSaveCustomPreset = onSaveCustomPreset,
                onShowMessage = onDspMessage,
            )

            SettingsPage.COVERS_LYRICS -> OnlineMediaSettingsPage(
                settings = appSettings,
                tracks = tracks,
                showBack = showBack,
                onBack = { activePage = null },
                onToggleOnlineEnabled = onToggleOnlineMedia,
                onToggleAutoCovers = onToggleAutoFetchCovers,
                onToggleAutoLyrics = onToggleAutoFetchLyrics,
                onToggleWifiOnly = onToggleOnlineWifiOnly,
                onSetPreferOnlineLyrics = onSetPreferOnlineLyrics,
            )

            SettingsPage.STORAGE -> StorageSettingsPage(
                showBack = showBack,
                onBack = { activePage = null },
                onMessage = onDspMessage,
            )

            SettingsPage.EXPERIMENTAL -> ExperimentalSettingsPage(
                settings = appSettings,
                showBack = showBack,
                onBack = { activePage = null },
                onToggleFillMissingInfo = onToggleExpFillMissingInfo,
                onToggleOfferHiResCovers = onToggleExpOfferHiResCovers,
                onToggleFetchArtistProfiles = onToggleExpFetchArtistProfiles,
                onToggleFilenameGuesser = onToggleExpFilenameGuesser,
            )

            SettingsPage.APPEARANCE -> AppearanceSettingsPage(
                appearance = appearance,
                albumGridColumns = appSettings.albumGridColumns,
                showBack = showBack,
                onBack = { activePage = null },
                onSelectThemeMode = onSelectThemeMode,
                onSelectAccent = onSelectAccent,
                onSelectGlassMode = onSelectGlassMode,
                onSelectAppFont = onSelectAppFont,
                onToggleProgressiveBlur = onToggleProgressiveBlur,
                onToggleAutoFoldDock = onToggleAutoFoldDock,
                onToggleDynamicTint = onToggleDynamicTint,
                onSelectPlayerBackgroundMode = onSelectPlayerBackgroundMode,
                onSelectAlbumGridColumns = onSelectAlbumGridColumns,
                onCustomizeNowPlaying = onCustomizeNowPlaying,
            )

            SettingsPage.UPDATES -> UpdatesSettingsPage(
                channel = appSettings.updateChannel,
                currentVersionName = currentVersionName,
                status = updateStatus,
                canInstallPackages = canInstallUpdates,
                showBack = showBack,
                onBack = { activePage = null },
                onSelectChannel = onSelectUpdateChannel,
                onCheckUpdates = onCheckUpdates,
                onDownload = onDownloadUpdate,
                onCancelDownload = onCancelDownload,
                onInstall = onInstallUpdate,
                onSkip = onSkipUpdate,
                onOpenReleasePage = onOpenReleasePage,
                onOpenInstallPermission = onOpenInstallPermission,
            )

            SettingsPage.ABOUT -> AboutSettingsPage(
                versionName = currentVersionName,
                versionCode = currentVersionCode,
                showBack = showBack,
                onBack = { activePage = null },
                onOpenSource = { onOpenReleasePage("https://github.com/Clash-Projects/acoustiq") },
                onOpenChangelog = { onOpenReleasePage("https://github.com/Clash-Projects/acoustiq/releases") },
                onOpenBugReport = { onOpenReleasePage("https://github.com/Clash-Projects/acoustiq/issues/new") },
                onOpenLicense = { onOpenReleasePage("https://github.com/Clash-Projects/acoustiq/blob/main/LICENSE") },
                onOpenCredits = onOpenCredits,
                diagnosticsHeader = diagnosticsHeader,
            )
        }
    }

    val indexContent: @Composable (Modifier) -> Unit = { mod ->
        Column(
            modifier = mod
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            SettingsHeaderBar(title = "Settings", onBack = onDismiss)

            SettingsSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                modifier = Modifier.padding(bottom = 8.dp),
            )

            if (searchQuery.isNotBlank()) {
                SettingsGroupLabel("Results")
                if (searchResults.isEmpty()) {
                    Text(
                        text = "No matching settings",
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 13.5.sp),
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
                    )
                } else {
                    SettingsGroupCard {
                        searchResults.forEachIndexed { idx, entry ->
                            if (idx > 0) HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                            val entryIcon = when (entry.page) {
                                SettingsPage.LIBRARY -> Icons.Rounded.FolderOpen
                                SettingsPage.AUDIO, SettingsPage.DSP -> Icons.Rounded.GraphicEq
                                SettingsPage.COVERS_LYRICS -> Icons.Rounded.Image
                                SettingsPage.APPEARANCE -> Icons.Rounded.Palette
                                SettingsPage.STORAGE -> Icons.Rounded.Storage
                                SettingsPage.EXPERIMENTAL -> Icons.Rounded.Science
                                SettingsPage.UPDATES -> Icons.Rounded.Download
                                SettingsPage.ABOUT -> Icons.Rounded.Info
                            }
                            SettingsIndexRow(
                                icon = entryIcon,
                                title = entry.title,
                                value = entry.subtitle,
                                selected = isExpanded && activePage == entry.page,
                                onClick = {
                                    activePage = entry.page
                                    if (!isExpanded) searchQuery = ""
                                },
                            )
                        }
                    }
                }
            } else {
            SettingsGroupLabel("Music")
            SettingsGroupCard {
                SettingsIndexRow(
                    icon = Icons.Rounded.FolderOpen,
                    title = "Library & Folders",
                    value = "${tracks.size} tracks",
                    selected = isExpanded && activePage == SettingsPage.LIBRARY,
                    onClick = { activePage = SettingsPage.LIBRARY },
                )
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                SettingsIndexRow(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Audio & Playback",
                    value = audioValueText,
                    selected = isExpanded && activePage == SettingsPage.AUDIO,
                    onClick = { activePage = SettingsPage.AUDIO },
                )
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                SettingsIndexRow(
                    icon = Icons.Rounded.Image,
                    title = "Covers & Lyrics",
                    value = if (appSettings.onlineMediaEnabled) "Online" else "Offline",
                    selected = isExpanded && activePage == SettingsPage.COVERS_LYRICS,
                    onClick = { activePage = SettingsPage.COVERS_LYRICS },
                )
            }

            SettingsGroupLabel("Look")
            SettingsGroupCard {
                SettingsIndexRow(
                    icon = Icons.Rounded.Palette,
                    title = "Appearance",
                    value = "${appearance.themeMode.label} · ${if (appearance.isLiquidGlass) "Glass" else "Matte"}",
                    selected = isExpanded && activePage == SettingsPage.APPEARANCE,
                    onClick = { activePage = SettingsPage.APPEARANCE },
                )
            }

            SettingsGroupLabel("App")
            SettingsGroupCard {
                SettingsIndexRow(
                    icon = Icons.Rounded.Storage,
                    title = "Storage",
                    value = "Sizes, cache & backup",
                    selected = isExpanded && activePage == SettingsPage.STORAGE,
                    onClick = { activePage = SettingsPage.STORAGE },
                )
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                SettingsIndexRow(
                    icon = Icons.Rounded.Science,
                    title = "Experimental",
                    value = if (appSettings.expFillMissingInfo || appSettings.expOfferHiResCovers || appSettings.expFetchArtistProfiles || appSettings.expFilenameTagGuesser) "Active" else "Off",
                    selected = isExpanded && activePage == SettingsPage.EXPERIMENTAL,
                    onClick = { activePage = SettingsPage.EXPERIMENTAL },
                )
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                SettingsIndexRow(
                    icon = Icons.Rounded.Download,
                    title = "Updates",
                    value = updateValueText,
                    showDot = hasUpdate,
                    selected = isExpanded && activePage == SettingsPage.UPDATES,
                    onClick = { activePage = SettingsPage.UPDATES },
                )
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                SettingsIndexRow(
                    icon = Icons.Rounded.Info,
                    title = "About",
                    value = "v$currentVersionName",
                    selected = isExpanded && activePage == SettingsPage.ABOUT,
                    onClick = { activePage = SettingsPage.ABOUT },
                )
            }
            }
        }
    }

    fun settingsDepth(page: SettingsPage?): Int = when (page) {
        null -> 0
        SettingsPage.DSP -> 2
        else -> 1
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                this.alpha = alpha
                translationX = (1f - alpha) * 28.dp.toPx()
            }
            .background(colors.canvas)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        if (isExpanded) {
            Row(modifier = Modifier.fillMaxSize()) {
                indexContent(
                    Modifier
                        .width(330.dp)
                        .fillMaxHeight(),
                )
                Box(
                    modifier = Modifier
                        .width(0.5.dp)
                        .fillMaxHeight()
                        .background(colors.hairline),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    AnimatedContent(
                        targetState = activePage ?: SettingsPage.AUDIO,
                        transitionSpec = {
                            fadeIn(tween(PAGE_SLIDE_MS, delayMillis = PAGE_FADE_OUT_MS / 2)) togetherWith
                                fadeOut(tween(PAGE_FADE_OUT_MS))
                        },
                        label = "settingsDetailPane",
                    ) { target ->
                        renderSubPage(target, false)
                    }
                }
            }
        } else {
            AnimatedContent(
                targetState = activePage,
                transitionSpec = {
                    acoustiQPageTransition(forward = settingsDepth(targetState) > settingsDepth(initialState))
                },
                label = "settingsSubPage",
            ) { currentSub ->
                if (currentSub == null) {
                    indexContent(Modifier.fillMaxSize())
                } else {
                    renderSubPage(currentSub, true)
                }
            }
        }
    }
}

/**
 * Bare icon-only back arrow (zero box, zero border) with comfortable 40dp touch target.
 */
@Composable
fun SettingsHeaderBar(
    title: String,
    showBack: Boolean = true,
    onBack: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (showBack) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.textPrimary.copy(alpha = if (colors.isDark) 0.10f else 0.06f))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Text(
            text = title,
            style = AcoustiQTypography.ScreenTitle.copy(fontSize = 23.sp, lineHeight = 28.sp),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun SettingsGroupLabel(text: String) {
    val colors = LocalAcoustiQColors.current
    Text(
        text = text,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = colors.textSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 9.dp),
    )
}

@Composable
internal fun SettingsGroupCard(content: @Composable () -> Unit) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp)),
    ) {
        content()
    }
}

@Composable
private fun SettingsIndexRow(
    icon: ImageVector,
    title: String,
    value: String,
    showDot: Boolean = false,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) colors.surfaceElevated else colors.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(colors.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(19.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = AcoustiQTypography.RowTitle.copy(fontSize = 15.5.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Keep value under title so narrow screens never cut off section names.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (showDot) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(colors.genuineEmerald),
                    )
                }
                Text(
                    text = value,
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = colors.textSecondary.copy(alpha = 0.55f),
            modifier = Modifier.size(17.dp),
        )
    }
}
