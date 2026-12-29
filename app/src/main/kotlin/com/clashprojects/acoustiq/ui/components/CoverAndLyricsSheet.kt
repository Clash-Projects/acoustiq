package com.clashprojects.acoustiq.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.MusicNote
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.clashprojects.acoustiq.online.OnlineMediaCoordinator
import com.clashprojects.acoustiq.online.StoredMediaOrigin
import com.clashprojects.acoustiq.settings.AppSettingsState
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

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

/**
 * Full-screen flat sheet for inspecting, picking, fetching, or resetting cover art and lyrics.
 * Never modifies original audio files; all saved changes live inside `filesDir` or DB overrides.
 */
@Composable
fun CoverAndLyricsSheet(
    target: CoverAndLyricsTarget,
    settings: AppSettingsState,
    onEnableOnlineMedia: () -> Unit,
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
    var pendingLyrics by remember { mutableStateOf<OnlineLyricsMatch?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var searchNote by remember { mutableStateOf<String?>(null) }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var showOnlineNotice by remember { mutableStateOf(false) }
    var showGuessPreview by remember { mutableStateOf(false) }

    BackHandler(enabled = overlayActive, onBack = onDismiss)

    LaunchedEffect(track.id, reloadTick) {
        inspection = TrackArtworkLoader.inspectCover(context, track)
        lyricsDoc = ContainerLyricsReader.loadForTrack(context, track)
        hasTagOverride = library.hasTagOverride(track.id)
    }

    val guessedTags = remember(track.id, track.title, track.artist, track.album, track.trackNumber, settings.expFilenameTagGuesser) {
        if (settings.expFilenameTagGuesser) FilenameTagGuesser.guessForTrack(track) else null
    }

    fun runOnlineLookup() {
        scope.launch {
            isSearching = true
            searchNote = null
            val coverResult = OnlineMediaCoordinator.searchCoverInteractive(
                context = context,
                track = track,
                wifiOnly = settings.onlineWifiOnly,
            )
            val lyricsResult = if (!target.isAlbumMode) {
                OnlineMediaCoordinator.searchLyricsInteractive(
                    context = context,
                    track = track,
                    wifiOnly = settings.onlineWifiOnly,
                )
            } else {
                null
            }
            isSearching = false
            pendingCover = coverResult
            pendingLyrics = lyricsResult
            if (coverResult == null && lyricsResult == null) {
                searchNote = "No matching cover or lyrics found"
            }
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

            // Cover status summary
            SectionHeading("Cover art")
            FlatCard(colors.surface, colors.hairline) {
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
                            CoverOrigin.EMBEDDED -> if (isLowRes) "Low-res cover in file" else "Cover in file"
                            CoverOrigin.FOLDER -> "Folder cover image"
                            CoverOrigin.ONLINE_FETCHED -> "Auto-fetched cover"
                            else -> "No cover found"
                        }
                        val subLabel = when {
                            currentCover == null -> "Checking..."
                            currentCover.origin == CoverOrigin.CUSTOM -> "Saved permanently · Locked"
                            currentCover.widthPx > 0 && currentCover.heightPx > 0 ->
                                "${currentCover.widthPx} × ${currentCover.heightPx} px"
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
                    val badgeText = when {
                        currentCover?.origin == CoverOrigin.CUSTOM -> "Custom"
                        currentCover?.origin == CoverOrigin.EMBEDDED && isLowRes -> "Low-res"
                        currentCover?.origin == CoverOrigin.EMBEDDED -> "Kept"
                        currentCover?.origin == CoverOrigin.ONLINE_FETCHED -> "Saved"
                        else -> "Missing"
                    }
                    val badgeColor = when {
                        currentCover?.origin == CoverOrigin.CUSTOM -> colors.suspiciousAmber
                        currentCover?.origin == CoverOrigin.EMBEDDED && !isLowRes -> colors.genuineEmerald
                        currentCover?.origin == CoverOrigin.ONLINE_FETCHED -> colors.accent
                        else -> colors.textSecondary
                    }
                    StatusChip(badgeText, badgeColor)
                }
            }

            // Online match comparison card (Case A missing or Case B low-res suggestion)
            val matchCover = pendingCover
            if (matchCover != null) {
                val showAsLowResCompare = isLowRes && settings.expOfferHiResCovers
                val cardHeading = when {
                    currentCover?.origin == CoverOrigin.NONE -> "Found online"
                    showAsLowResCompare -> "Higher-res match available"
                    else -> "Online match"
                }
                SectionHeading(cardHeading)
                FlatCard(colors.surface, colors.hairline) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CompareBox(
                                label = if (showAsLowResCompare) "Current cover" else "In your file",
                                meta = if (currentCover != null && currentCover.widthPx > 0) {
                                    "${currentCover.widthPx} × ${currentCover.heightPx} px"
                                } else {
                                    "No cover"
                                },
                                bytes = currentCover?.bytes,
                                modifier = Modifier.weight(1f),
                            )
                            CompareBox(
                                label = "Online match",
                                meta = "${matchCover.match.widthPx} × ${matchCover.match.heightPx} px",
                                bytes = matchCover.bytes,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Text(
                            text = if (showAsLowResCompare) {
                                "Kept your original by default. Replace only if the match looks right."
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
                            PillActionButton(
                                text = "Keep current",
                                primary = false,
                                onClick = { pendingCover = null },
                                modifier = Modifier.weight(1f),
                            )
                            PillActionButton(
                                text = if (showAsLowResCompare) "Use sharper art" else "Save cover",
                                primary = true,
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            target.applyTracks.forEach { t ->
                                                MediaOverrideStore.saveCover(context, t.id, matchCover.bytes, StoredMediaOrigin.ONLINE_FETCHED)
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
                                        reloadTick++
                                        onMessage(if (target.isAlbumMode) "Album cover saved" else "Cover saved")
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // Cover actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PillActionButton(
                    text = "Pick my own",
                    primary = false,
                    onClick = { imagePicker.launch("image/*") },
                    modifier = Modifier.weight(1f),
                )
                PillActionButton(
                    text = if (isSearching) "Searching..." else "Search online",
                    primary = true,
                    enabled = !isSearching,
                    onClick = {
                        if (!settings.onlineMediaEnabled) showOnlineNotice = true else runOnlineLookup()
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            if (searchNote != null) {
                Text(
                    text = searchNote.orEmpty(),
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            // Lyrics section (single track mode)
            if (!target.isAlbumMode) {
                SectionHeading("Lyrics")
                FlatCard(colors.surface, colors.hairline) {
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
                                    LyricsSource.ONLINE_FETCHED -> "Saved locally for offline play"
                                    LyricsSource.NONE -> "Pick a .lrc file or search online"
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
                            PillActionButton(
                                text = "Pick .lrc",
                                primary = false,
                                onClick = { lrcPicker.launch(arrayOf("text/*", "application/octet-stream")) },
                            )
                        }
                        val foundLyrics = pendingLyrics
                        if (foundLyrics != null) {
                            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (foundLyrics.synced) "Synced match found" else "Plain text match found",
                                        style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
                                        color = colors.textPrimary,
                                    )
                                    val deltaText = foundLyrics.deltaSeconds?.let {
                                        String.format(Locale.US, "Within %.1f s of track length", it)
                                    } ?: "Ready to save offline"
                                    Text(
                                        text = deltaText,
                                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                                        color = colors.textSecondary,
                                    )
                                }
                                PillActionButton(
                                    text = "Save",
                                    primary = true,
                                    onClick = {
                                        scope.launch {
                                            withContext(Dispatchers.IO) {
                                                MediaOverrideStore.saveLyrics(
                                                    context,
                                                    track.id,
                                                    foundLyrics.text,
                                                    StoredMediaOrigin.ONLINE_FETCHED,
                                                )
                                            }
                                            pendingLyrics = null
                                            reloadTick++
                                            onMessage("Lyrics saved")
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Experimental offline filename-to-tag guesser entry
            if (settings.expFilenameTagGuesser && !target.isAlbumMode && guessedTags != null && !guessedTags.isEmpty) {
                SectionHeading("Experimental helper")
                FlatCard(colors.surface, colors.hairline) {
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
                        StatusChip("Preview", colors.accent)
                    }
                }
            }

            // Reset to file info
            val hasOverrides = currentCover?.origin == CoverOrigin.CUSTOM ||
                currentCover?.origin == CoverOrigin.ONLINE_FETCHED ||
                lyricsDoc.source == LyricsSource.CUSTOM_LOCAL ||
                lyricsDoc.source == LyricsSource.ONLINE_FETCHED ||
                hasTagOverride
            if (hasOverrides) {
                PillActionButton(
                    text = "Reset to file info",
                    primary = false,
                    onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                target.applyTracks.forEach { t ->
                                    MediaOverrideStore.clearCoverOverrides(context, t.id)
                                    MediaOverrideStore.clearLyricsOverrides(context, t.id)
                                    library.clearTagOverrides(t.id)
                                }
                            }
                            reloadTick++
                            onMessage("Reset to original file info")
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

    if (showOnlineNotice) {
        AlertDialog(
            onDismissRequest = { showOnlineNotice = false },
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
                TextButton(onClick = { showOnlineNotice = false }) {
                    Text("Stay offline", color = colors.textSecondary)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showOnlineNotice = false
                        onEnableOnlineMedia()
                        runOnlineLookup()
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
                    guessedTags.title?.let { GuessLine("Title", it) }
                    guessedTags.artist?.let { GuessLine("Artist", it) }
                    guessedTags.album?.let { GuessLine("Album", it) }
                    guessedTags.trackNumber?.let { GuessLine("Track", it.toString()) }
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

@Composable
private fun SectionHeading(text: String) {
    val colors = LocalAcoustiQColors.current
    Text(
        text = text,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = colors.textSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
}

@Composable
private fun FlatCard(bg: Color, border: Color, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(0.5.dp, border, RoundedCornerShape(18.dp)),
    ) {
        content()
    }
}

@Composable
private fun StatusChip(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(text = text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
    }
}

@Composable
private fun CoverPreviewThumb(bytes: ByteArray?, size: androidx.compose.ui.unit.Dp) {
    val colors = LocalAcoustiQColors.current
    val bitmap = remember(bytes) {
        bytes?.let {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            runCatching { BitmapFactory.decodeByteArray(it, 0, it.size, opts)?.asImageBitmap() }.getOrNull()
        }
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceElevated)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = colors.textSecondary.copy(alpha = 0.65f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun CompareBox(label: String, meta: String, bytes: ByteArray?, modifier: Modifier = Modifier) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceElevated)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(12.dp))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CoverPreviewThumb(bytes = bytes, size = 68.dp)
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
        Text(
            text = meta,
            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.sp, fontFeatureSettings = "tnum"),
            color = colors.textSecondary,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PillActionButton(
    text: String,
    primary: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val bg = if (primary) colors.textPrimary else colors.textPrimary.copy(alpha = if (colors.isDark) 0.08f else 0.06f)
    val fg = if (primary) colors.canvas else colors.textPrimary
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (enabled) bg else bg.copy(alpha = 0.45f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) fg else fg.copy(alpha = 0.5f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GuessLine(label: String, value: String) {
    val colors = LocalAcoustiQColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = "$label:", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
        Text(text = value, fontSize = 12.5.sp, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
