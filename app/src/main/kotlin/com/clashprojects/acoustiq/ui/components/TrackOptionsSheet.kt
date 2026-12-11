package com.clashprojects.acoustiq.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.ui.chrome.formatTimeMmSs
import com.clashprojects.acoustiq.ui.chrome.frostedPopupSurface
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

/**
 * Frosted floating context menu inspired by desktop/Apple Music action popovers:
 * displays a selected-track summary plate above a sleek frosted action list.
 */
@Composable
fun TrackOptionsSheet(
    track: AudioTrack,
    onPlay: () -> Unit,
    onToggleLike: (() -> Unit)? = null,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: (() -> Unit)? = null,
    onOpenAlbum: (() -> Unit)? = null,
    onOpenArtist: (() -> Unit)? = null,
    onInspectDetails: () -> Unit,
    onDeleteTrack: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val context = LocalContext.current
    val imageLoader = remember(context) { TrackArtworkLoader.get(context) }

    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val enterScale by animateFloatAsState(
        targetValue = if (appeared) 1f else 0.94f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "trackMenuScale",
    )
    val enterAlpha by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 420f),
        label = "trackMenuAlpha",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f * enterAlpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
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
                    scaleX = enterScale
                    scaleY = enterScale
                    alpha = enterAlpha
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Selected track plate
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .frostedPopupSurface(shape = RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceElevated),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    AsyncImage(
                        model = track.toArtworkModel(),
                        imageLoader = imageLoader,
                        contentDescription = track.album,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = track.title,
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 15.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist,
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = formatTimeMmSs(track.durationMs),
                    style = AcoustiQTypography.MonoBadge,
                    color = colors.textSecondary,
                )
            }

            // Frosted popup menu list
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .frostedPopupSurface(shape = RoundedCornerShape(18.dp))
                    .padding(vertical = 4.dp),
            ) {
                if (onToggleLike != null) {
                    PopupMenuRow(
                        icon = if (track.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        label = if (track.isLiked) "Liked" else "Like",
                        tint = if (track.isLiked) colors.fakeCoral else colors.textPrimary,
                        onClick = {
                            onToggleLike()
                            onDismiss()
                        },
                    )
                    PopupDivider()
                }

                PopupMenuRow(
                    icon = Icons.Rounded.PlayArrow,
                    label = "Play",
                    onClick = {
                        onPlay()
                        onDismiss()
                    },
                )
                PopupMenuRow(
                    icon = Icons.Rounded.QueuePlayNext,
                    label = "Play next",
                    onClick = {
                        onPlayNext()
                        onDismiss()
                    },
                )
                PopupMenuRow(
                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    label = "Add to queue",
                    onClick = {
                        onAddToQueue()
                        onDismiss()
                    },
                )
                if (onAddToPlaylist != null) {
                    PopupMenuRow(
                        icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        label = "Add to playlist",
                        onClick = {
                            onDismiss()
                            onAddToPlaylist()
                        },
                    )
                }

                if (onOpenAlbum != null || onOpenArtist != null) {
                    PopupDivider()
                }
                if (onOpenAlbum != null) {
                    PopupMenuRow(
                        icon = Icons.Rounded.Album,
                        label = "Open album",
                        subtitle = track.album,
                        onClick = {
                            onDismiss()
                            onOpenAlbum()
                        },
                    )
                }
                if (onOpenArtist != null) {
                    PopupMenuRow(
                        icon = Icons.Rounded.Person,
                        label = "Open artist",
                        subtitle = track.effectiveAlbumArtist,
                        onClick = {
                            onDismiss()
                            onOpenArtist()
                        },
                    )
                }

                PopupDivider()
                PopupMenuRow(
                    icon = Icons.Rounded.GraphicEq,
                    label = "Track info & specs",
                    subtitle = buildTrackSpecLine(track),
                    onClick = {
                        onDismiss()
                        onInspectDetails()
                    },
                )

                if (onDeleteTrack != null) {
                    PopupDivider()
                    PopupMenuRow(
                        icon = Icons.Rounded.DeleteOutline,
                        label = "Delete audio file",
                        tint = colors.fakeCoral,
                        onClick = {
                            onDismiss()
                            onDeleteTrack()
                        },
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

@Composable
private fun PopupDivider() {
    val colors = LocalAcoustiQColors.current
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = colors.hairline,
        thickness = 0.5.dp,
    )
}

@Composable
private fun PopupMenuRow(
    icon: ImageVector,
    label: String,
    subtitle: String? = null,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val resolvedTint = tint ?: colors.textPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = resolvedTint,
            modifier = Modifier.size(20.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = label,
                style = AcoustiQTypography.RowTitle.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = resolvedTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
