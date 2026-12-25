package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.dsp.DspConfig
import com.clashprojects.acoustiq.dsp.DspPreferencesState
import com.clashprojects.acoustiq.dsp.DspRouteKey
import com.clashprojects.acoustiq.dsp.ReplayGainMode
import com.clashprojects.acoustiq.library.AudioFolder
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.settings.AppSettingsState
import com.clashprojects.acoustiq.ui.chrome.isLiquidGlassSupported
import com.clashprojects.acoustiq.ui.components.AcoustiQSwitch
import com.clashprojects.acoustiq.ui.components.GlassOpticsPreviewCard
import com.clashprojects.acoustiq.ui.components.MiniEqSketch
import com.clashprojects.acoustiq.ui.theme.AccentPreset
import com.clashprojects.acoustiq.ui.theme.AcoustiQPaletteResolver
import com.clashprojects.acoustiq.ui.theme.wallpaperAccent
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.AppFontOption
import com.clashprojects.acoustiq.ui.theme.AppearanceState
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.PlayerBackgroundMode
import com.clashprojects.acoustiq.ui.theme.ThemeMode
import com.clashprojects.acoustiq.updater.ReleaseInfo
import com.clashprojects.acoustiq.updater.UpdateChannel
import com.clashprojects.acoustiq.updater.UpdateHelpers
import com.clashprojects.acoustiq.updater.UpdateStatus
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun LibrarySettingsPage(
    tracks: List<AudioTrack>,
    folders: List<AudioFolder>,
    autoWatch: Boolean,
    excludedFolders: Set<String> = emptySet(),
    showBack: Boolean,
    onBack: () -> Unit,
    onToggleAutoWatch: (Boolean) -> Unit,
    onToggleExcludedFolder: (String) -> Unit = {},
    onClearExcludedFolders: () -> Unit = {},
    onAddFolder: () -> Unit,
    onRescanLibrary: () -> Unit,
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
            SettingsStatTile("TRACKS", visibleTracks.size.toString(), colors.textPrimary, Modifier.weight(1f))
            SettingsStatTile("LOSSLESS", losslessCount.toString(), colors.genuineEmerald, Modifier.weight(1f))
            SettingsStatTile("SIZE", sizeText, colors.textPrimary, Modifier.weight(1f))
        }

        SettingsGroupLabel("FOLDERS")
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
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp),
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
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                            color = if (activeInLibrary) colors.textPrimary else colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$shortPath · $count ${if (count == 1) "track" else "tracks"}",
                            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Switch(
                        checked = activeInLibrary,
                        onCheckedChange = { onToggleExcludedFolder(dirPath) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onAccent,
                            checkedTrackColor = colors.accent,
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = colors.surfaceElevated,
                        ),
                    )
                }
            }
            if (realFolders.isNotEmpty()) {
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            }
            SettingsLinkRow(
                title = "Browse Storage",
                subtitle = "Inspect device folders or import .m3u playlists",
                titleColor = colors.accent,
                onClick = onAddFolder,
            )
        }

        SettingsGroupLabel("INDEXING")
        SettingsGroupCard {
            SettingsToggleRow(
                title = "Watch folders automatically",
                subtitle = "Spots new songs added to your folders",
                checked = autoWatch,
                onCheckedChange = onToggleAutoWatch,
            )
        }

        Box(
            modifier = Modifier
                .padding(top = 14.dp)
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceElevated)
                .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
                .clickable(onClick = onRescanLibrary),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Rescan Library",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
            )
        }
    }
}

@Composable
fun AudioPlaybackSettingsPage(
    settings: AppSettingsState,
    dspState: DspPreferencesState,
    activeDspRoute: DspRouteKey,
    activeRouteLabel: String,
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

        SettingsGroupLabel("SOUND")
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
                            text = "Equalizer & Sound",
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 14.5.sp),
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

        SettingsGroupLabel("LISTENING")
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
                title = "Active Output",
                subtitle = "Tap to inspect full signal path",
                trailingText = activeRouteLabel,
                onClick = onOpenSignalPath,
            )
        }
    }
}

@Composable
fun AppearanceSettingsPage(
    appearance: AppearanceState,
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

        SettingsGroupLabel("THEME")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(colors.surfaceElevated)
                .border(0.5.dp, colors.hairline, CircleShape)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ThemeMode.entries.forEach { mode ->
                val active = appearance.themeMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (active) colors.accent else Color.Transparent)
                        .clickable { onSelectThemeMode(mode) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = mode.label,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) colors.onAccent else colors.textSecondary,
                    )
                }
            }
        }

        SettingsGroupLabel("PLAYER BACKGROUND")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(colors.surfaceElevated)
                .border(0.5.dp, colors.hairline, CircleShape)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PlayerBackgroundMode.entries.forEach { mode ->
                val active = appearance.playerBackgroundMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (active) colors.accent else Color.Transparent)
                        .clickable { onSelectPlayerBackgroundMode(mode) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = mode.label,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) colors.onAccent else colors.textSecondary,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "ACCENT",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                color = colors.textSecondary.copy(alpha = 0.68f),
            )
            Text(
                text = "· ${appearance.accentPreset.label}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textSecondary,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 4.dp),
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

        SettingsGroupLabel("FONT")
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

        SettingsGroupLabel("DISPLAY & CHROME")
        SettingsGroupCard {
            SettingsToggleRow(
                title = "Liquid Glass",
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
                title = "Edge Blur",
                subtitle = "Soften content scrolling behind the top bar",
                checked = appearance.progressiveBlurEnabled,
                onCheckedChange = onToggleProgressiveBlur,
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            SettingsToggleRow(
                title = "Fold Bar on Scroll",
                subtitle = "Shrink tabs beside the mini-player while scrolling",
                checked = appearance.autoFoldDock,
                onCheckedChange = onToggleAutoFoldDock,
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            SettingsToggleRow(
                title = "Cover Tint",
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
                style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                color = if (enabled) colors.textPrimary else colors.textSecondary,
            )
            Text(
                text = subtitle,
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp),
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
                style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                color = titleColor ?: colors.textPrimary,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp),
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
                    style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 11.5.sp),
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
            .padding(vertical = 9.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
            color = colors.textSecondary.copy(alpha = 0.68f),
        )
        Text(
            text = value,
            style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Bold),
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
