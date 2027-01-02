package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.playback.SignalPathReport
import com.clashprojects.acoustiq.playback.SignalPathVerdict
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import java.util.Locale

data class SettingsSearchEntry(
    val page: SettingsPage,
    val title: String,
    val subtitle: String,
    val keywords: List<String>,
)

/**
 * Pure search index for Settings sections so users can jump straight to any option.
 */
object SettingsSearchIndex {
    val entries: List<SettingsSearchEntry> = listOf(
        SettingsSearchEntry(
            page = SettingsPage.LIBRARY,
            title = "Library & Folders",
            subtitle = "Folders, library gaps, rescan, network shares, backup",
            keywords = listOf("folder", "folders", "gaps", "missing", "untagged", "scan", "rescan", "watch", "startup", "tab", "hide", "exclude", "network", "webdav", "smb", "nas", "share", "backup", "restore", "m3u"),
        ),
        SettingsSearchEntry(
            page = SettingsPage.AUDIO,
            title = "Audio & Playback",
            subtitle = "USB DAC, hardware volume, active output",
            keywords = listOf("audio", "playback", "usb", "dac", "direct", "bit", "perfect", "signal", "path", "volume", "hardware", "unplug", "queue", "restore", "background", "keep playing"),
        ),
        SettingsSearchEntry(
            page = SettingsPage.DSP,
            title = "Equalizer & Sound",
            subtitle = "EQ, crossfeed, ReplayGain, presets",
            keywords = listOf("eq", "equalizer", "dsp", "sound", "crossfeed", "bs2b", "replaygain", "preamp", "preset", "bass", "treble", "filter", "band"),
        ),
        SettingsSearchEntry(
            page = SettingsPage.COVERS_LYRICS,
            title = "Covers & Lyrics",
            subtitle = "Optional online artwork and lyrics lookup",
            keywords = listOf("cover", "covers", "art", "artwork", "lyrics", "synced", "word", "online", "offline", "wifi", "fetch"),
        ),
        SettingsSearchEntry(
            page = SettingsPage.APPEARANCE,
            title = "Appearance",
            subtitle = "Theme, accent, glass or matte, fonts, player",
            keywords = listOf("theme", "dark", "light", "amoled", "accent", "color", "glass", "matte", "blur", "font", "dock", "tint", "grid", "customize", "player", "now playing"),
        ),
        SettingsSearchEntry(
            page = SettingsPage.STORAGE,
            title = "Storage",
            subtitle = "Sizes, caches, network cache, backup",
            keywords = listOf("storage", "space", "size", "cache", "thumbnail", "network", "clear", "delete", "clean", "update", "backup", "restore"),
        ),
        SettingsSearchEntry(
            page = SettingsPage.EXPERIMENTAL,
            title = "Experimental",
            subtitle = "Missing info, hi-res covers, artist bios, tag guesser",
            keywords = listOf("experimental", "missing", "info", "genre", "year", "hi-res", "hires", "artist", "photo", "bio", "filename", "tag", "guesser"),
        ),
        SettingsSearchEntry(
            page = SettingsPage.UPDATES,
            title = "Updates",
            subtitle = "Release channel and app updates",
            keywords = listOf("update", "updates", "version", "channel", "stable", "nightly", "download", "install"),
        ),
        SettingsSearchEntry(
            page = SettingsPage.ABOUT,
            title = "About",
            subtitle = "Version, source code, bug reports, credits",
            keywords = listOf("about", "version", "source", "github", "changelog", "bug", "issue", "license", "credits", "diagnostics", "log"),
        ),
    )

    fun filter(query: String): List<SettingsSearchEntry> {
        val clean = query.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return emptyList()
        val tokens = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
        return entries.filter { entry ->
            val haystack = buildString {
                append(entry.title.lowercase(Locale.ROOT))
                append(' ')
                append(entry.subtitle.lowercase(Locale.ROOT))
                append(' ')
                entry.keywords.forEach { kw ->
                    append(kw)
                    append(' ')
                }
            }
            tokens.all { token -> token in haystack }
        }
    }
}

@Composable
internal fun SettingsSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    var focused by remember { mutableStateOf(false) }
    val borderColor = if (focused) colors.accent else colors.hairline

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(if (focused) 1.dp else 0.5.dp, borderColor, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(18.dp),
        )
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = "Search settings",
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 14.sp),
                    color = colors.textSecondary.copy(alpha = 0.7f),
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = AcoustiQTypography.RowTitle.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                    color = colors.textPrimary,
                ),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(colors.textPrimary.copy(alpha = 0.08f))
                    .clickable { onQueryChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear search",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

/**
 * Compact honest Signal Path strip inside Audio & Playback settings.
 * Reflects EQ, Crossfeed, ReplayGain, and USB Direct changes immediately.
 */
@Composable
internal fun LiveSignalPathMiniCard(
    signalPath: SignalPathReport,
    usbDirectEnabled: Boolean,
    isDspActive: Boolean,
    onOpenSignalPath: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val (verdictTitle, verdictColor) = when {
        signalPath.verdict == SignalPathVerdict.BIT_PERFECT && !isDspActive ->
            "Bit-Exact" to colors.genuineEmerald
        signalPath.verdict == SignalPathVerdict.DIRECT_TO_HAL && !isDspActive ->
            "Direct HAL" to colors.accent
        else ->
            "System Mixer" to colors.textSecondary
    }
    val summary = when {
        isDspActive -> "EQ or effects active · Mixed path"
        signalPath.verdict == SignalPathVerdict.BIT_PERFECT -> "USB Direct · Clock locked · DSP bypassed"
        signalPath.verdict == SignalPathVerdict.DIRECT_TO_HAL -> "Oboe direct to HAL · DSP bypassed"
        usbDirectEnabled -> "USB Direct enabled · Waiting for USB DAC"
        else -> "Android audio mixer · Tap for details"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenSignalPath)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(verdictColor),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = "Signal Path · $verdictTitle",
                style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = summary,
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
