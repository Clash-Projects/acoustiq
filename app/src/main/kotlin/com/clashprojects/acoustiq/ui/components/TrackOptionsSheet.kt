package com.clashprojects.acoustiq.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Shuffle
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.ui.chrome.formatTimeMmSs
import com.clashprojects.acoustiq.ui.chrome.frostedPopupSurface
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import androidx.compose.ui.util.lerp

/**
 * Unified track context menu:
 * - When [anchorBounds] is present (tap `⋮`), opens a compact [AnchoredFrostPopover] next to the trigger.
 * - When [anchorBounds] is null (long-press or right-click), opens [HeldContextMenu] with lifted preview.
 */
@Composable
fun TrackOptionsSheet(
    track: AudioTrack,
    isCurrentlyPlaying: Boolean = false,
    anchorBounds: Rect? = null,
    onPlay: () -> Unit,
    onToggleLike: (() -> Unit)? = null,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: (() -> Unit)? = null,
    onOpenAlbum: (() -> Unit)? = null,
    onOpenArtist: (() -> Unit)? = null,
    onCoverAndLyrics: (() -> Unit)? = null,
    onEditInfo: (() -> Unit)? = null,
    onSaveToDevice: (() -> Unit)? = null,
    onInspectDetails: () -> Unit,
    onDeleteTrack: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current

    val quickActions = remember(track.id, isCurrentlyPlaying) {
        if (isCurrentlyPlaying) {
            emptyList()
        } else {
            listOf(
                ContextMenuAction(
                    icon = Icons.Rounded.QueuePlayNext,
                    label = "Play next",
                    onClick = onPlayNext,
                ),
                ContextMenuAction(
                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    label = "Add to queue",
                    onClick = onAddToQueue,
                ),
            )
        }
    }

    val standardActions = buildList {
        if (onToggleLike != null) {
            add(
                ContextMenuAction(
                    icon = if (track.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = if (track.isLiked) "Liked" else "Like",
                    tint = if (track.isLiked) colors.fakeCoral else null,
                    onClick = onToggleLike,
                ),
            )
        }
        if (!isCurrentlyPlaying) {
            add(
                ContextMenuAction(
                    icon = Icons.Rounded.PlayArrow,
                    label = "Play",
                    onClick = onPlay,
                ),
            )
            if (anchorBounds != null) {
                add(
                    ContextMenuAction(
                        icon = Icons.Rounded.QueuePlayNext,
                        label = "Play next",
                        onClick = onPlayNext,
                    ),
                )
                add(
                    ContextMenuAction(
                        icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        label = "Add to queue",
                        onClick = onAddToQueue,
                    ),
                )
            }
        }
        if (onAddToPlaylist != null) {
            add(
                ContextMenuAction(
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    label = "Add to playlist",
                    onClick = onAddToPlaylist,
                ),
            )
        }
        if (onOpenAlbum != null) {
            add(
                ContextMenuAction(
                    icon = Icons.Rounded.Album,
                    label = "Open album",
                    subtitle = if (anchorBounds == null) track.album else null,
                    onClick = onOpenAlbum,
                ),
            )
        }
        if (onOpenArtist != null) {
            add(
                ContextMenuAction(
                    icon = Icons.Rounded.Person,
                    label = "Open artist",
                    subtitle = if (anchorBounds == null) track.effectiveAlbumArtist else null,
                    onClick = onOpenArtist,
                ),
            )
        }
        if (onCoverAndLyrics != null) {
            add(
                ContextMenuAction(
                    icon = Icons.Rounded.Image,
                    label = "Cover & lyrics",
                    onClick = onCoverAndLyrics,
                ),
            )
        }
        if (onEditInfo != null) {
            add(
                ContextMenuAction(
                    icon = Icons.Rounded.Edit,
                    label = "Edit info",
                    onClick = onEditInfo,
                ),
            )
        }
        if (onSaveToDevice != null) {
            add(
                ContextMenuAction(
                    icon = Icons.Rounded.DownloadForOffline,
                    label = "Save to device",
                    subtitle = if (anchorBounds == null) "Copies to Music/AcoustiQ" else null,
                    onClick = onSaveToDevice,
                ),
            )
        }
        add(
            ContextMenuAction(
                icon = Icons.Rounded.GraphicEq,
                label = "Track info & specs",
                subtitle = if (anchorBounds == null) buildTrackSpecLine(track) else null,
                onClick = onInspectDetails,
            ),
        )
        if (onDeleteTrack != null) {
            add(
                ContextMenuAction(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Delete audio file",
                    tint = colors.fakeCoral,
                    onClick = onDeleteTrack,
                ),
            )
        }
    }

    if (anchorBounds != null) {
        AnchoredFrostPopover(
            anchorBoundsInWindow = anchorBounds,
            onDismiss = onDismiss,
            width = 248.dp,
        ) {
            standardActions.forEachIndexed { idx, action ->
                if (action.tint == colors.fakeCoral && idx > 0) {
                    PopupMenuDivider()
                }
                PopupMenuActionRow(
                    icon = action.icon,
                    label = action.label,
                    subtitle = action.subtitle,
                    tint = action.tint,
                    onClick = {
                        onDismiss()
                        action.onClick()
                    },
                )
            }
        }
        return
    }

    HeldContextMenu(
        header = HeldPreviewHeader(
            title = track.title,
            subtitle = track.artist,
            trailingLabel = formatTimeMmSs(track.durationMs),
            artworkModel = track.toArtworkModel(),
            fallbackIcon = Icons.Rounded.MusicNote,
        ),
        quickActions = quickActions,
        listActions = standardActions,
        onDismiss = onDismiss,
    )
}

/**
 * Lifted hold / right-click context menu for Album, Artist, and Playlist cards or rows.
 */
@Composable
fun CollectionContextMenu(
    title: String,
    subtitle: String,
    artworkModel: Any?,
    fallbackIcon: ImageVector,
    isCircleArt: Boolean = false,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onAddToQueue: () -> Unit,
    onOpen: () -> Unit,
    onCoverAndLyrics: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val quickActions = listOf(
        ContextMenuAction(icon = Icons.Rounded.PlayArrow, label = "Play", onClick = onPlay),
        ContextMenuAction(icon = Icons.Rounded.Shuffle, label = "Shuffle", onClick = onShuffle),
    )
    val listActions = buildList {
        add(
            ContextMenuAction(
                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                label = "Add to queue",
                onClick = onAddToQueue,
            ),
        )
        add(
            ContextMenuAction(
                icon = fallbackIcon,
                label = "Open",
                onClick = onOpen,
            ),
        )
        if (onCoverAndLyrics != null) {
            add(
                ContextMenuAction(
                    icon = Icons.Rounded.Image,
                    label = "Cover & lyrics",
                    onClick = onCoverAndLyrics,
                ),
            )
        }
        if (onEdit != null) {
            add(
                ContextMenuAction(
                    icon = Icons.Rounded.Edit,
                    label = "Edit details",
                    onClick = onEdit,
                ),
            )
        }
        if (onDelete != null) {
            add(
                ContextMenuAction(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Delete playlist",
                    tint = colors.fakeCoral,
                    onClick = onDelete,
                ),
            )
        }
    }
    HeldContextMenu(
        header = HeldPreviewHeader(
            title = title,
            subtitle = subtitle,
            artworkModel = artworkModel,
            fallbackIcon = fallbackIcon,
            isCircleArt = isCircleArt,
        ),
        quickActions = quickActions,
        listActions = listActions,
        onDismiss = onDismiss,
    )
}

/**
 * Sleep timer picker dialog with timed presets, End of track, and live countdown display.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepTimerSheet(
    state: PlaybackController.SleepTimerState,
    onSelectMinutes: (Int) -> Unit,
    onSelectEndOfTrack: () -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val overlayActive = LocalOverlayActive.current
    val progress = rememberOverlayProgress()
    val scale = lerp(0.94f, 1f, progress)
    val alpha = progress.coerceIn(0f, 1f)
    BackHandler(enabled = overlayActive, onBack = onDismiss)

    val presets = listOf(10, 15, 30, 45, 60)
    var customInput by remember { mutableStateOf("") }
    val customMinutes = customInput.toIntOrNull()?.takeIf { it in 1..480 }

    fun submitCustom() {
        val mins = customMinutes ?: return
        onSelectMinutes(mins)
        onDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.50f * alpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (overlayActive) onDismiss() },
            )
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                }
                .frostedPopupSurface(shape = RoundedCornerShape(20.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Sleep Timer",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 17.sp),
                        color = colors.textPrimary,
                    )
                    Text(
                        text = when {
                            state.isActive && state.endOfTrack -> "Stops after current track"
                            state.isActive -> "${formatTimeMmSs(state.remainingMs)} remaining"
                            else -> "Fade out and pause playback"
                        },
                        style = AcoustiQTypography.MonoBadge,
                        color = if (state.isActive) colors.accent else colors.textSecondary,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(colors.textPrimary.copy(alpha = 0.08f))
                        .border(0.5.dp, colors.hairline, CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            PopupMenuDivider()

            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                presets.forEach { minutes ->
                    val chipShape = RoundedCornerShape(10.dp)
                    Box(
                        modifier = Modifier
                            .clip(chipShape)
                            .background(colors.textPrimary.copy(alpha = 0.08f))
                            .border(0.5.dp, colors.hairline, chipShape)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable {
                                onSelectMinutes(minutes)
                                onDismiss()
                            }
                            .padding(horizontal = 13.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${minutes}m",
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
                            color = colors.textPrimary,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Custom minutes input row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val fieldShape = RoundedCornerShape(10.dp)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(fieldShape)
                        .background(colors.textPrimary.copy(alpha = 0.06f))
                        .border(0.5.dp, colors.hairline, fieldShape)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (customInput.isEmpty()) {
                        Text(
                            text = "Custom minutes (1-480)",
                            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 13.sp),
                            color = colors.textSecondary,
                        )
                    }
                    BasicTextField(
                        value = customInput,
                        onValueChange = { next ->
                            val digits = next.filter { it.isDigit() }.take(3)
                            customInput = digits
                        },
                        singleLine = true,
                        textStyle = AcoustiQTypography.RowTitle.copy(
                            fontSize = 13.5.sp,
                            color = colors.textPrimary,
                        ),
                        cursorBrush = SolidColor(colors.accent),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { submitCustom() },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                val btnShape = RoundedCornerShape(10.dp)
                Box(
                    modifier = Modifier
                        .clip(btnShape)
                        .background(
                            if (customMinutes != null) colors.accent else colors.textPrimary.copy(alpha = 0.08f),
                        )
                        .then(
                            if (customMinutes != null) {
                                Modifier
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable { submitCustom() }
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Start",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 13.sp),
                        color = if (customMinutes != null) colors.onAccent else colors.textSecondary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            PopupMenuDivider()

            val endOfTrackActive = state.isActive && state.endOfTrack
            val endPillShape = RoundedCornerShape(12.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .clip(endPillShape)
                    .background(
                        if (endOfTrackActive) colors.accent.copy(alpha = 0.14f)
                        else colors.textPrimary.copy(alpha = 0.06f),
                    )
                    .border(
                        width = if (endOfTrackActive) 1.dp else 0.5.dp,
                        color = if (endOfTrackActive) colors.accent else colors.hairline,
                        shape = endPillShape,
                    )
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable {
                        if (endOfTrackActive) onCancelTimer() else onSelectEndOfTrack()
                        onDismiss()
                    }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "End of current track",
                    style = AcoustiQTypography.RowTitle.copy(
                        fontSize = 14.sp,
                        fontWeight = if (endOfTrackActive) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = if (endOfTrackActive) colors.accent else colors.textPrimary,
                )
                if (endOfTrackActive) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Active",
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (state.isActive) {
                PopupMenuDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable {
                            onCancelTimer()
                            onDismiss()
                        }
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Turn off timer",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                        color = colors.fakeCoral,
                    )
                }
            }
        }
    }
}

private fun buildTrackSpecLine(track: AudioTrack): String {
    val rateStr = if (track.sampleRate > 0) "${track.bitDepth}-bit / ${track.sampleRate / 1000.0} kHz" else ""
    return listOfNotNull(
        track.format.label,
        rateStr.takeIf { it.isNotEmpty() },
    ).joinToString(" · ")
}
