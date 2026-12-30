package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.library.AlbumSummary
import com.clashprojects.acoustiq.library.ArtistProfile
import com.clashprojects.acoustiq.library.ArtistSummary
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.GenreSummary
import com.clashprojects.acoustiq.library.ListeningStats
import com.clashprojects.acoustiq.ui.chrome.formatTotalTime
import com.clashprojects.acoustiq.ui.components.CoverArt
import com.clashprojects.acoustiq.ui.components.CoverTile
import com.clashprojects.acoustiq.ui.components.DetailBarHeight
import com.clashprojects.acoustiq.ui.components.DetailScaffold
import com.clashprojects.acoustiq.ui.components.SectionTitle
import com.clashprojects.acoustiq.ui.components.TrackListRow
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

/** What was listened to most, counted on this device only. */
@Composable
fun StatsScreen(
    stats: ListeningStats,
    artistProfiles: Map<String, ArtistProfile>,
    listState: LazyListState,
    currentTrackId: Long?,
    isPlaying: Boolean,
    topInset: Dp,
    onBack: () -> Unit,
    onOpenArtist: (ArtistSummary) -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit,
    onAlbumHold: (AlbumSummary) -> Unit,
    onOpenGenre: (GenreSummary) -> Unit,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    DetailScaffold(
        title = "Your Stats",
        listState = listState,
        topInset = topInset,
        onBack = onBack,
        titleRevealOffset = 40.dp,
    ) {
        item(key = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = topInset + DetailBarHeight),
            ) {
                Text(text = "Your Stats", style = AcoustiQTypography.ScreenTitle, color = colors.textPrimary)
                Text(
                    text = "Counted on this device only",
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                )
                Text(
                    text = formatTotalTime(stats.listenedMs),
                    style = AcoustiQTypography.ScreenTitle.copy(fontSize = 46.sp, lineHeight = 52.sp),
                    color = colors.accent,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 22.dp),
                )
                Text(
                    text = "${countLabel(stats.plays, "play")} · ${countLabel(stats.tracksPlayed, "track")} heard",
                    style = AcoustiQTypography.RowTitle,
                    color = colors.textPrimary,
                )
            }
        }
        if (stats.topArtists.isNotEmpty()) {
            item(key = "artists") { SectionTitle(title = "Top Artists") }
            val most = stats.topArtists.first().listenedMs.toFloat()
            items(stats.topArtists, key = { "artist_${it.item.key}" }) { (artist, listenedMs) ->
                RankedBar(
                    title = artist.name,
                    value = formatTotalTime(listenedMs),
                    share = listenedMs / most,
                    onClick = { onOpenArtist(artist) },
                ) {
                    CoverArt(
                        model = rememberArtistImage(artist, artistProfiles[artist.key]),
                        contentDescription = null,
                        shape = CircleShape,
                        fallbackIcon = Icons.Rounded.Person,
                        modifier = Modifier.size(46.dp),
                    )
                }
            }
        }
        if (stats.topAlbums.isNotEmpty()) {
            item(key = "albums") {
                SectionTitle(title = "Top Albums")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(stats.topAlbums, key = { it.item.key }) { (album, listenedMs) ->
                        CoverTile(
                            title = album.title,
                            subtitle = album.albumArtist,
                            detail = formatTotalTime(listenedMs),
                            model = album.tracks.firstOrNull()?.toArtworkModel(),
                            onClick = { onOpenAlbum(album) },
                            onHold = { onAlbumHold(album) },
                            modifier = Modifier.width(148.dp),
                        )
                    }
                }
            }
        }
        if (stats.topTracks.isNotEmpty()) {
            item(key = "tracks") { SectionTitle(title = "Top Tracks") }
            val tracks = stats.topTracks.map { it.item }
            itemsIndexed(tracks, key = { _, t -> "track_${t.id}" }) { idx, track ->
                TrackListRow(
                    track = track,
                    subtitle = "${track.artist} · ${countLabel(track.playCount, "play")}",
                    isCurrentTrack = currentTrackId == track.id,
                    isPlaying = isPlaying,
                    onClick = { onPlayTracks(tracks, idx, false) },
                    onAnchoredOptionsClick = { rect -> onTrackOptions(track, rect) },
                    onHoldOptions = { onTrackOptions(track, null) },
                    showDivider = idx < tracks.lastIndex,
                )
            }
        }
        if (stats.topGenres.isNotEmpty()) {
            item(key = "genres") { SectionTitle(title = "Top Genres") }
            val most = stats.topGenres.first().listenedMs.toFloat()
            items(stats.topGenres, key = { "genre_${it.item.key}" }) { (genre, listenedMs) ->
                RankedBar(
                    title = genre.name,
                    value = formatTotalTime(listenedMs),
                    share = listenedMs / most,
                    onClick = { onOpenGenre(genre) },
                ) {
                    CoverArt(
                        model = genre.tracks.firstOrNull { it.hasCover }?.toArtworkModel(),
                        contentDescription = null,
                        shape = RoundedCornerShape(10.dp),
                        fallbackIcon = Icons.Rounded.MusicNote,
                        modifier = Modifier.size(46.dp),
                    )
                }
            }
        }
    }
}

/** Ranked entry with a bar for its share of the first place. */
@Composable
private fun RankedBar(
    title: String,
    value: String,
    share: Float,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading()
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = AcoustiQTypography.RowTitle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(text = value, style = AcoustiQTypography.MonoBadge, color = colors.textSecondary, maxLines = 1)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceElevated),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(share.coerceIn(0.02f, 1f))
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                )
            }
        }
    }
}
