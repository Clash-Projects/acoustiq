package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.clashprojects.acoustiq.library.AlbumSummary
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.LibraryOrganizer
import com.clashprojects.acoustiq.library.OfflineRecommendationEngine
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.playback.SignalPathVerdict
import com.clashprojects.acoustiq.ui.chrome.bottomChromePadding
import com.clashprojects.acoustiq.ui.components.TrackArtworkLoader
import com.clashprojects.acoustiq.ui.components.TrackListRow
import com.clashprojects.acoustiq.ui.components.horizontalMouseWheelScroll
import com.clashprojects.acoustiq.ui.components.onSecondaryClick
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.LocalWindowWidthClass

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    controller: PlaybackController,
    tracks: List<AudioTrack>,
    listState: LazyListState,
    currentTrack: AudioTrack?,
    isPlaying: Boolean,
    hasAudioPermission: Boolean,
    topInset: Dp,
    onOpenSignalPath: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenLikedSongs: () -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit,
    onAlbumHold: (AlbumSummary) -> Unit = {},
    onScanOrGrant: () -> Unit,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val widthClass = LocalWindowWidthClass.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val imageLoader = remember(context) { TrackArtworkLoader.get(context) }
    val quickPicksRowState = rememberLazyListState()
    val recentAlbumsRowState = rememberLazyListState()
    val forgottenGemsRowState = rememberLazyListState()

    val activeOutput by controller.activeOutput.collectAsStateWithLifecycle()
    val signalPath by controller.signalPath.collectAsStateWithLifecycle()

    val albums = remember(tracks) { LibraryOrganizer.buildAlbums(tracks) }
    val likedTracks = remember(tracks) { tracks.filter { it.isLiked } }
    // Session-stable Home feed: rebuild only when library track membership changes,
    // never mutating or removing visible items mid-session on play/history updates.
    val feedTrackIds = remember(tracks) { tracks.map { it.id } }
    val mixFeed = remember(feedTrackIds) {
        OfflineRecommendationEngine.buildHomeFeed(tracks, currentTrack = null)
    }
    val lastSessionTrack = remember(tracks) {
        tracks.filter { it.lastPlayedAtMs > 0L }.maxByOrNull { it.lastPlayedAtMs }
    }
    val recentAlbums = remember(albums) {
        albums.sortedByDescending { album -> album.tracks.maxOfOrNull { it.dateModified } ?: 0L }.take(10)
    }
    val recentTracks = remember(tracks) {
        tracks.sortedByDescending { it.dateModified }.take(10)
    }

    val cardSize = if (widthClass.isTabletOrWide) 152.dp else 134.dp
    val quickPickColumns = remember(mixFeed.quickPicks) {
        mixFeed.quickPicks.chunked(3)
    }
    val quickPickColumnWidth = if (widthClass.isTabletOrWide) 280.dp else 252.dp

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topInset, bottom = bottomChromePadding),
    ) {
        // Editorial header (pure music library summary; show DAC chip only when external USB DAC is attached)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 72.dp, top = 12.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Home",
                    style = AcoustiQTypography.ScreenTitle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val albumWord = if (albums.size == 1) "album" else "albums"
                    val trackWord = if (tracks.size == 1) "track" else "tracks"
                    Text(
                        text = "${tracks.size} $trackWord · ${albums.size} $albumWord",
                        style = AcoustiQTypography.RowSubtitle,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (signalPath.verdict == SignalPathVerdict.BIT_PERFECT) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.genuineEmerald.copy(alpha = 0.14f))
                                .clickable(onClick = onOpenSignalPath)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Usb,
                                contentDescription = null,
                                tint = colors.genuineEmerald,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = activeOutput.label,
                                style = AcoustiQTypography.MonoBadge,
                                color = colors.genuineEmerald,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Continue Listening ONLY on cold-start when Mini-Player is absent (never duplicate Mini-Player)
        if (currentTrack == null && lastSessionTrack != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface)
                        .clickable {
                            onPlayTracks(listOf(lastSessionTrack), 0, false)
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Album,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                        AsyncImage(
                            model = lastSessionTrack.toArtworkModel(),
                            imageLoader = imageLoader,
                            contentDescription = lastSessionTrack.album,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Resume",
                            style = AcoustiQTypography.RowSubtitle.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = colors.accent,
                        )
                        Text(
                            text = lastSessionTrack.title,
                            style = AcoustiQTypography.RowTitle,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = lastSessionTrack.artist,
                            style = AcoustiQTypography.RowSubtitle,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.accent)
                            .clickable { onPlayTracks(listOf(lastSessionTrack), 0, false) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Resume",
                            tint = colors.onAccent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }

        if (tracks.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = if (hasAudioPermission) "No indexed tracks" else "Audio storage permission required",
                        style = AcoustiQTypography.RowTitle,
                        color = colors.textPrimary,
                    )
                    Button(
                        onClick = onScanOrGrant,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent,
                        ),
                    ) {
                        Text(
                            text = if (hasAudioPermission) "Scan Library" else "Grant Permission",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        } else {
            // Quick Access Tiles (Liked · Daily Mix)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickAccessTile(
                        icon = Icons.Rounded.Favorite,
                        title = "Liked",
                        subtitle = "${likedTracks.size}",
                        accentTint = colors.fakeCoral,
                        onClick = onOpenLikedSongs,
                        modifier = Modifier.weight(1f),
                    )
                    val dailyMixTracks = mixFeed.dailyMix.ifEmpty { mixFeed.quickPicks }
                    QuickAccessTile(
                        icon = Icons.Rounded.Shuffle,
                        title = "Daily Mix",
                        subtitle = "${dailyMixTracks.size.coerceAtLeast(1)} picks",
                        accentTint = colors.accent,
                        onClick = {
                            val list = dailyMixTracks.ifEmpty { tracks }
                            onPlayTracks(list, -1, true)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Compact Quick Picks Song Shelf (3-row horizontal columns, distinct from album cards)
            if (quickPickColumns.isNotEmpty()) {
                item {
                    SectionHeading(title = "Quick Picks", modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
                    LazyRow(
                        state = quickPicksRowState,
                        modifier = Modifier.horizontalMouseWheelScroll(quickPicksRowState),
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        itemsIndexed(quickPickColumns, key = { colIdx, _ -> "qp_col_$colIdx" }) { colIdx, columnTracks ->
                            Column(
                                modifier = Modifier.width(quickPickColumnWidth),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                columnTracks.forEachIndexed { rowIdx, track ->
                                    val flatIndex = colIdx * 3 + rowIdx
                                    CompactQuickPickRow(
                                        track = track,
                                        isCurrentTrack = currentTrack?.id == track.id,
                                        imageLoader = imageLoader,
                                        onClick = { onPlayTracks(mixFeed.quickPicks, flatIndex, false) },
                                        onHold = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onTrackOptions(track, null)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Recently Added Albums (Borderless Full-Bleed Square Covers)
            if (recentAlbums.isNotEmpty()) {
                item {
                    SectionHeading(title = "Recently Added", modifier = Modifier.padding(top = 20.dp, bottom = 10.dp))
                    LazyRow(
                        state = recentAlbumsRowState,
                        modifier = Modifier.horizontalMouseWheelScroll(recentAlbumsRowState),
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(recentAlbums, key = { it.key }) { album ->
                            BorderlessArtTile(
                                title = album.title,
                                subtitle = album.albumArtist,
                                artTrack = album.tracks.firstOrNull(),
                                size = cardSize,
                                imageLoader = imageLoader,
                                isAlbum = true,
                                onClick = { onOpenAlbum(album) },
                                onHold = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onAlbumHold(album)
                                },
                            )
                        }
                    }
                }
            }

            // Because You Listen To [Artist]
            val becauseArtist = mixFeed.becauseArtistName
            if (!becauseArtist.isNullOrBlank() && mixFeed.becauseArtistTracks.isNotEmpty()) {
                item {
                    SectionHeading(
                        title = "Because you listen to $becauseArtist",
                        modifier = Modifier.padding(top = 20.dp, bottom = 6.dp),
                    )
                }
                itemsIndexed(mixFeed.becauseArtistTracks.take(5), key = { _, t -> "rec_${t.id}" }) { idx, track ->
                    TrackListRow(
                        track = track,
                        isCurrentTrack = currentTrack?.id == track.id,
                        isPlaying = isPlaying,
                        onClick = { onPlayTracks(mixFeed.becauseArtistTracks, idx, false) },
                        onAnchoredOptionsClick = { rect -> onTrackOptions(track, rect) },
                        onHoldOptions = { onTrackOptions(track, null) },
                        showDivider = idx < minOf(4, mixFeed.becauseArtistTracks.lastIndex),
                    )
                }
            }

            // Forgotten Gems (Liked or older lossless tracks due for rediscovery)
            if (mixFeed.forgottenGems.isNotEmpty()) {
                item {
                    SectionHeading(title = "Forgotten Gems", modifier = Modifier.padding(top = 20.dp, bottom = 10.dp))
                    LazyRow(
                        state = forgottenGemsRowState,
                        modifier = Modifier.horizontalMouseWheelScroll(forgottenGemsRowState),
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(mixFeed.forgottenGems, key = { _, t -> "gem_${t.id}" }) { idx, track ->
                            BorderlessArtTile(
                                title = track.title,
                                subtitle = track.artist,
                                artTrack = track,
                                size = cardSize,
                                imageLoader = imageLoader,
                                isAlbum = false,
                                onClick = { onPlayTracks(mixFeed.forgottenGems, idx, false) },
                                onHold = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onTrackOptions(track, null)
                                },
                            )
                        }
                    }
                }
            }

            // Recent Tracks List
            item {
                SectionHeading(title = "Recent Tracks", modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))
            }
            itemsIndexed(recentTracks, key = { _, t -> "recent_${t.id}" }) { idx, track ->
                TrackListRow(
                    track = track,
                    isCurrentTrack = currentTrack?.id == track.id,
                    isPlaying = isPlaying,
                    onClick = { onPlayTracks(recentTracks, idx, false) },
                    onAnchoredOptionsClick = { rect -> onTrackOptions(track, rect) },
                    onHoldOptions = { onTrackOptions(track, null) },
                    showDivider = idx < recentTracks.lastIndex,
                )
            }
        }
    }
}

@Composable
private fun SectionHeading(
    title: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    Text(
        text = title,
        style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
        color = colors.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(horizontal = 20.dp),
    )
}

@Composable
private fun QuickAccessTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentTint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentTint,
            modifier = Modifier.size(18.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = AcoustiQTypography.RowTitle.copy(fontSize = 13.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactQuickPickRow(
    track: AudioTrack,
    isCurrentTrack: Boolean,
    imageLoader: coil.ImageLoader,
    onClick: () -> Unit,
    onHold: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .onSecondaryClick(track.id) { onHold() }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onHold,
            )
            .padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(colors.surfaceElevated),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Album,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp),
            )
            AsyncImage(
                model = track.toArtworkModel(),
                imageLoader = imageLoader,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = track.title,
                style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
                color = if (isCurrentTrack) colors.accent else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist,
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BorderlessArtTile(
    title: String,
    subtitle: String,
    artTrack: AudioTrack?,
    size: Dp,
    imageLoader: coil.ImageLoader,
    isAlbum: Boolean = false,
    onClick: () -> Unit,
    onHold: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = Modifier
            .width(size)
            .onSecondaryClick(title) { onHold() }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onHold,
            ),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceElevated),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isAlbum) Icons.Rounded.Album else Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(28.dp),
            )
            if (artTrack != null) {
                AsyncImage(
                    model = artTrack.toArtworkModel(),
                    imageLoader = imageLoader,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
