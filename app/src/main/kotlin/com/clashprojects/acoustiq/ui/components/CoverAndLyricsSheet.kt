package com.clashprojects.acoustiq.ui.components

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.LibraryRepository
import com.clashprojects.acoustiq.lyrics.ContainerLyricsReader
import com.clashprojects.acoustiq.lyrics.LyricsDocument
import com.clashprojects.acoustiq.lyrics.LyricsSource
import com.clashprojects.acoustiq.online.CoverOrigin
import com.clashprojects.acoustiq.online.FilenameTagGuesser
import com.clashprojects.acoustiq.online.MediaOverrideStore
import com.clashprojects.acoustiq.online.MediaPriority
import com.clashprojects.acoustiq.online.OnlineLyricsMatch
import com.clashprojects.acoustiq.online.OnlineLookupParsers
import com.clashprojects.acoustiq.online.OnlineMediaCoordinator
import com.clashprojects.acoustiq.online.StoredMediaOrigin
import com.clashprojects.acoustiq.settings.AppSettingsState
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class CoverAndLyricsTarget(
    val track: AudioTrack,
    val albumTracks: List<AudioTrack> = emptyList(),
    val titleOverride: String? = null,
) {
    val applyTracks: List<AudioTrack>
        get() = if (albumTracks.isNotEmpty()) albumTracks else listOf(track)
    val isAlbumMode: Boolean
        get() = albumTracks.size > 1
}

private enum class PendingSearchKind { COVER, LYRICS }

/**
 * Full-screen flat sheet for inspecting, picking, fetching, or reverting cover art and lyrics.
 * Never modifies original audio files; all saved overrides live inside `filesDir` or DB.
 */
@Composable
fun CoverAndLyricsSheet(
    target: CoverAndLyricsTarget,
    settings: AppSettingsState,
    onEnableOnlineMedia: () -> Unit,
    onOpenExperimentalSettings: () -> Unit = {},
    onMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalAcoustiQColors.current
    val scope = rememberCoroutineScope()
    val overlayActive = LocalOverlayActive.current
    val library = remember(context) { LibraryRepository.getInstance(context) }

    val track = target.track
    var reloadTick by remember { mutableIntStateOf(0) }
    var inspection by remember { mutableStateOf<TrackArtworkLoader.CoverInspection?>(null) }
    var lyricsDoc by remember { mutableStateOf<LyricsDocument>(LyricsDocument.Empty) }
    var hasTagOverride by remember { mutableStateOf(false) }

    var pendingCover by remember { mutableStateOf<OnlineMediaCoordinator.CoverSearchResult?>(null) }
    var isSearchingCover by remember { mutableStateOf(false) }
    var coverSearchNote by remember { mutableStateOf<String?>(null) }

    var lyricsResults by remember { mutableStateOf<List<OnlineLyricsMatch>>(emptyList()) }
    var isSearchingLyrics by remember { mutableStateOf(false) }
    var lyricsSearchNote by remember { mutableStateOf<String?>(null) }
    var previewLyrics by remember { mutableStateOf<OnlineLyricsMatch?>(null) }

    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var pendingOnlineNoticeFor by remember { mutableStateOf<PendingSearchKind?>(null) }
    var showGuessPreview by remember { mutableStateOf(false) }

    BackHandler(enabled = overlayActive, onBack = onDismiss)

    LaunchedEffect(track.id, reloadTick, settings.onlineMediaEnabled, settings.preferOnlineLyrics) {
        inspection = TrackArtworkLoader.inspectCover(context, track)
        lyricsDoc = ContainerLyricsReader.loadForTrack(
            context = context,
            track = track,
            preferOnlineLyrics = settings.onlineMediaEnabled && settings.preferOnlineLyrics,
        )
        hasTagOverride = library.hasTagOverride(track.id)
    }

    val guessedTags = remember(track.id, track.title, track.artist, track.album, track.trackNumber, settings.expFilenameTagGuesser) {
        if (settings.expFilenameTagGuesser) FilenameTagGuesser.guessForTrack(track) else null
    }

    fun runCoverSearch() {
        scope.launch {
            isSearchingCover = true
            coverSearchNote = null
            val result = OnlineMediaCoordinator.searchCoverInteractive(
                context = context,
                track = track,
                wifiOnly = settings.onlineWifiOnly,
            )
            isSearchingCover = false
            pendingCover = result
            if (result == null) coverSearchNote = "No cover found"
        }
    }

    fun runLyricsSearch() {
        scope.launch {
            isSearchingLyrics = true
            lyricsSearchNote = null
            val results = OnlineMediaCoordinator.searchAllLyricsInteractive(
                context = context,
                track = track,
                wifiOnly = settings.onlineWifiOnly,
            )
            isSearchingLyrics = false
            lyricsResults = results
            if (results.isEmpty()) lyricsSearchNote = "No lyrics found"
        }
    }

    fun saveSelectedLyrics(match: OnlineLyricsMatch) {
        scope.launch {
            withContext(Dispatchers.IO) {
                MediaOverrideStore.saveLyrics(
                    context = context,
                    trackId = track.id,
                    text = match.text,
                    origin = StoredMediaOrigin.ONLINE_SELECTED,
                )
            }
            lyricsResults = emptyList()
            previewLyrics = null
            lyricsSearchNote = null
            reloadTick++
            onMessage("Online lyrics saved")
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) pendingCropUri = uri
    }

    val lrcPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    }.getOrNull()
                }
                if (text.isNullOrBlank()) {
                    onMessage("Could not read that lyrics file")
                } else {
                    withContext(Dispatchers.IO) {
                        MediaOverrideStore.saveLyrics(context, track.id, text, StoredMediaOrigin.CUSTOM)
                    }
                    lyricsResults = emptyList()
                    lyricsSearchNote = null
                    reloadTick++
                    onMessage("Custom lyrics saved")
                }
            }
        }
    }

    val currentCover = inspection
    val isLowRes = currentCover != null &&
        currentCover.origin == CoverOrigin.EMBEDDED &&
        MediaPriority.isLowResCover(currentCover.widthPx, currentCover.heightPx)
    val hasCoverOverride = currentCover?.origin == CoverOrigin.CUSTOM ||
        currentCover?.origin == CoverOrigin.ONLINE_SELECTED ||
        currentCover?.origin == CoverOrigin.ONLINE_FETCHED
    val hasLyricsOverride = lyricsDoc.source == LyricsSource.CUSTOM_LOCAL ||
        lyricsDoc.source == LyricsSource.ONLINE_SELECTED ||
        lyricsDoc.source == LyricsSource.ONLINE_FETCHED

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.textPrimary.copy(alpha = if (colors.isDark) 0.10f else 0.06f))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cover & Lyrics",
                        style = AcoustiQTypography.ScreenTitle.copy(fontSize = 21.sp, lineHeight = 25.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = target.titleOverride ?: track.title,
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Cover section
            CoverSheetHeading("Cover art")
            CoverSheetCard(colors.surface, colors.hairline) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CoverPreviewThumb(bytes = currentCover?.bytes, size = 58.dp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            val originLabel = when (currentCover?.origin) {
                                CoverOrigin.CUSTOM -> "Custom image selected"
                                CoverOrigin.ONLINE_SELECTED -> "Online cover active"
                                CoverOrigin.EMBEDDED -> if (isLowRes) "Low-res cover in file" else "Cover in file"
                                CoverOrigin.FOLDER -> "Folder cover image"
                                CoverOrigin.ONLINE_FETCHED -> "Auto-fetched online"
                                else -> "No cover found"
                            }
                            val subLabel = when {
                                currentCover == null -> "Checking..."
                                currentCover.widthPx > 0 && currentCover.heightPx > 0 ->
                                    "${currentCover.widthPx} × ${currentCover.heightPx} px"
                                currentCover.origin == CoverOrigin.CUSTOM -> "Saved permanently"
                                else -> "Pick your own or search online"
                            }
                            Text(
                                text = originLabel,
                                style = AcoustiQTypography.RowTitle.copy(fontSize = 14.5.sp),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = subLabel,
                                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val (badgeText, badgeColor) = when (currentCover?.origin) {
                            CoverOrigin.CUSTOM -> "Custom" to colors.suspiciousAmber
                            CoverOrigin.ONLINE_SELECTED -> "Online" to colors.accent
                            CoverOrigin.ONLINE_FETCHED -> "Online" to colors.accent
                            CoverOrigin.EMBEDDED -> if (isLowRes) "Low-res" to colors.suspiciousAmber else "Embedded" to colors.genuineEmerald
                            CoverOrigin.FOLDER -> "Folder" to colors.genuineEmerald
                            else -> "Missing" to colors.textSecondary
                        }
                        CoverStatusChip(badgeText, badgeColor)
                    }

                    if (isLowRes && !settings.expOfferHiResCovers) {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenExperimentalSettings() }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Turn on 'Offer higher-res cover replacements' in Settings -> Experimental to compare sharper matches.",
                                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp, lineHeight = 16.5.sp),
                                color = colors.accent,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    if (hasCoverOverride) {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            target.applyTracks.forEach { t ->
                                                MediaOverrideStore.clearCoverOverrides(context, t.id)
                                            }
                                        }
                                        pendingCover = null
                                        reloadTick++
                                        onMessage("Switched back to file cover")
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Use file cover",
                                style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "Switch back",
                                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
            }

            // Cover match compare card
            val matchCover = pendingCover
            if (matchCover != null) {
                val showAsLowResCompare = isLowRes && settings.expOfferHiResCovers
                CoverSheetHeading(
                    when {
                        currentCover?.origin == CoverOrigin.NONE -> "Cover found online"
                        showAsLowResCompare -> "Higher-res match available"
                        else -> "Online cover match"
                    },
                )
                CoverSheetCard(colors.surface, colors.hairline) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CoverCompareBox(
                                label = if (showAsLowResCompare) "Current cover" else "In your file",
                                meta = if (currentCover != null && currentCover.widthPx > 0) {
                                    "${currentCover.widthPx} × ${currentCover.heightPx} px"
                                } else {
                                    "No cover"
                                },
                                bytes = currentCover?.bytes,
                                modifier = Modifier.weight(1f),
                            )
                            CoverCompareBox(
                                label = "Online match",
                                meta = "${matchCover.match.widthPx} × ${matchCover.match.heightPx} px",
                                bytes = matchCover.bytes,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Text(
                            text = if (showAsLowResCompare) {
                                "Replacing keeps your original audio file untouched and saves the sharper cover in AcoustiQ."
                            } else {
                                "Saved permanently in AcoustiQ storage. Syncs to Player, Notification, Widget, and Car."
                            },
                            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp, lineHeight = 17.sp),
                            color = colors.textSecondary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CoverSheetPillButton(
                                text = "Keep current",
                                primary = false,
                                onClick = { pendingCover = null },
                                modifier = Modifier.weight(1f),
                            )
                            CoverSheetPillButton(
                                text = if (showAsLowResCompare) "Use sharper art" else "Save cover",
                                primary = true,
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            target.applyTracks.forEach { t ->
                                                // ONLINE_SELECTED overrides low-res embedded covers while keeping its Online label.
                                                MediaOverrideStore.saveCover(
                                                    context,
                                                    t.id,
                                                    matchCover.bytes,
                                                    StoredMediaOrigin.ONLINE_SELECTED,
                                                )
                                            }
                                            if (settings.expFillMissingInfo) {
                                                target.applyTracks.forEach { t ->
                                                    library.saveBlankTagOverrides(
                                                        trackId = t.id,
                                                        album = matchCover.match.matchedAlbum,
                                                        albumArtist = matchCover.match.matchedAlbumArtist,
                                                        genre = matchCover.match.matchedGenre,
                                                        year = matchCover.match.matchedYear,
                                                        trackNumber = matchCover.match.matchedTrackNumber,
                                                    )
                                                }
                                            }
                                        }
                                        pendingCover = null
                                        coverSearchNote = null
                                        reloadTick++
                                        onMessage(if (target.isAlbumMode) "Online album cover active" else "Online cover active")
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CoverSheetPillButton(
                    text = "Pick my own",
                    primary = false,
                    onClick = { imagePicker.launch("image/*") },
                    modifier = Modifier.weight(1f),
                )
                CoverSheetPillButton(
                    text = if (isSearchingCover) "Searching..." else "Search cover",
                    primary = true,
                    enabled = !isSearchingCover,
                    onClick = {
                        if (!settings.onlineMediaEnabled) pendingOnlineNoticeFor = PendingSearchKind.COVER
                        else runCoverSearch()
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            if (coverSearchNote != null) {
                Text(
                    text = coverSearchNote.orEmpty(),
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            // Lyrics section (single track mode)
            if (!target.isAlbumMode) {
                CoverSheetHeading("Lyrics")
                CoverSheetCard(colors.surface, colors.hairline) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                val title = when (lyricsDoc) {
                                    is LyricsDocument.Synced -> "Synced lyrics"
                                    is LyricsDocument.Unsynced -> "Plain lyrics"
                                    is LyricsDocument.Empty -> "No lyrics"
                                }
                                val sub = when (lyricsDoc.source) {
                                    LyricsSource.CUSTOM_LOCAL -> "Custom file · Saved permanently"
                                    LyricsSource.ONLINE_SELECTED -> "Online · Active override"
                                    LyricsSource.ONLINE_FETCHED -> "Online · Auto-fetched"
                                    LyricsSource.NONE -> "Pick a .lrc file or search lyrics online"
                                    else -> lyricsDoc.sourceLabel
                                }
                                Text(
                                    text = title,
                                    style = AcoustiQTypography.RowTitle.copy(fontSize = 14.5.sp),
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = sub,
                                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                                    color = colors.textSecondary,
                                )
                            }
                            val (lBadge, lColor) = when (lyricsDoc.source) {
                                LyricsSource.CUSTOM_LOCAL -> "Custom" to colors.suspiciousAmber
                                LyricsSource.ONLINE_SELECTED -> "Online" to colors.accent
                                LyricsSource.ONLINE_FETCHED -> "Online" to colors.accent
                                LyricsSource.NONE -> "None" to colors.textSecondary
                                else -> "File" to colors.genuineEmerald
                            }
                            CoverStatusChip(lBadge, lColor)
                        }

                        if (hasLyricsOverride) {
                            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        scope.launch {
                                            withContext(Dispatchers.IO) {
                                                MediaOverrideStore.clearLyricsOverrides(context, track.id)
                                            }
                                            reloadTick++
                                            onMessage("Switched back to file lyrics")
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Use file lyrics",
                                    style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = "Switch back",
                                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CoverSheetPillButton(
                        text = "Pick .lrc",
                        primary = false,
                        onClick = { lrcPicker.launch(arrayOf("text/*", "application/octet-stream")) },
                        modifier = Modifier.weight(1f),
                    )
                    CoverSheetPillButton(
                        text = if (isSearchingLyrics) "Searching..." else "Search lyrics",
                        primary = true,
                        enabled = !isSearchingLyrics,
                        onClick = {
                            if (!settings.onlineMediaEnabled) pendingOnlineNoticeFor = PendingSearchKind.LYRICS
                            else runLyricsSearch()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                if (lyricsSearchNote != null) {
                    Text(
                        text = lyricsSearchNote.orEmpty(),
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

                if (lyricsResults.isNotEmpty()) {
                    CoverSheetHeading("Lyrics found (${lyricsResults.size})")
                    CoverSheetCard(colors.surface, colors.hairline) {
                        lyricsResults.forEachIndexed { idx, match ->
                            if (idx > 0) HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                            LyricsMatchResultRow(
                                match = match,
                                isBestMatch = OnlineLookupParsers.isBestLyricsMatch(
                                    results = lyricsResults,
                                    index = idx,
                                    targetDurationMs = track.durationMs,
                                ),
                                onPreview = { previewLyrics = match },
                                onUse = { saveSelectedLyrics(match) },
                            )
                        }
                    }
                }
            }

            // Experimental filename-to-tag guesser entry
            if (settings.expFilenameTagGuesser && !target.isAlbumMode && guessedTags != null && !guessedTags.isEmpty) {
                CoverSheetHeading("Experimental helper")
                CoverSheetCard(colors.surface, colors.hairline) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showGuessPreview = true }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Fill blank tags from filename",
                                style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "Preview guessed info before saving to app database",
                                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                                color = colors.textSecondary,
                            )
                        }
                        CoverStatusChip("Preview", colors.accent)
                    }
                }
            }

            if (hasTagOverride) {
                CoverSheetPillButton(
                    text = "Reset tags to file info",
                    primary = false,
                    onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                target.applyTracks.forEach { t -> library.clearTagOverrides(t.id) }
                            }
                            reloadTick++
                            onMessage("Tags reset to file info")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Text(
                text = "Your original audio files are never modified. Changes are stored only inside AcoustiQ.",
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    previewLyrics?.let { match ->
        LyricsPreviewDialog(
            match = match,
            onUse = { saveSelectedLyrics(match) },
            onDismiss = { previewLyrics = null },
        )
    }

    pendingCropUri?.let { uri ->
        ImageCropperDialog(
            sourceUri = uri,
            title = "Crop cover image",
            circleGuide = false,
            onCropped = { croppedUri ->
                pendingCropUri = null
                scope.launch {
                    val saved = withContext(Dispatchers.IO) {
                        val file = croppedUri.path?.let(::File)
                        val bytes = file?.takeIf { it.isFile }?.readBytes() ?: return@withContext false
                        target.applyTracks.forEach { t ->
                            MediaOverrideStore.saveCover(context, t.id, bytes, StoredMediaOrigin.CUSTOM)
                        }
                        file.delete()
                        true
                    }
                    if (saved) {
                        pendingCover = null
                        coverSearchNote = null
                        reloadTick++
                        onMessage(if (target.isAlbumMode) "Custom album cover saved" else "Custom cover saved")
                    } else {
                        onMessage("Could not save cropped image")
                    }
                }
            },
            onDismiss = { pendingCropUri = null },
        )
    }

    pendingOnlineNoticeFor?.let { kind ->
        AlertDialog(
            onDismissRequest = { pendingOnlineNoticeFor = null },
            containerColor = colors.surface,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text("Turn on online lookup?", style = AcoustiQTypography.RowTitle.copy(fontSize = 17.sp), color = colors.textPrimary)
            },
            text = {
                Text(
                    "Fetching artwork and lyrics uses the internet and temporarily steps outside offline mode.",
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 13.5.sp, lineHeight = 20.sp),
                    color = colors.textSecondary,
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingOnlineNoticeFor = null }) {
                    Text("Stay offline", color = colors.textSecondary)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val next = kind
                        pendingOnlineNoticeFor = null
                        onEnableOnlineMedia()
                        if (next == PendingSearchKind.COVER) runCoverSearch() else runLyricsSearch()
                    },
                ) {
                    Text("Enable", color = colors.accent, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }

    if (showGuessPreview && guessedTags != null) {
        AlertDialog(
            onDismissRequest = { showGuessPreview = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text("Apply guessed info?", style = AcoustiQTypography.RowTitle.copy(fontSize = 17.sp), color = colors.textPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Only blank fields will be filled in AcoustiQ's database. Your audio file stays untouched.",
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp),
                        color = colors.textSecondary,
                    )
                    guessedTags.title?.let { CoverGuessLine("Title", it) }
                    guessedTags.artist?.let { CoverGuessLine("Artist", it) }
                    guessedTags.album?.let { CoverGuessLine("Album", it) }
                    guessedTags.trackNumber?.let { CoverGuessLine("Track", it.toString()) }
                }
            },
            dismissButton = {
                TextButton(onClick = { showGuessPreview = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showGuessPreview = false
                        scope.launch {
                            library.saveBlankTagOverrides(
                                trackId = track.id,
                                title = guessedTags.title,
                                artist = guessedTags.artist,
                                album = guessedTags.album,
                                trackNumber = guessedTags.trackNumber ?: 0,
                            )
                            reloadTick++
                            onMessage("Blank fields filled from filename")
                        }
                    },
                ) {
                    Text("Apply", color = colors.accent, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}
