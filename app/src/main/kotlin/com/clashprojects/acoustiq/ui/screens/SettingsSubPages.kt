package com.clashprojects.acoustiq.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.dsp.DspPreferencesState
import com.clashprojects.acoustiq.dsp.DspRouteKey
import com.clashprojects.acoustiq.dsp.ReplayGainMode
import com.clashprojects.acoustiq.library.AudioFolder
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.LibraryGapsSummary
import com.clashprojects.acoustiq.settings.AppSettingsState
import com.clashprojects.acoustiq.ui.chrome.AcoustiQTab
import com.clashprojects.acoustiq.ui.chrome.isLiquidGlassSupported
import com.clashprojects.acoustiq.ui.components.AcoustiQSwitch
import com.clashprojects.acoustiq.ui.components.GlassOpticsPreviewCard
import com.clashprojects.acoustiq.ui.components.MiniEqSketch
import com.clashprojects.acoustiq.ui.components.SegmentedPills
import com.clashprojects.acoustiq.ui.theme.AccentPreset
import com.clashprojects.acoustiq.ui.theme.AcoustiQPaletteResolver
import com.clashprojects.acoustiq.ui.theme.wallpaperAccent
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.AppFontOption
import com.clashprojects.acoustiq.ui.theme.AppearanceState
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.LocalWindowWidthClass
import com.clashprojects.acoustiq.ui.theme.PlayerBackgroundMode
import com.clashprojects.acoustiq.ui.theme.ThemeMode
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun LibrarySettingsPage(
    tracks: List<AudioTrack>,
    folders: List<AudioFolder>,
    autoWatch: Boolean,
    excludedFolders: Set<String> = emptySet(),
    startupTab: String = "HOME",
    showBack: Boolean,
    onBack: () -> Unit,
    onToggleAutoWatch: (Boolean) -> Unit,
    onToggleExcludedFolder: (String) -> Unit = {},
    onClearExcludedFolders: () -> Unit = {},
    onSelectStartupTab: (String) -> Unit = {},
    onAddFolder: () -> Unit,
    onRescanLibrary: () -> Unit,
    libraryGaps: LibraryGapsSummary = LibraryGapsSummary(),
    onOpenLibraryGaps: () -> Unit = {},
    onMessage: (String) -> Unit,
    networkSharesSection: @Composable () -> Unit = {},
) {
    val colors = LocalAcoustiQColors.current
    val visibleTracks = remember(tracks, excludedFolders) {
        if (excludedFolders.isEmpty()) tracks
        else tracks.filter { (File(it.filePath).parent?.trimEnd('/') ?: "/") !in excludedFolders }
    }
    val losslessCount = visibleTracks.count { it.format.isLossless }
    val realFolders = remember(tracks) {
        tracks
            .groupBy { File(it.filePath).parent?.trimEnd('/') ?: "/" }
            .map { (dirPath, list) ->
                val shortPath = dirPath.replace("/storage/emulated/0", "").ifBlank { "/" }
                val name = File(dirPath).name.ifBlank { shortPath }
                Triple(dirPath, name to shortPath, list.size)
            }
            .sortedBy { it.second.first.lowercase(Locale.US) }
    }
    val totalGb = visibleTracks.sumOf { it.fileSizeBytes } / (1024.0 * 1024.0 * 1024.0)
    val sizeText = if (totalGb >= 1.0) {
        String.format(Locale.US, "%.1f GB", totalGb)
    } else {
        val mb = (visibleTracks.sumOf { it.fileSizeBytes } / (1024.0 * 1024.0)).roundToInt()
        "$mb MB"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        SettingsHeaderBar(title = "Library & Folders", showBack = showBack, onBack = onBack)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SettingsStatTile("Tracks", visibleTracks.size.toString(), colors.textPrimary, Modifier.weight(1f))
            SettingsStatTile("Lossless", losslessCount.toString(), colors.genuineEmerald, Modifier.weight(1f))
            SettingsStatTile("Size", sizeText, colors.textPrimary, Modifier.weight(1f))
        }

        Spacer(Modifier.height(10.dp))
        SettingsGroupCard {
            LibraryGapsRow(
                gaps = libraryGaps,
                hasTracks = visibleTracks.isNotEmpty(),
                onClick = onOpenLibraryGaps,
            )
        }

        SettingsGroupLabel("Folders")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (excludedFolders.isEmpty()) {
                    "All folders shown. Turn off any folder to hide it."
                } else {
                    val word = if (excludedFolders.size == 1) "folder" else "folders"
                    "Hiding ${excludedFolders.size} $word."
                },
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp),
                color = colors.textSecondary,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            if (excludedFolders.isNotEmpty()) {
                Text(
                    text = "Show all",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accent,
                    modifier = Modifier.clickable(onClick = onClearExcludedFolders),
                )
            }
        }
        SettingsGroupCard {
            realFolders.forEachIndexed { idx, (dirPath, nameAndShort, count) ->
                if (idx > 0) HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                val (folderName, shortPath) = nameAndShort
                val activeInLibrary = dirPath !in excludedFolders
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleExcludedFolder(dirPath) }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = folderName,
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 15.sp),
                            color = if (activeInLibrary) colors.textPrimary else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$shortPath · $count ${if (count == 1) "track" else "tracks"}",
                            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    AcoustiQSwitch(checked = activeInLibrary, onCheckedChange = { onToggleExcludedFolder(dirPath) })
                }
            }
            if (realFolders.isNotEmpty()) {
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            }
            SettingsLinkRow(
                title = "Browse storage",
                subtitle = "Inspect device folders or import .m3u playlists",
                titleColor = colors.accent,
                onClick = onAddFolder,
            )
        }

        SettingsGroupLabel("Indexing")
        SettingsGroupCard {
            SettingsToggleRow(
                title = "Watch folders automatically",
                subtitle = "Spots new songs added to your folders",
                checked = autoWatch,
                onCheckedChange = onToggleAutoWatch,
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            SettingsLinkRow(title = "Rescan library", onClick = onRescanLibrary)
        }

        SettingsGroupLabel("Startup")
        val libraryContext = LocalContext.current
        val currentStartTab = AcoustiQTab.entries.firstOrNull { it.name == startupTab } ?: AcoustiQTab.HOME
        var pendingStartTab by remember { mutableStateOf<AcoustiQTab?>(null) }
        SettingsGroupCard {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Open on launch",
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                    color = colors.textPrimary,
                )
                SegmentedPills(
                    options = AcoustiQTab.entries,
                    selected = pendingStartTab ?: currentStartTab,
                    label = { it.label },
                    onSelect = { chosen ->
                        if (chosen != currentStartTab) pendingStartTab = chosen
                    },
                )
            }
        }
        pendingStartTab?.let { target ->
            AlertDialog(
                onDismissRequest = { pendingStartTab = null },
                containerColor = colors.surface,
                title = {
                    Text(
                        text = "Restart to apply?",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 16.sp),
                        color = colors.textPrimary,
                    )
                },
                text = {
                    Text(
                        text = "AcoustiQ will open on ${target.label} the next time it starts.",
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 13.5.sp),
                        color = colors.textSecondary,
                    )
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            onSelectStartupTab(target.name)
                            pendingStartTab = null
                        },
                    ) {
                        Text("Later", color = colors.textSecondary)
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onSelectStartupTab(target.name)
                            pendingStartTab = null
                            val launch = libraryContext.packageManager
                                .getLaunchIntentForPackage(libraryContext.packageName)
                            if (launch != null) {
                                val restart = Intent.makeRestartActivityTask(launch.component)
                                libraryContext.startActivity(restart)
                                Runtime.getRuntime().exit(0)
                            }
                        },
                    ) {
                        Text("Restart", color = colors.accent, fontWeight = FontWeight.SemiBold)
                    }
                },
            )
        }

        networkSharesSection()

        BackupSettingsGroup(onMessage = onMessage)
    }
}

@Composable
fun AudioPlaybackSettingsPage(
    settings: AppSettingsState,
    dspState: DspPreferencesState,
    activeDspRoute: DspRouteKey,
    activeRouteLabel: String,
    signalPath: com.clashprojects.acoustiq.playback.SignalPathReport = com.clashprojects.acoustiq.playback.SignalPathReport.idle(),
    showBack: Boolean,
    onBack: () -> Unit,
    onToggleKeepPlaying: (Boolean) -> Unit,
    onToggleRestoreQueue: (Boolean) -> Unit,
    onTogglePauseUnplugged: (Boolean) -> Unit,
    onToggleUsbDirect: (Boolean) -> Unit,
    onToggleHardwareVolume: (Boolean) -> Unit,
    onOpenDsp: () -> Unit,
    onOpenSignalPath: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val routeProfile = dspState.profileFor(activeDspRoute)
    val isUsbProtected = activeDspRoute == DspRouteKey.USB_DAC && !dspState.allowDspOnBitPerfect
    val isDspActive = !isUsbProtected && (routeProfile.isEngaged() || dspState.replayGainMode != ReplayGainMode.OFF)
    val dspStatusText = when {
        isUsbProtected -> "${activeDspRoute.label} · Bit-Perfect"
        isDspActive -> "${activeDspRoute.label} · ${routeProfile.summaryLabel()}"
        else -> "${activeDspRoute.label} · Bypassed"
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        SettingsHeaderBar(title = "Audio & Playback", showBack = showBack, onBack = onBack)

        SettingsGroupLabel("Sound")
        SettingsGroupCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenDsp)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isUsbProtected -> colors.genuineEmerald
                                        isDspActive -> colors.accent
                                        else -> colors.textSecondary.copy(alpha = 0.5f)
                                    },
                                ),
                        )
                        Text(
                            text = "Equalizer and effects",
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 15.sp),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = dspStatusText,
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                MiniEqSketch(
                    config = routeProfile,
                    isActive = !isUsbProtected,
                    accentColor = colors.accent,
                    mutedColor = colors.textSecondary.copy(alpha = 0.55f),
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = colors.textSecondary.copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        SettingsGroupLabel("Listening")
        SettingsGroupCard {
            SettingsToggleRow(
                title = "Keep playing when closed",
                subtitle = "Do not stop music when swiped away",
                checked = settings.keepPlayingWhenClosed,
                onCheckedChange = onToggleKeepPlaying,
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            SettingsToggleRow(
                title = "Restore queue on open",
                subtitle = "Pick up right where you left off",
                checked = settings.restoreQueueOnOpen,
                onCheckedChange = onToggleRestoreQueue,
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            SettingsToggleRow(
                title = "Pause when unplugged",
                subtitle = "Pause if headphones disconnect or volume hits zero",
                checked = settings.pauseWhenUnplugged,
                onCheckedChange = onTogglePauseUnplugged,
            )
        }

        SettingsGroupLabel("USB DAC")
        SettingsGroupCard {
            SettingsToggleRow(
                title = "Direct USB output",
                subtitle = "Send audio straight to a USB DAC without Android changing it",
                checked = settings.usbDirectEnabled,
                onCheckedChange = onToggleUsbDirect,
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            SettingsToggleRow(
                title = "Hardware volume keys",
                subtitle = "Control USB DAC gain using your side volume buttons",
                checked = settings.hardwareVolumeKeysEnabled,
                onCheckedChange = onToggleHardwareVolume,
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            SettingsLinkRow(
                title = "Active output",
                subtitle = "Tap to inspect full signal path",
                trailingText = activeRouteLabel,
                onClick = onOpenSignalPath,
            )
        }

        LiveSignalPathMiniCard(
            signalPath = signalPath,
            usbDirectEnabled = settings.usbDirectEnabled,
            isDspActive = isDspActive,
            onOpenSignalPath = onOpenSignalPath,
        )
    }
}

@Composable
fun AppearanceSettingsPage(
    appearance: AppearanceState,
    albumGridColumns: Int = 0,
    showBack: Boolean,
    onBack: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectAccent: (AccentPreset) -> Unit,
    onSelectGlassMode: (GlassMode) -> Unit,
    onSelectAppFont: (AppFontOption) -> Unit,
    onToggleProgressiveBlur: (Boolean) -> Unit,
    onToggleAutoFoldDock: (Boolean) -> Unit,
    onToggleDynamicTint: (Boolean) -> Unit,
    onSelectPlayerBackgroundMode: (PlayerBackgroundMode) -> Unit = {},
    onSelectAlbumGridColumns: (Int) -> Unit = {},
    onCustomizeNowPlaying: (() -> Unit)? = null,
) {
    val colors = LocalAcoustiQColors.current
    val apiSupportsGlass = isLiquidGlassSupported()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .padding(bottom = 16.dp),
    ) {
        SettingsHeaderBar(title = "Appearance", showBack = showBack, onBack = onBack)

        GlassOpticsPreviewCard(appearance = appearance)

        val context = LocalContext.current
        var layoutConfig by remember { mutableStateOf(PlayerLayoutPreferences.load(context)) }
        var savedPresets by remember { mutableStateOf(PlayerLayoutPreferences.loadSavedPresets(context)) }
        var activeSavedPresetId by remember { mutableStateOf(PlayerLayoutPreferences.loadActiveSavedPresetId(context)) }
        var pendingDeletePreset by remember { mutableStateOf<SavedPlayerPreset?>(null) }
        val selectablePresets = remember {
            listOf(PlayerPreset.BALANCED, PlayerPreset.POSTER, PlayerPreset.STUDIO)
        }
        val activeSavedPreset = if (layoutConfig.preset == PlayerPreset.CUSTOM) {
            savedPresets.firstOrNull { it.id == activeSavedPresetId && layoutConfig.sameLayoutAs(it.config) }
                ?: savedPresets.firstOrNull { layoutConfig.sameLayoutAs(it.config) }
        } else {
            null
        }

        SettingsGroupLabel("Look")
        SettingsGroupCard {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Theme",
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                    color = colors.textPrimary,
                )
                SegmentedPills(
                    options = ThemeMode.entries,
                    selected = appearance.themeMode,
                    label = { it.label },
                    onSelect = onSelectThemeMode,
                )
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Accent · ${appearance.accentPreset.label}",
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                    color = colors.textPrimary,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val wallpaper = wallpaperAccent(colors.isDark)
                    // Without a system palette the wallpaper accent would only repeat the default one.
                    AccentPreset.entries.filter { it != AccentPreset.WALLPAPER || wallpaper != null }.forEach { preset ->
                        AccentSwatchCircle(
                            swatch = AcoustiQPaletteResolver.resolveAccent(preset, colors.isDark, wallpaper),
                            selected = appearance.accentPreset == preset,
                            onClick = { onSelectAccent(preset) },
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Font",
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                    color = colors.textPrimary,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val fonts = AppFontOption.entries
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FontSpecimenCard(fonts[0], appearance.appFont == fonts[0], { onSelectAppFont(fonts[0]) }, Modifier.weight(1f))
                        FontSpecimenCard(fonts[1], appearance.appFont == fonts[1], { onSelectAppFont(fonts[1]) }, Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FontSpecimenCard(fonts[2], appearance.appFont == fonts[2], { onSelectAppFont(fonts[2]) }, Modifier.weight(1f))
                        FontSpecimenCard(fonts[3], appearance.appFont == fonts[3], { onSelectAppFont(fonts[3]) }, Modifier.weight(1f))
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            val widthClass = LocalWindowWidthClass.current
            val gridChoices = remember(widthClass) { widthClass.albumGridChoices() }
            val resolvedColumns = widthClass.resolveAlbumGridColumns(albumGridColumns)
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Album grid",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "$resolvedColumns columns",
                        style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.5.sp),
                        color = colors.textSecondary,
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(colors.canvas)
                        .border(0.5.dp, colors.hairline, CircleShape)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    gridChoices.forEach { count ->
                        val active = count == resolvedColumns
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(CircleShape)
                                .background(if (active) colors.accent else Color.Transparent)
                                .clickable { onSelectAlbumGridColumns(count) },
                            contentAlignment = Alignment.Center,
                        ) {
                            AlbumGridSketch(
                                columns = count,
                                color = if (active) colors.onAccent else colors.textSecondary,
                            )
                        }
                    }
                }
            }
        }

        SettingsGroupLabel("Now Playing")
        SettingsGroupCard {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Layout",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                        color = colors.textPrimary,
                    )
                    Text(
                        text = when {
                            activeSavedPreset != null -> activeSavedPreset.name
                            layoutConfig.preset == PlayerPreset.CUSTOM -> "Custom"
                            else -> layoutConfig.preset.label
                        },
                        style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.5.sp),
                        color = if (layoutConfig.preset == PlayerPreset.CUSTOM) colors.accent else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // Clear built-in pill highlight whenever a custom or saved preset is active.
                SegmentedPills(
                    options = selectablePresets,
                    selected = if (layoutConfig.preset == PlayerPreset.CUSTOM) null else layoutConfig.preset,
                    label = { it.label },
                    onSelect = { preset ->
                        val updated = PlayerLayoutConfig.forPreset(preset)
                        layoutConfig = updated
                        activeSavedPresetId = null
                        PlayerLayoutPreferences.save(context, updated)
                        PlayerLayoutPreferences.setActiveSavedPresetId(context, null)
                    },
                )
                if (savedPresets.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        savedPresets.forEach { saved ->
                            val isMatch = activeSavedPreset?.id == saved.id
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isMatch) colors.accent.copy(alpha = 0.14f) else colors.surfaceElevated.copy(alpha = 0.45f))
                                    .border(
                                        width = if (isMatch) 1.2.dp else 0.75.dp,
                                        color = if (isMatch) colors.accent else colors.hairline,
                                        shape = RoundedCornerShape(12.dp),
                                    )
                                    .clickable {
                                        val updated = saved.config.asCustom()
                                        layoutConfig = updated
                                        activeSavedPresetId = saved.id
                                        PlayerLayoutPreferences.save(context, updated)
                                        PlayerLayoutPreferences.setActiveSavedPresetId(context, saved.id)
                                    }
                                    .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = saved.name,
                                    style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .clickable { pendingDeletePreset = saved },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Delete ${saved.name}",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Background",
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                    color = colors.textPrimary,
                )
                SegmentedPills(
                    options = PlayerBackgroundMode.entries,
                    selected = appearance.playerBackgroundMode,
                    label = { it.label },
                    onSelect = onSelectPlayerBackgroundMode,
                )
            }
            if (onCustomizeNowPlaying != null) {
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                SettingsLinkRow(
                    title = "Customize Now Playing",
                    subtitle = "Also in the 3-dot menu inside the player",
                    onClick = onCustomizeNowPlaying,
                )
            }
        }

        pendingDeletePreset?.let { target ->
            val dangerColor = if (colors.isDark) Color(0xFFFF6B6B) else Color(0xFFB3261E)
            AlertDialog(
                onDismissRequest = { pendingDeletePreset = null },
                containerColor = colors.surface,
                title = {
                    Text(
                        text = "Delete preset?",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 16.sp),
                        color = colors.textPrimary,
                    )
                },
                text = {
                    Text(
                        text = "Remove \"${target.name}\" permanently? This cannot be undone.",
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 13.5.sp),
                        color = colors.textSecondary,
                    )
                },
                dismissButton = {
                    TextButton(onClick = { pendingDeletePreset = null }) {
                        Text("Cancel", color = colors.textSecondary)
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            savedPresets = PlayerLayoutPreferences.deletePreset(context, target.id)
                            activeSavedPresetId = PlayerLayoutPreferences.loadActiveSavedPresetId(context)
                            pendingDeletePreset = null
                        },
                    ) {
                        Text("Delete", color = dangerColor, fontWeight = FontWeight.SemiBold)
                    }
                },
            )
        }

        SettingsGroupLabel("Chrome & Motion")
        SettingsGroupCard {
            SettingsToggleRow(
                title = "Liquid glass",
                subtitle = if (apiSupportsGlass) {
                    "Frosted glass on dock, mini-player, and menus"
                } else {
                    "Requires Android 12 or higher"
                },
                checked = appearance.isLiquidGlass && apiSupportsGlass,
                enabled = apiSupportsGlass,
                onCheckedChange = { enabled ->
                    if (apiSupportsGlass) onSelectGlassMode(if (enabled) GlassMode.OPTICAL else GlassMode.OFF)
                },
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            SettingsToggleRow(
                title = "Edge blur",
                subtitle = "Soften content scrolling behind the top bar",
                checked = appearance.progressiveBlurEnabled,
                onCheckedChange = onToggleProgressiveBlur,
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            SettingsToggleRow(
                title = "Fold bar on scroll",
                subtitle = "Shrink tabs beside the mini-player while scrolling",
                checked = appearance.autoFoldDock,
                onCheckedChange = onToggleAutoFoldDock,
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            SettingsToggleRow(
                title = "Cover tint",
                subtitle = "Subtle backdrop tint matched to current artwork",
                checked = appearance.dynamicTintEnabled,
                onCheckedChange = onToggleDynamicTint,
            )
        }
    }
}

@Composable
internal fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = AcoustiQTypography.RowTitle.copy(fontSize = 15.sp),
                color = if (enabled) colors.textPrimary else colors.textSecondary,
            )
            Text(
                text = subtitle,
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp),
                color = colors.textSecondary,
            )
        }
        AcoustiQSwitch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
internal fun SettingsLinkRow(
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    titleColor: Color? = null,
    onClick: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = title,
                style = AcoustiQTypography.RowTitle.copy(fontSize = 15.sp),
                color = titleColor ?: colors.textPrimary,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp),
                    color = colors.textSecondary,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!trailingText.isNullOrBlank()) {
                Text(
                    text = trailingText,
                    style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 12.5.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.textSecondary.copy(alpha = 0.55f),
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
private fun SettingsStatTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
            .padding(vertical = 13.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
            color = colors.textSecondary,
        )
        Text(
            text = value,
            style = AcoustiQTypography.SectionTitle.copy(fontSize = 18.sp),
            color = valueColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun AccentSwatchCircle(
    swatch: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .then(
                if (selected) Modifier.border(2.dp, colors.accent, CircleShape)
                else Modifier,
            )
            .clickable(onClick = onClick)
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(swatch)
                .border(0.5.dp, if (colors.isDark) Color.White.copy(0.24f) else Color.Black.copy(0.20f), CircleShape),
        )
    }
}

/** Compact rounded-square sketch previewing an album grid column count with zero fake artwork. */
@Composable
internal fun AlbumGridSketch(
    columns: Int,
    color: Color,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val gap = if (compact) 2.dp else 3.dp
    val cellHeight = if (compact) 6.dp else 7.dp
    val cellWidth = if (compact) {
        when {
            columns >= 5 -> 4.dp
            columns == 4 -> 5.dp
            columns == 3 -> 6.5.dp
            else -> 9.dp
        }
    } else {
        when {
            columns >= 5 -> 5.dp
            columns == 4 -> 6.dp
            columns == 3 -> 8.dp
            else -> 11.dp
        }
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(gap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                repeat(columns.coerceIn(2, 5)) {
                    Box(
                        modifier = Modifier
                            .width(cellWidth)
                            .height(cellHeight)
                            .clip(RoundedCornerShape(if (compact) 1.5.dp else 2.dp))
                            .background(color),
                    )
                }
            }
        }
    }
}

@Composable
private fun FontSpecimenCard(
    option: AppFontOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .border(
                width = if (selected) 1.dp else 0.5.dp,
                color = if (selected) colors.accent else colors.hairline,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = "Aa",
            fontFamily = AcoustiQTypography.fontFamilyFor(option),
            fontSize = 21.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
        )
        Text(
            text = option.label,
            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.sp),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
