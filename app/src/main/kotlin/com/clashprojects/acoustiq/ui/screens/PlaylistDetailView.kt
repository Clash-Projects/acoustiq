package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.Playlist
import com.clashprojects.acoustiq.ui.chrome.formatTotalTime
import com.clashprojects.acoustiq.ui.components.BarIconButton
import com.clashprojects.acoustiq.ui.components.ConfirmActionDialog
import com.clashprojects.acoustiq.ui.components.DetailHero
import com.clashprojects.acoustiq.ui.components.DetailScaffold
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.shape.RoundedCornerShape
import com.clashprojects.acoustiq.ui.components.PillButton
import com.clashprojects.acoustiq.ui.components.PlaylistCollageArt
import com.clashprojects.acoustiq.ui.components.TrackListRow
import com.clashprojects.acoustiq.ui.components.rememberCoverTint
import com.clashprojects.acoustiq.ui.components.toArtworkModel
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

@Composable
fun PlaylistDetailView(
    playlist: Playlist,
    tracks: List<AudioTrack>,
    listState: LazyListState,
    currentTrackId: Long?,
    isPlaying: Boolean,
    topInset: Dp,
    showReorderControls: Boolean = false,
    onBack: () -> Unit,
    onOpenPlaylistMenu: (Rect?) -> Unit,
    onEditPlaylist: () -> Unit,
    onAddTracks: () -> Unit,
    onMoveTrack: (AudioTrack, Int) -> Unit,
    onRemoveTrack: (AudioTrack) -> Unit,
    onPlayTracks: (List<AudioTrack>, Int, Boolean) -> Unit,
    onTrackOptions: (AudioTrack, Rect?) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    var playlistMenuAnchor by remember { mutableStateOf<Rect?>(null) }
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

    val cover: Any? = playlist.coverUri?.takeIf { it.isNotBlank() }
        ?: remember(tracks) { tracks.firstOrNull { it.hasCover }?.toArtworkModel() }

    DetailScaffold(
        title = playlist.name,
        listState = listState,
        topInset = topInset,
        onBack = onBack,
        tint = rememberCoverTint(cover),
        trailing = {
            BarIconButton(
                icon = Icons.Rounded.MoreVert,
                contentDescription = "Playlist menu",
                onClick = { onOpenPlaylistMenu(playlistMenuAnchor) },
                modifier = Modifier.onGloballyPositioned { coords -> playlistMenuAnchor = coords.boundsInWindow() },
            )
        },
    ) {
        item(key = "hero") {
            val playable = localTracks.isNotEmpty()
            DetailHero(
                title = playlist.name,
                description = playlist.description,
                facts = if (playable) {
                    "${countLabel(localTracks.size, "track")} · ${formatTotalTime(localTracks.sumOf { it.durationMs })}"
                } else {
                    "No tracks yet"
                },
                model = cover,
                fallbackIcon = Icons.AutoMirrored.Rounded.QueueMusic,
                topInset = topInset,
                listState = listState,
                onCoverClick = onEditPlaylist,
                customCover = {
                    val coverShape = RoundedCornerShape(22.dp)
                    PlaylistCollageArt(
                        tracks = localTracks,
                        customCoverUri = playlist.coverUri,
                        fallbackIcon = Icons.AutoMirrored.Rounded.QueueMusic,
                        shape = coverShape,
                        modifier = Modifier
                            .size(224.dp)
                            .shadow(elevation = 18.dp, shape = coverShape, spotColor = Color.Black.copy(alpha = 0.6f)),
                    )
                },
                onPlay = if (playable) ({ onPlayTracks(localTracks, 0, false) }) else null,
                onShuffle = if (playable) ({ onPlayTracks(localTracks, -1, true) }) else null,
            )
        }
        if (localTracks.isNotEmpty()) {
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
                        .background(if (isDragging) colors.surfaceElevated else Color.Transparent),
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
            item(key = "add") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    PillButton(label = "Add Tracks", icon = Icons.Rounded.Add, filled = true, onClick = onAddTracks)
                }
            }
        }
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
