package com.clashprojects.acoustiq.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.clashprojects.acoustiq.library.AlbumSummary
import com.clashprojects.acoustiq.library.ArtistProfile
import com.clashprojects.acoustiq.library.ArtistSummary
import com.clashprojects.acoustiq.library.AudioFolder
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.Playlist
import com.clashprojects.acoustiq.library.StorageVolumeResolver
import com.clashprojects.acoustiq.ui.components.ImageCropperDialog
import com.clashprojects.acoustiq.ui.chrome.bottomChromePadding
import com.clashprojects.acoustiq.ui.chrome.formatTimeMmSs
import com.clashprojects.acoustiq.ui.components.AnchoredFrostPopover
import com.clashprojects.acoustiq.ui.components.AnimatedOverlayPresence
import com.clashprojects.acoustiq.ui.components.ConfirmActionDialog
import com.clashprojects.acoustiq.ui.components.PopupMenuActionRow
import com.clashprojects.acoustiq.ui.components.PopupMenuDivider
import com.clashprojects.acoustiq.ui.components.TrackArtworkLoader
import com.clashprojects.acoustiq.ui.components.TrackListRow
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
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val context = LocalContext.current
    val imageLoader = remember(context) { TrackArtworkLoader.get(context) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topInset, bottom = bottomChromePadding),
    ) {
        item {
            DetailTopBar(title = "Album", onBack = onBack)
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Album,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(34.dp),
                    )
                    album.tracks.firstOrNull()?.let { first ->
                        AsyncImage(
                            model = first.toArtworkModel(),
                            imageLoader = imageLoader,
                            contentDescription = album.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = album.title,
                        style = AcoustiQTypography.ScreenTitle.copy(fontSize = 20.sp),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = album.albumArtist,
                        style = AcoustiQTypography.RowTitle,
                        color = colors.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val rateSpec = if (album.maxSampleRate > 0) {
                        " · ${album.maxBitDepth}/${album.maxSampleRate / 1000}k"
                    } else {
                        ""
                    }
                    val albumTrackWord = if (album.trackCount == 1) "track" else "tracks"
                    Text(
                        text = "${album.trackCount} $albumTrackWord · ${formatTimeMmSs(album.totalDurationMs)}$rateSpec",
                        style = AcoustiQTypography.MonoBadge,
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
        item {
            DetailPlayShuffleRow(
                onPlayAll = { onPlayTracks(album.tracks, 0, false) },
                onShuffle = { onPlayTracks(album.tracks, -1, true) },
            )
        }
        itemsIndexed(album.tracks, key = { _, t -> t.id }) { idx, track ->
            TrackListRow(
                track = track,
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
    onOpenAlbum: (AlbumSummary) -> Unit,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val context = LocalContext.current
    val imageLoader = remember(context) { TrackArtworkLoader.get(context) }
    var showEditArtistDialog by remember { mutableStateOf(false) }

    val fallbackArtTrack = remember(artist.tracks) { artist.tracks.firstOrNull { it.hasCover } }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topInset, bottom = bottomChromePadding),
    ) {
        item {
            DetailTopBar(
                title = "Artist",
                onBack = onBack,
                trailing = {
                    IconButton(onClick = { showEditArtistDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit artist profile",
                            tint = colors.textSecondary,
                        )
                    }
                },
            )
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .clickable { showEditArtistDialog = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(30.dp),
                    )
                    if (!profile?.customImageUri.isNullOrBlank()) {
                        AsyncImage(
                            model = profile?.customImageUri,
                            contentDescription = artist.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (fallbackArtTrack != null) {
                        AsyncImage(
                            model = fallbackArtTrack.toArtworkModel(),
                            imageLoader = imageLoader,
                            contentDescription = artist.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = artist.name,
                        style = AcoustiQTypography.ScreenTitle.copy(fontSize = 21.sp),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val albumWord = if (artist.albumCount == 1) "album" else "albums"
                    val trackWord = if (artist.trackCount == 1) "track" else "tracks"
                    Text(
                        text = "${artist.albumCount} $albumWord · ${artist.trackCount} $trackWord",
                        style = AcoustiQTypography.MonoBadge,
                        color = colors.textSecondary,
                    )
                }
            }
        }
        if (!profile?.bio.isNullOrBlank()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surface)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "About",
                        style = AcoustiQTypography.RowSubtitle.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.textSecondary,
                    )
                    Text(
                        text = profile?.bio.orEmpty(),
                        style = AcoustiQTypography.RowSubtitle,
                        color = colors.textPrimary,
                    )
                }
            }
        }
        item {
            DetailPlayShuffleRow(
                onPlayAll = { onPlayTracks(artist.tracks, 0, false) },
                onShuffle = { onPlayTracks(artist.tracks, -1, true) },
            )
        }
        if (artist.albums.isNotEmpty()) {
            item {
                Text(
                    text = "Albums",
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                    color = colors.textSecondary,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(artist.albums, key = { it.key }) { album ->
                        Column(
                            modifier = Modifier
                                .width(124.dp)
                                .clickable { onOpenAlbum(album) },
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
                                    imageVector = Icons.Rounded.Album,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(24.dp),
                                )
                                album.tracks.firstOrNull()?.let { first ->
                                    AsyncImage(
                                        model = first.toArtworkModel(),
                                        imageLoader = imageLoader,
                                        contentDescription = album.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            Text(
                                text = album.title,
                                style = AcoustiQTypography.RowTitle.copy(fontSize = 13.sp),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        item {
            Text(
                text = "Tracks",
                style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                color = colors.textSecondary,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp),
            )
        }
        itemsIndexed(artist.tracks, key = { _, t -> t.id }) { idx, track ->
            TrackListRow(
                track = track,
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
            artistName = artist.name,
            initialImageUri = profile?.customImageUri,
            initialBio = profile?.bio.orEmpty(),
            onSave = { uri, bio -> onSaveProfile(uri, bio) },
            onDismiss = { showEditArtistDialog = false },
        )
    }
}

@Composable
private fun EditArtistProfileDialog(
    artistName: String,
    initialImageUri: String?,
    initialBio: String,
    onSave: (imageUri: String?, bio: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    var imageUri by remember(artistName) { mutableStateOf(initialImageUri) }
    var pendingCropUri by remember(artistName) { mutableStateOf<Uri?>(null) }
    var bio by remember(artistName) { mutableStateOf(initialBio) }
    val hasChanges = imageUri != initialImageUri || bio.trim() != initialBio.trim()

    val pickPhoto = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            pendingCropUri = uri
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textPrimary,
        title = {
            Text(text = artistName, style = AcoustiQTypography.RowTitle.copy(fontSize = 18.sp))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                            .clickable { pickPhoto.launch(arrayOf("image/*")) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!imageUri.isNullOrBlank()) {
                            AsyncImage(
                                model = imageUri,
                                contentDescription = artistName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = colors.accent,
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Choose artist photo",
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                            color = colors.accent,
                            modifier = Modifier.clickable { pickPhoto.launch(arrayOf("image/*")) },
                        )
                        if (!imageUri.isNullOrBlank()) {
                            Text(
                                text = "Reset photo",
                                style = AcoustiQTypography.MonoBadge,
                                color = colors.textSecondary,
                                modifier = Modifier.clickable { imageUri = null },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Artist bio (optional)", color = colors.textSecondary) },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = hasChanges,
                onClick = {
                    onSave(imageUri, bio.trim())
                    onDismiss()
                },
            ) {
                Text(
                    text = "Save",
                    color = if (hasChanges) colors.accent else colors.textSecondary.copy(alpha = 0.45f),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textSecondary)
            }
        },
    )

    pendingCropUri?.let { cropUri ->
        ImageCropperDialog(
            sourceUri = cropUri,
            title = "Crop Artist Photo",
            circleGuide = true,
            onCropped = { cropped ->
                imageUri = cropped.toString()
                pendingCropUri = null
            },
            onDismiss = { pendingCropUri = null },
        )
    }
}

@Composable
fun FolderDetailView(
    folder: AudioFolder,
    allTracks: List<AudioTrack>,
    listState: LazyListState,
    currentTrackId: Long?,
    isPlaying: Boolean,
    topInset: Dp,
    onBack: () -> Unit,
    onOpenSubFolder: (AudioFolder) -> Unit,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val directTracks = remember(folder.path, allTracks) {
        allTracks.filter { it.folderPath.trimEnd('/') == folder.path.trimEnd('/') }
    }
    val subtreeTracks = remember(folder.path, allTracks) {
        val prefix = folder.path.trimEnd('/') + "/"
        allTracks.filter {
            val fp = it.folderPath.trimEnd('/')
            fp == folder.path.trimEnd('/') || fp.startsWith(prefix)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topInset, bottom = bottomChromePadding),
    ) {
        item {
            DetailTopBar(
                title = StorageVolumeResolver.resolveFolderTitle(folder),
                subtitle = StorageVolumeResolver.resolveDisplayPath(folder.path),
                onBack = onBack,
            )
        }
        if (subtreeTracks.isNotEmpty()) {
            item {
                DetailPlayShuffleRow(
                    onPlayAll = { onPlayTracks(subtreeTracks, 0, false) },
                    onShuffle = { onPlayTracks(subtreeTracks, -1, true) },
                )
            }
        }
        if (folder.subFolders.isNotEmpty()) {
            item {
                Text(
                    text = "Folders",
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                    color = colors.textSecondary,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 6.dp),
                )
            }
            itemsIndexed(folder.subFolders, key = { _, sub -> sub.path }) { idx, sub ->
                FolderRow(
                    folder = sub,
                    onClick = { onOpenSubFolder(sub) },
                    showDivider = idx < folder.subFolders.lastIndex,
                )
            }
        }
        if (directTracks.isNotEmpty()) {
            item {
                Text(
                    text = "Tracks",
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                    color = colors.textSecondary,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp),
                )
            }
            itemsIndexed(directTracks, key = { _, t -> t.id }) { idx, track ->
                TrackListRow(
                    track = track,
                    isCurrentTrack = currentTrackId == track.id,
                    isPlaying = isPlaying,
                    onClick = { onPlayTracks(directTracks, idx, false) },
                    onAnchoredOptionsClick = { rect -> onTrackOptions(track, rect) },
                    onHoldOptions = { onTrackOptions(track, null) },
                    showDivider = idx < directTracks.lastIndex,
                )
            }
        }
    }
}

@Composable
fun PlaylistDetailView(
    playlist: Playlist,
    tracks: List<AudioTrack>,
    listState: LazyListState,
    currentTrackId: Long?,
    isPlaying: Boolean,
    topInset: Dp,
    onBack: () -> Unit,
    onEditPlaylist: () -> Unit,
    onDeletePlaylist: () -> Unit,
    onAddTracks: () -> Unit,
    onMoveTrack: (AudioTrack, Int) -> Unit,
    onRemoveTrack: (AudioTrack) -> Unit,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val imageLoader = remember(context) { TrackArtworkLoader.get(context) }

    var showPlaylistMenu by remember { mutableStateOf(false) }
    var playlistMenuAnchor by remember { mutableStateOf<Rect?>(null) }
    var showReorderControls by remember { mutableStateOf(false) }
    var confirmDeletePlaylist by remember { mutableStateOf(false) }
    var trackPendingRemove by remember { mutableStateOf<AudioTrack?>(null) }
    var localTracks by remember(playlist.id) { mutableStateOf(tracks) }
    var draggingIndex by remember(playlist.id) { mutableIntStateOf(-1) }
    var dragStartIndex by remember(playlist.id) { mutableIntStateOf(-1) }
    var dragTranslationY by remember(playlist.id) { mutableFloatStateOf(0f) }
    val fallbackRowHeightPx = remember(density) { with(density) { 68.dp.toPx() } }
    val latestTracksState by rememberUpdatedState(localTracks)
    val latestSourceTracks by rememberUpdatedState(tracks)

    LaunchedEffect(tracks) {
        if (draggingIndex == -1) {
            localTracks = tracks
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topInset, bottom = bottomChromePadding),
    ) {
        item {
            DetailTopBar(
                title = "Playlist",
                onBack = onBack,
                trailing = {
                    IconButton(
                        onClick = { showPlaylistMenu = true },
                        modifier = Modifier
                            .pointerHoverIcon(PointerIcon.Hand)
                            .onGloballyPositioned { coords ->
                                playlistMenuAnchor = coords.boundsInWindow()
                            },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Playlist menu",
                            tint = colors.textPrimary,
                        )
                    }
                },
            )
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceElevated)
                        .clickable(onClick = onEditPlaylist),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(30.dp),
                    )
                    if (!playlist.coverUri.isNullOrBlank()) {
                        AsyncImage(
                            model = playlist.coverUri,
                            contentDescription = playlist.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        tracks.firstOrNull { it.hasCover }?.let { first ->
                            AsyncImage(
                                model = first.toArtworkModel(),
                                imageLoader = imageLoader,
                                contentDescription = playlist.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = playlist.name,
                        style = AcoustiQTypography.ScreenTitle.copy(fontSize = 20.sp),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (playlist.description.isNotBlank()) {
                        Text(
                            text = playlist.description,
                            style = AcoustiQTypography.RowSubtitle,
                            color = colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val trackWord = if (tracks.size == 1) "track" else "tracks"
                    Text(
                        text = "${tracks.size} $trackWord",
                        style = AcoustiQTypography.MonoBadge,
                        color = colors.textSecondary,
                    )
                }
            }
        }
        if (localTracks.isNotEmpty()) {
            item {
                DetailPlayShuffleRow(
                    onPlayAll = { onPlayTracks(localTracks, 0, false) },
                    onShuffle = { onPlayTracks(localTracks, -1, true) },
                )
            }
            itemsIndexed(localTracks, key = { _, t -> "pl_${playlist.id}_${t.id}" }) { idx, track ->
                val isDragging = idx == draggingIndex
                val itemKey = "pl_${playlist.id}_${track.id}"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDragging) 2f else 0f)
                        .graphicsLayer {
                            if (isDragging) {
                                translationY = dragTranslationY
                                scaleX = 1.015f
                                scaleY = 1.015f
                            }
                        }
                        .background(if (isDragging) colors.surfaceElevated else colors.canvas),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showReorderControls) {
                        val currentIdx by rememberUpdatedState(idx)
                        Box(
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(36.dp)
                                .pointerInput(playlist.id, track.id) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            dragStartIndex = currentIdx
                                            draggingIndex = currentIdx
                                            dragTranslationY = 0f
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        },
                                        onDragEnd = {
                                            val finalIdx = draggingIndex
                                            val startIdx = dragStartIndex
                                            val movedTrack = latestTracksState.getOrNull(finalIdx)
                                            draggingIndex = -1
                                            dragStartIndex = -1
                                            dragTranslationY = 0f
                                            if (movedTrack != null && finalIdx >= 0 && finalIdx != startIdx) {
                                                onMoveTrack(movedTrack, finalIdx)
                                            }
                                        },
                                        onDragCancel = {
                                            draggingIndex = -1
                                            dragStartIndex = -1
                                            dragTranslationY = 0f
                                            localTracks = latestSourceTracks
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            val activeIdx = draggingIndex
                                            val currentList = latestTracksState
                                            if (activeIdx < 0) return@detectVerticalDragGestures
                                            dragTranslationY += dragAmount
                                            val rowHeight = listState.layoutInfo.visibleItemsInfo
                                                .firstOrNull { it.key == itemKey }
                                                ?.size
                                                ?.toFloat()
                                                ?.takeIf { it > 0f }
                                                ?: fallbackRowHeightPx

                                            if (dragTranslationY > rowHeight * 0.58f && activeIdx < currentList.lastIndex) {
                                                val nextIdx = activeIdx + 1
                                                val mutable = currentList.toMutableList()
                                                val item = mutable.removeAt(activeIdx)
                                                mutable.add(nextIdx, item)
                                                localTracks = mutable
                                                draggingIndex = nextIdx
                                                dragTranslationY -= rowHeight
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            } else if (dragTranslationY < -rowHeight * 0.58f && activeIdx > 0) {
                                                val prevIdx = activeIdx - 1
                                                val mutable = currentList.toMutableList()
                                                val item = mutable.removeAt(activeIdx)
                                                mutable.add(prevIdx, item)
                                                localTracks = mutable
                                                draggingIndex = prevIdx
                                                dragTranslationY += rowHeight
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            val updatedIdx = draggingIndex
                                            val minY = if (updatedIdx <= 0) 0f else -(rowHeight * 1.1f)
                                            val maxY = if (updatedIdx >= currentList.lastIndex) 0f else (rowHeight * 1.1f)
                                            dragTranslationY = dragTranslationY.coerceIn(minY, maxY)
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DragHandle,
                                contentDescription = "Drag to reorder",
                                tint = if (isDragging) colors.accent else colors.textSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        TrackListRow(
                            track = track,
                            isCurrentTrack = currentTrackId == track.id,
                            isPlaying = isPlaying,
                            onClick = { if (draggingIndex == -1) onPlayTracks(localTracks, idx, false) },
                            onAnchoredOptionsClick = { rect -> if (draggingIndex == -1) onTrackOptions(track, rect) },
                            onHoldOptions = { if (draggingIndex == -1) onTrackOptions(track, null) },
                            showDivider = idx < localTracks.lastIndex,
                        )
                    }
                    if (showReorderControls) {
                        IconButton(
                            onClick = { trackPendingRemove = track },
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove from playlist",
                                tint = colors.fakeCoral,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        } else {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Playlist is empty",
                        style = AcoustiQTypography.RowTitle,
                        color = colors.textPrimary,
                    )
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.accent)
                            .clickable(onClick = onAddTracks)
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = colors.onAccent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Add Tracks",
                            style = AcoustiQTypography.DockLabel,
                            color = colors.onAccent,
                        )
                    }
                }
            }
        }
    }

    AnimatedOverlayPresence(visible = showPlaylistMenu) {
        AnchoredFrostPopover(
            anchorBoundsInWindow = playlistMenuAnchor,
            onDismiss = { showPlaylistMenu = false },
            width = 236.dp,
        ) {
            PopupMenuActionRow(
                icon = Icons.Rounded.Add,
                label = "Add tracks",
                tint = colors.accent,
                onClick = {
                    showPlaylistMenu = false
                    onAddTracks()
                },
            )
            PopupMenuActionRow(
                icon = Icons.Rounded.DragHandle,
                label = if (showReorderControls) "Done rearranging" else "Rearrange tracks",
                onClick = {
                    showPlaylistMenu = false
                    showReorderControls = !showReorderControls
                },
            )
            PopupMenuActionRow(
                icon = Icons.Rounded.Edit,
                label = "Edit details & cover",
                onClick = {
                    showPlaylistMenu = false
                    onEditPlaylist()
                },
            )
            PopupMenuDivider()
            PopupMenuActionRow(
                icon = Icons.Rounded.DeleteOutline,
                label = "Delete playlist",
                tint = colors.fakeCoral,
                onClick = {
                    showPlaylistMenu = false
                    confirmDeletePlaylist = true
                },
            )
        }
    }
    }

    if (confirmDeletePlaylist) {
        ConfirmActionDialog(
            title = "Delete playlist?",
            message = "This will permanently remove \"${playlist.name}\". Audio files on your device will not be deleted.",
            confirmLabel = "Delete",
            onConfirm = onDeletePlaylist,
            onDismiss = { confirmDeletePlaylist = false },
        )
    }

    trackPendingRemove?.let { pending ->
        ConfirmActionDialog(
            title = "Remove track?",
            message = "Remove \"${pending.title}\" from \"${playlist.name}\"?",
            confirmLabel = "Remove",
            onConfirm = { onRemoveTrack(pending) },
            onDismiss = { trackPendingRemove = null },
        )
    }
}

@Composable
fun LikedSongsDetailView(
    tracks: List<AudioTrack>,
    listState: LazyListState,
    currentTrackId: Long?,
    isPlaying: Boolean,
    topInset: Dp,
    onBack: () -> Unit,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topInset, bottom = bottomChromePadding),
    ) {
        item {
            DetailTopBar(
                title = "Liked Songs",
                subtitle = "${tracks.size} ${if (tracks.size == 1) "track" else "tracks"}",
                onBack = onBack,
            )
        }
        if (tracks.isNotEmpty()) {
            item {
                DetailPlayShuffleRow(
                    onPlayAll = { onPlayTracks(tracks, 0, false) },
                    onShuffle = { onPlayTracks(tracks, -1, true) },
                )
            }
            itemsIndexed(tracks, key = { _, t -> "liked_${t.id}" }) { idx, track ->
                TrackListRow(
                    track = track,
                    isCurrentTrack = currentTrackId == track.id,
                    isPlaying = isPlaying,
                    onClick = { onPlayTracks(tracks, idx, false) },
                    onAnchoredOptionsClick = { rect -> onTrackOptions(track, rect) },
                    onHoldOptions = { onTrackOptions(track, null) },
                    showDivider = idx < tracks.lastIndex,
                )
            }
        } else {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = colors.fakeCoral.copy(alpha = 0.65f),
                        modifier = Modifier.size(34.dp),
                    )
                    Text(
                        text = "No liked tracks yet",
                        style = AcoustiQTypography.RowTitle,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "Tap the heart button in Now Playing or on any track menu.",
                        style = AcoustiQTypography.RowSubtitle,
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
fun FolderRow(
    folder: AudioFolder,
    onClick: () -> Unit,
    showDivider: Boolean,
) {
    val colors = LocalAcoustiQColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceElevated),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = StorageVolumeResolver.resolveFolderTitle(folder),
                    style = AcoustiQTypography.RowTitle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val fTrackWord = if (folder.totalTrackCount == 1) "track" else "tracks"
                val fSubWord = if (folder.subFolders.size == 1) "folder" else "folders"
                Text(
                    text = "${folder.totalTrackCount} $fTrackWord" +
                        if (folder.subFolders.isNotEmpty()) " · ${folder.subFolders.size} $fSubWord" else "",
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 74.dp, end = 20.dp),
                thickness = 0.5.dp,
                color = colors.hairline,
            )
        }
    }
}

@Composable
private fun DetailTopBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = colors.textPrimary,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = title,
                style = AcoustiQTypography.RowTitle.copy(fontSize = 17.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = AcoustiQTypography.MonoBadge,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
private fun DetailPlayShuffleRow(
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
                .background(colors.accent)
                .clickable(onClick = onPlayAll)
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = colors.onAccent,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Play",
                style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                color = colors.onAccent,
            )
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
                .background(colors.surfaceElevated)
                .border(0.5.dp, colors.hairline, CircleShape)
                .clickable(onClick = onShuffle)
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Shuffle",
                style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                color = colors.textPrimary,
            )
        }
    }
}
