package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clashprojects.acoustiq.library.AlbumSummary
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.GenreSummary
import com.clashprojects.acoustiq.library.LibraryCatalog
import com.clashprojects.acoustiq.library.SmartCollection
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.playback.SignalPathVerdict
import com.clashprojects.acoustiq.ui.chrome.bottomChromePadding
import com.clashprojects.acoustiq.ui.chrome.formatTotalTime
import com.clashprojects.acoustiq.ui.components.ActivePlayingBars
import com.clashprojects.acoustiq.ui.components.CoverArt
import com.clashprojects.acoustiq.ui.components.CoverFan
import com.clashprojects.acoustiq.ui.components.CoverTile
import com.clashprojects.acoustiq.ui.components.PillButton
import com.clashprojects.acoustiq.ui.components.SectionTitle
import com.clashprojects.acoustiq.ui.components.TrackListRow
import com.clashprojects.acoustiq.ui.components.horizontalMouseWheelScroll
import com.clashprojects.acoustiq.ui.components.onSecondaryClick
import com.clashprojects.acoustiq.ui.components.pressScale
import com.clashprojects.acoustiq.ui.components.rememberCoverTint
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.theme.AcoustiQIcons
import com.clashprojects.acoustiq.ui.theme.AcoustiQPaletteResolver
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.LocalWindowWidthClass

@Composable
fun HomeScreen(
    controller: PlaybackController,
    catalog: LibraryCatalog,
    likedCount: Int,
    listState: LazyListState,
    currentTrack: AudioTrack?,
    isPlaying: Boolean,
    hasAudioPermission: Boolean,
    topInset: Dp,
    onOpenSignalPath: () -> Unit,
    onOpenLikedSongs: () -> Unit,
    onOpenDailyMix: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenCollection: (SmartCollection) -> Unit,
    onOpenGenre: (GenreSummary) -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit,
    onAlbumHold: (AlbumSummary) -> Unit,
    onScanOrGrant: () -> Unit,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
) {
    val wide = LocalWindowWidthClass.current.isTabletOrWide
    val tileWidth = if (wide) 172.dp else 148.dp
    val feed = catalog.feed
    val columns = if (wide) 3 else 2
    val shortcuts = remember(catalog, likedCount, columns) {
        val all = buildList {
            if (likedCount > 0) {
                add(Shortcut(AcoustiQIcons.HeartOutline, "Liked Songs", countLabel(likedCount, "track"), onOpenLikedSongs))
            }
            if (catalog.stats.listenedMs > 0L) {
                add(Shortcut(Icons.Rounded.BarChart, "Your Stats", formatTotalTime(catalog.stats.listenedMs), onOpenStats))
            }
            for (collection in SmartCollection.entries) {
                val size = catalog.collections[collection]?.size ?: 0
                // Before anything has been played, "Never Played" is just the whole library.
                if (size == 0 || collection == SmartCollection.NEVER_PLAYED && size == catalog.tracks.size) continue
                add(
                    Shortcut(
                        icon = collection.icon,
                        title = collection.label,
                        subtitle = countLabel(size, "track"),
                        shortTitle = collection.homeShortLabel,
                        onClick = { onOpenCollection(collection) },
                    ),
                )
            }
        }
        // Whole rows only. What drops off the end is still under Playlists in the library.
        if (all.size > columns) all.take(all.size / columns * columns) else all
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topInset, bottom = bottomChromePadding),
    ) {
        item(key = "header") {
            HomeHeader(controller = controller, catalog = catalog, onOpenSignalPath = onOpenSignalPath)
        }
        if (catalog.tracks.isEmpty()) {
            // Until the first read has finished there is nothing true to say.
            if (catalog.isLoaded || !hasAudioPermission) {
                item(key = "empty") { EmptyLibrary(hasAudioPermission = hasAudioPermission, onAction = onScanOrGrant) }
            }
            return@LazyColumn
        }

        val lastTrack = catalog.collections[SmartCollection.RECENTLY_PLAYED]?.firstOrNull()
        // With a track loaded the mini player already offers this.
        if (currentTrack == null && lastTrack != null) {
            item(key = "resume") { ResumeCard(track = lastTrack, onClick = { onPlayTracks(listOf(lastTrack), 0, false) }) }
        }
        item(key = "mix") {
            DailyMixCard(
                tracks = catalog.dailyMix,
                onOpen = onOpenDailyMix,
                onPlay = { onPlayTracks(catalog.dailyMix, 0, false) },
                onShuffle = { onPlayTracks(catalog.dailyMix, -1, true) },
            )
        }
        gridRows(shortcuts, columns = columns, key = { "shortcut_${it.title}" }, spacing = 10.dp) { shortcut, modifier ->
            ShortcutTile(shortcut.icon, shortcut.title, shortcut.subtitle, shortcut.onClick, modifier, shortcut.shortTitle)
        }

        if (feed.quickPicks.isNotEmpty()) {
            item(key = "quick") {
                SectionTitle(title = "Quick Picks")
                QuickPicks(
                    tracks = feed.quickPicks,
                    columnWidth = if (wide) 320.dp else 292.dp,
                    currentTrackId = currentTrack?.id,
                    isPlaying = isPlaying,
                    onPlay = { index -> onPlayTracks(feed.quickPicks, index, false) },
                    onHold = { track -> onTrackOptions(track, null) },
                )
            }
        }
        shelf("New in Your Library", "albums", catalog.recentAlbums, key = { it.key }) { album, _ ->
            CoverTile(
                title = album.title,
                subtitle = album.albumArtist,
                model = album.tracks.firstOrNull()?.toArtworkModel(),
                onClick = { onOpenAlbum(album) },
                onHold = { onAlbumHold(album) },
                modifier = Modifier.width(tileWidth),
            )
        }
        val becauseTracks = feed.becauseArtistTracks
        if (!feed.becauseArtistName.isNullOrBlank() && becauseTracks.isNotEmpty()) {
            item(key = "because") { SectionTitle(title = "More like ${feed.becauseArtistName}") }
            val shown = becauseTracks.take(BECAUSE_ROWS)
            itemsIndexed(shown, key = { _, t -> "because_${t.id}" }) { idx, track ->
                TrackListRow(
                    track = track,
                    isCurrentTrack = currentTrack?.id == track.id,
                    isPlaying = isPlaying,
                    onClick = { onPlayTracks(becauseTracks, idx, false) },
                    onAnchoredOptionsClick = { rect -> onTrackOptions(track, rect) },
                    onHoldOptions = { onTrackOptions(track, null) },
                    showDivider = idx < shown.lastIndex,
                )
            }
        }
        if (catalog.genres.size > 1) {
            shelf("Genres", "genres", catalog.genres.take(GENRE_TILES), key = { it.key }) { genre, _ ->
                GenreTile(genre = genre, onClick = { onOpenGenre(genre) }, modifier = Modifier.width(176.dp))
            }
        }
        shelf("Forgotten Gems", "gems", feed.forgottenGems, key = { it.id }) { track, index ->
            CoverTile(
                title = track.title,
                subtitle = track.artist,
                model = track.toArtworkModel(),
                onClick = { onPlayTracks(feed.forgottenGems, index, false) },
                onHold = { onTrackOptions(track, null) },
                modifier = Modifier.width(tileWidth),
                fallbackIcon = Icons.Rounded.MusicNote,
            )
        }
    }
}

private class Shortcut(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val onClick: () -> Unit,
    val shortTitle: String? = null,
)

private val SmartCollection.homeShortLabel: String?
    get() = when (this) {
        SmartCollection.RECENTLY_PLAYED -> "Recent"
        SmartCollection.RECENTLY_ADDED -> "Added"
        SmartCollection.NEVER_PLAYED -> "Unplayed"
        else -> null
    }

/** Titled row that scrolls sideways. Draws nothing when [items] is empty. */
private fun <T> LazyListScope.shelf(
    title: String,
    id: String,
    items: List<T>,
    key: (T) -> Any,
    tile: @Composable (T, Int) -> Unit,
) {
    if (items.isEmpty()) return
    item(key = id) {
        val rowState = rememberLazyListState()
        SectionTitle(title = title)
        LazyRow(
            state = rowState,
            modifier = Modifier.horizontalMouseWheelScroll(rowState),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(items, key = { _, item -> key(item) }) { index, item -> tile(item, index) }
        }
    }
}

@Composable
private fun HomeHeader(
    controller: PlaybackController,
    catalog: LibraryCatalog,
    onOpenSignalPath: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val signalPath by controller.signalPath.collectAsStateWithLifecycle()
    val activeOutput by controller.activeOutput.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 76.dp, top = 10.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(text = "Home", style = AcoustiQTypography.ScreenTitle, color = colors.textPrimary, maxLines = 1)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (catalog.isLoaded) {
                Text(
                    text = "${countLabel(catalog.tracks.size, "track")} · ${countLabel(catalog.albums.size, "album")}",
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (signalPath.verdict == SignalPathVerdict.BIT_PERFECT) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.genuineEmerald.copy(alpha = 0.14f))
                        .clickable(onClick = onOpenSignalPath)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Usb,
                        contentDescription = null,
                        tint = colors.genuineEmerald,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = activeOutput.label,
                        style = AcoustiQTypography.MonoBadge,
                        color = colors.genuineEmerald,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun DailyMixCard(
    tracks: List<AudioTrack>,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val interaction = remember { MutableInteractionSource() }
    val covers = remember(tracks) {
        tracks.filter { it.hasCover }.distinctBy { it.album to it.effectiveAlbumArtist }.take(3).map { it.toArtworkModel() }
    }
    val artists = remember(tracks) { tracks.map { it.artist }.distinct().take(3).joinToString(", ") }
    val tint by rememberCoverTint(covers.firstOrNull())
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
    ) {
        val compact = maxWidth < 360.dp || LocalDensity.current.fontScale > 1.08f
        val cardPad = if (compact) 16.dp else 20.dp
        val titleSize = if (compact) 23.sp else 26.sp
        val fanCard = if (compact) 86.dp else 100.dp
        val fanStep = if (compact) 17.dp else 21.dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressScale(interaction, pressedScale = 0.98f)
                .height(188.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(colors.surface)
                .drawBehind { drawRect(tint.copy(alpha = tint.alpha * AcoustiQPaletteResolver.MAX_DYNAMIC_TINT_FRACTION)) }
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onOpen)
                .padding(cardPad),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Daily Mix",
                    style = AcoustiQTypography.ScreenTitle.copy(
                        fontSize = titleSize,
                        lineHeight = if (compact) 28.sp else 31.sp,
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = artists,
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PillButton(label = "Play", icon = Icons.Rounded.PlayArrow, filled = true, onClick = onPlay)
                    RoundIconButton(icon = Icons.Rounded.Shuffle, contentDescription = "Shuffle Daily Mix", onClick = onShuffle)
                }
            }
            CoverFan(covers = covers, cardSize = fanCard, stepOffset = fanStep)
        }
    }
}

@Composable
private fun RoundIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    val colors = LocalAcoustiQColors.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .pressScale(interaction, pressedScale = 0.9f)
            .clip(CircleShape)
            .background(colors.textPrimary.copy(alpha = 0.10f))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .size(36.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun ResumeCard(track: AudioTrack, onClick: () -> Unit) {
    val colors = LocalAcoustiQColors.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, bottom = 12.dp)
            .pressScale(interaction, pressedScale = 0.98f)
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = "Resume",
                onClick = onClick,
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CoverArt(
            model = track.toArtworkModel(),
            contentDescription = null,
            shape = RoundedCornerShape(13.dp),
            fallbackIcon = Icons.Rounded.MusicNote,
            modifier = Modifier.size(56.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = track.title,
                style = AcoustiQTypography.RowTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist,
                style = AcoustiQTypography.RowSubtitle,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .padding(end = 4.dp)
                .size(42.dp)
                .clip(CircleShape)
                .background(colors.accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(24.dp))
        }
    }
}

/** Three rows deep and scrolling sideways, so twelve tracks take little height. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickPicks(
    tracks: List<AudioTrack>,
    columnWidth: Dp,
    currentTrackId: Long?,
    isPlaying: Boolean,
    onPlay: (Int) -> Unit,
    onHold: (AudioTrack) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val haptic = LocalHapticFeedback.current
    val rowState = rememberLazyListState()
    val columns = remember(tracks) { tracks.chunked(QUICK_PICK_ROWS) }
    LazyRow(
        state = rowState,
        modifier = Modifier.horizontalMouseWheelScroll(rowState),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(columns, key = { i, _ -> i }) { columnIndex, column ->
            Column(modifier = Modifier.width(columnWidth), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                column.forEachIndexed { row, track ->
                    val current = track.id == currentTrackId
                    val interaction = remember { MutableInteractionSource() }
                    val hold = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onHold(track)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressScale(interaction, pressedScale = 0.98f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.surface)
                            .onSecondaryClick(track.id) { hold() }
                            .combinedClickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = { onPlay(columnIndex * QUICK_PICK_ROWS + row) },
                                onLongClick = hold,
                            )
                            .padding(7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CoverArt(
                            model = track.toArtworkModel(),
                            contentDescription = null,
                            shape = RoundedCornerShape(11.dp),
                            fallbackIcon = Icons.Rounded.MusicNote,
                            modifier = Modifier.size(50.dp),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = track.title,
                                style = AcoustiQTypography.RowTitle,
                                color = if (current) colors.accent else colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = track.artist,
                                style = AcoustiQTypography.RowSubtitle,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (current) {
                            ActivePlayingBars(
                                color = colors.accent,
                                isAnimating = isPlaying,
                                modifier = Modifier.padding(end = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Shown on Home and Library when there is nothing to list yet. */
@Composable
internal fun EmptyLibrary(hasAudioPermission: Boolean, onAction: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = if (hasAudioPermission) "No music found" else "Music access needed",
            style = AcoustiQTypography.SectionTitle,
            color = colors.textPrimary,
        )
        Text(
            text = if (hasAudioPermission) "Copy music to this device, then scan again."
            else "Allow access to the music on this device.",
            style = AcoustiQTypography.RowSubtitle,
            color = colors.textSecondary,
        )
        PillButton(
            label = if (hasAudioPermission) "Scan Library" else "Grant Permission",
            filled = true,
            onClick = onAction,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

private const val BECAUSE_ROWS = 5
private const val GENRE_TILES = 10
private const val QUICK_PICK_ROWS = 3
