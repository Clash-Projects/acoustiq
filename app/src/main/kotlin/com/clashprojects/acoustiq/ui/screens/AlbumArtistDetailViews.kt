package com.clashprojects.acoustiq.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clashprojects.acoustiq.library.AlbumSummary
import com.clashprojects.acoustiq.library.ArtistProfile
import com.clashprojects.acoustiq.library.ArtistSummary
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.isHiRes
import com.clashprojects.acoustiq.online.MediaOverrideStore
import com.clashprojects.acoustiq.online.OnlineMediaCoordinator
import com.clashprojects.acoustiq.settings.AppSettingsState
import com.clashprojects.acoustiq.ui.chrome.formatTotalTime
import com.clashprojects.acoustiq.ui.components.ArtistArtworkModel
import com.clashprojects.acoustiq.ui.components.BarIconButton
import com.clashprojects.acoustiq.ui.components.CoverTile
import com.clashprojects.acoustiq.ui.components.DetailHero
import com.clashprojects.acoustiq.ui.components.DetailScaffold
import com.clashprojects.acoustiq.ui.components.SectionTitle
import com.clashprojects.acoustiq.ui.components.TrackListRow
import com.clashprojects.acoustiq.ui.components.rememberCoverTint
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

@Composable
fun AlbumDetailView(
    album: AlbumSummary,
    listState: LazyListState,
    currentTrackId: Long?,
    isPlaying: Boolean,
    topInset: Dp,
    onBack: () -> Unit,
    onOpenArtist: () -> Unit,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
) {
    val cover = remember(album) { (album.tracks.firstOrNull { it.hasCover } ?: album.tracks.firstOrNull())?.toArtworkModel() }
    val hasDiscs = remember(album) { album.tracks.distinctBy { it.discNumber }.size > 1 }
    // Files without a track number still get a position.
    val numbered = remember(album) { album.tracks.all { it.trackNumber > 0 } }

    DetailScaffold(
        title = album.title,
        listState = listState,
        topInset = topInset,
        onBack = onBack,
        tint = rememberCoverTint(cover),
    ) {
        item(key = "hero") {
            DetailHero(
                title = album.title,
                subtitle = album.albumArtist,
                onSubtitleClick = onOpenArtist,
                facts = albumFacts(album),
                model = cover,
                topInset = topInset,
                listState = listState,
                onPlay = { onPlayTracks(album.tracks, 0, false) },
                onShuffle = { onPlayTracks(album.tracks, -1, true) },
            )
        }
        album.tracks.forEachIndexed { idx, track ->
            if (hasDiscs && (idx == 0 || album.tracks[idx - 1].discNumber != track.discNumber)) {
                item(key = "disc_${track.discNumber}") { SectionTitle(title = "Disc ${track.discNumber}") }
            }
            item(key = track.id) {
                TrackListRow(
                    track = track,
                    leadingNumber = if (numbered) track.trackNumber else idx + 1,
                    subtitle = track.artist,
                    isCurrentTrack = currentTrackId == track.id,
                    isPlaying = isPlaying,
                    onClick = { onPlayTracks(album.tracks, idx, false) },
                    onAnchoredOptionsClick = { rect -> onTrackOptions(track, rect) },
                    onHoldOptions = { onTrackOptions(track, null) },
                    showDivider = idx < album.tracks.lastIndex,
                )
            }
        }
    }
}

private fun albumFacts(album: AlbumSummary): String = listOfNotNull(
    album.tracks.firstOrNull { it.year > 0 }?.year?.toString(),
    countLabel(album.trackCount, "track"),
    formatTotalTime(album.totalDurationMs),
    album.tracks.filter { it.isHiRes }.maxByOrNull { it.sampleRate }?.let { "${it.bitDepth}/${it.sampleRate / 1000}k" },
).joinToString(" · ")

/** "1 track", "3 tracks". */
internal fun countLabel(count: Int, noun: String): String = "$count $noun" + if (count == 1) "" else "s"

@Composable
fun ArtistDetailView(
    artist: ArtistSummary,
    profile: ArtistProfile? = null,
    listState: LazyListState,
    currentTrackId: Long?,
    isPlaying: Boolean,
    topInset: Dp,
    onBack: () -> Unit,
    onSaveProfile: (customImageUri: String?, bio: String) -> Unit = { _, _ -> },
    settings: AppSettingsState = AppSettingsState(),
    onEnableOnlineMedia: () -> Unit = {},
    onOpenAlbum: (AlbumSummary) -> Unit,
    onAlbumHold: (AlbumSummary) -> Unit,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalAcoustiQColors.current
    var showEditArtistDialog by remember { mutableStateOf(false) }
    val artistRevs by MediaOverrideStore.artistRevisions.collectAsStateWithLifecycle()
    val artistRev = artistRevs[artist.key] ?: 0
    val image: Any? = rememberArtistImage(artist, profile)
    val userBio = profile?.bio.orEmpty().trim()
    val onlineBio = remember(artist.key, artistRev) {
        MediaOverrideStore.readOnlineArtistBio(context, artist.key).orEmpty()
    }
    val hasOnlinePhoto = remember(artist.key, artistRev) {
        MediaOverrideStore.existingOnlineArtistPhoto(context, artist.key) != null
    }
    val displayBio = userBio.ifBlank { onlineBio }
    var bioExpanded by remember(artist.key) { mutableStateOf(false) }
    var bioCanExpand by remember(artist.key, displayBio) { mutableStateOf(false) }

    LaunchedEffect(artist.key, settings.onlineMediaEnabled, settings.expFetchArtistProfiles, settings.onlineWifiOnly) {
        if (settings.onlineMediaEnabled && settings.expFetchArtistProfiles) {
            OnlineMediaCoordinator.fetchArtistExtrasIfAllowed(
                context = context,
                artistKey = artist.key,
                artistName = artist.name,
                hasUserPhoto = !profile?.customImageUri.isNullOrBlank(),
                hasUserBio = userBio.isNotBlank(),
                settings = settings,
            )
        }
    }

    DetailScaffold(
        title = artist.name,
        listState = listState,
        topInset = topInset,
        onBack = onBack,
        tint = rememberCoverTint(image),
        trailing = {
            BarIconButton(Icons.Rounded.Edit, "Edit artist profile", onClick = { showEditArtistDialog = true })
        },
    ) {
        item(key = "hero") {
            DetailHero(
                title = artist.name,
                facts = "${countLabel(artist.albumCount, "album")} · ${countLabel(artist.trackCount, "track")}",
                model = image,
                circular = true,
                fallbackIcon = Icons.Rounded.Person,
                topInset = topInset,
                listState = listState,
                onCoverClick = { showEditArtistDialog = true },
                onPlay = { onPlayTracks(artist.tracks, 0, false) },
                onShuffle = { onPlayTracks(artist.tracks, -1, true) },
            )
        }
        if (displayBio.isNotBlank()) {
            item(key = "bio") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface)
                        .then(
                            if (bioCanExpand || bioExpanded) {
                                Modifier.clickable { bioExpanded = !bioExpanded }
                            } else {
                                Modifier
                            },
                        )
                        .animateContentSize()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "About",
                            style = AcoustiQTypography.RowSubtitle.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.2.sp,
                            ),
                            color = colors.textSecondary,
                        )
                        if (bioCanExpand || bioExpanded) {
                            Text(
                                text = if (bioExpanded) "Less" else "More",
                                style = AcoustiQTypography.RowSubtitle.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = colors.accent,
                            )
                        }
                    }
                    Text(
                        text = displayBio,
                        style = AcoustiQTypography.RowSubtitle.copy(
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp,
                        ),
                        color = colors.textPrimary.copy(alpha = 0.88f),
                        maxLines = if (bioExpanded) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { result ->
                            if (!bioExpanded) bioCanExpand = result.hasVisualOverflow
                        },
                    )
                }
            }
        }
        if (artist.albums.isNotEmpty()) {
            item(key = "albums") {
                SectionTitle(title = "Albums")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(artist.albums, key = { it.key }) { album ->
                        CoverTile(
                            title = album.title,
                            subtitle = countLabel(album.trackCount, "track"),
                            model = album.tracks.firstOrNull()?.toArtworkModel(),
                            onClick = { onOpenAlbum(album) },
                            onHold = { onAlbumHold(album) },
                            modifier = Modifier.width(148.dp),
                        )
                    }
                }
            }
        }
        item(key = "tracks") { SectionTitle(title = "Tracks") }
        itemsIndexed(artist.tracks, key = { _, t -> t.id }) { idx, track ->
            TrackListRow(
                track = track,
                subtitle = track.album,
                isCurrentTrack = currentTrackId == track.id,
                isPlaying = isPlaying,
                onClick = { onPlayTracks(artist.tracks, idx, false) },
                onAnchoredOptionsClick = { rect -> onTrackOptions(track, rect) },
                onHoldOptions = { onTrackOptions(track, null) },
                showDivider = idx < artist.tracks.lastIndex,
            )
        }
    }

    if (showEditArtistDialog) {
        EditArtistProfileDialog(
            artistKey = artist.key,
            artistName = artist.name,
            initialImageUri = profile?.customImageUri,
            onlinePhotoFile = if (hasOnlinePhoto) MediaOverrideStore.existingOnlineArtistPhoto(context, artist.key) else null,
            initialBio = profile?.bio.orEmpty(),
            onlineBio = onlineBio,
            onlineMediaEnabled = settings.onlineMediaEnabled,
            wifiOnly = settings.onlineWifiOnly,
            onEnableOnlineMedia = onEnableOnlineMedia,
            onSave = onSaveProfile,
            onDismiss = { showEditArtistDialog = false },
        )
    }
}

/** User-picked photo, then online-fetched artist photo, else an album cover of the artist. */
internal fun artistImage(artist: ArtistSummary, profile: ArtistProfile?): Any? =
    profile?.customImageUri?.takeIf { it.isNotBlank() }
        ?: artist.tracks.firstOrNull { it.hasCover }?.toArtworkModel()

/** Reactive version of [artistImage] that picks up online-fetched artist photos live. */
@Composable
internal fun rememberArtistImage(artist: ArtistSummary, profile: ArtistProfile?): Any? {
    val context = LocalContext.current
    val artistRevs by MediaOverrideStore.artistRevisions.collectAsStateWithLifecycle()
    val rev = artistRevs[artist.key] ?: 0
    val fallbackTrackId = artist.tracks.firstOrNull { it.hasCover }?.id
    return remember(artist.key, profile?.customImageUri, fallbackTrackId, rev) {
        val custom = profile?.customImageUri?.takeIf { it.isNotBlank() }
        if (custom != null) return@remember custom
        val onlineFile = MediaOverrideStore.existingOnlineArtistPhoto(context, artist.key)
        if (onlineFile != null) {
            ArtistArtworkModel(file = onlineFile, artistKey = artist.key, revision = rev)
        } else {
            artist.tracks.firstOrNull { it.hasCover }?.toArtworkModel()
        }
    }
}
