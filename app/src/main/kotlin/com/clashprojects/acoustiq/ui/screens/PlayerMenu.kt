package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.playback.PlaybackController.SleepTimerState
import com.clashprojects.acoustiq.ui.chrome.formatTimeMmSs
import com.clashprojects.acoustiq.ui.components.AnchoredFrostPopover
import com.clashprojects.acoustiq.ui.components.AnimatedOverlayPresence
import com.clashprojects.acoustiq.ui.components.PopupMenuActionRow
import com.clashprojects.acoustiq.ui.components.PopupMenuDivider
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

/** Menu behind the three dots of the player. */
@Composable
internal fun PlayerMenu(
    visible: Boolean,
    anchor: Rect?,
    sleepTimer: SleepTimerState,
    lyricsOpen: Boolean = false,
    onDismiss: () -> Unit,
    onToggleLyrics: (() -> Unit)? = null,
    onOpenSleepTimer: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenSignalPath: () -> Unit,
    onCustomizePlayer: (() -> Unit)? = null,
    onOpenCoverAndLyrics: (() -> Unit)? = null,
    onEditInfo: (() -> Unit)? = null,
    onOpenTrackOptions: () -> Unit,
) {
    AnimatedOverlayPresence(visible = visible) {
        val timerSubtitle = when {
            sleepTimer.isActive && sleepTimer.endOfTrack -> "End of track"
            sleepTimer.isActive -> formatTimeMmSs(sleepTimer.remainingMs)
            else -> null
        }
        val menuColors = LocalAcoustiQColors.current
        AnchoredFrostPopover(
            anchorBoundsInWindow = anchor,
            onDismiss = onDismiss,
            width = 228.dp,
        ) {
            PopupMenuActionRow(
                icon = Icons.Rounded.Bedtime,
                label = "Sleep timer",
                subtitle = timerSubtitle,
                tint = if (sleepTimer.isActive) menuColors.accent else null,
                onClick = {
                    onDismiss()
                    onOpenSleepTimer()
                },
            )
            PopupMenuActionRow(
                icon = Icons.Rounded.Headphones,
                label = "Audio output",
                onClick = {
                    onDismiss()
                    onOpenAudioOutput()
                },
            )
            PopupMenuActionRow(
                icon = Icons.Rounded.GraphicEq,
                label = "Signal path",
                onClick = {
                    onDismiss()
                    onOpenSignalPath()
                },
            )
            if (onToggleLyrics != null) {
                PopupMenuActionRow(
                    icon = Icons.Rounded.Lyrics,
                    label = if (lyricsOpen) "Close lyrics" else "Lyrics",
                    onClick = {
                        onDismiss()
                        onToggleLyrics()
                    },
                )
            }
            if (onOpenCoverAndLyrics != null) {
                PopupMenuActionRow(
                    icon = Icons.Rounded.Image,
                    label = "Cover & lyrics",
                    onClick = {
                        onDismiss()
                        onOpenCoverAndLyrics()
                    },
                )
            }
            if (onEditInfo != null) {
                PopupMenuActionRow(
                    icon = Icons.Rounded.Edit,
                    label = "Edit info",
                    onClick = {
                        onDismiss()
                        onEditInfo()
                    },
                )
            }
            if (onCustomizePlayer != null) {
                PopupMenuActionRow(
                    icon = Icons.Rounded.DashboardCustomize,
                    label = "Customize player",
                    tint = menuColors.accent,
                    onClick = {
                        onDismiss()
                        onCustomizePlayer()
                    },
                )
            }
            PopupMenuDivider()
            PopupMenuActionRow(
                icon = Icons.Rounded.MoreVert,
                label = "Track options",
                onClick = {
                    onDismiss()
                    onOpenTrackOptions()
                },
            )
        }
    }
}

/** Close button, sleep timer or title, and the menu button. */
@Composable
internal fun PlayerTopBar(
    sleepTimer: SleepTimerState,
    glassMode: GlassMode,
    onClose: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenMenu: () -> Unit,
    onMenuPlaced: (Rect) -> Unit,
    underHeaderContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),

        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerGlassCircleButton(
            onClick = onClose,
            glassMode = glassMode,
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Close Now Playing",
                tint = OverArtPrimary,
                modifier = Modifier.size(24.dp),
            )
        }

        if (sleepTimer.isActive) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    .clickable { onOpenSleepTimer() }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bedtime,
                    contentDescription = "Sleep Timer",
                    tint = OverArtPrimary,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = if (sleepTimer.endOfTrack) "End of track" else formatTimeMmSs(sleepTimer.remainingMs),
                    style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.sp),
                    color = OverArtPrimary,
                    maxLines = 1,
                )
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Now Playing",
                    style = AcoustiQTypography.RowTitle.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = OverArtSecondary,
                    maxLines = 1,
                )
                underHeaderContent?.invoke()
            }
        }

        PlayerGlassCircleButton(
            onClick = onOpenMenu,
            glassMode = glassMode,
            modifier = Modifier.onGloballyPositioned { coords ->
                onMenuPlaced(coords.boundsInWindow())
            },
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Player Menu",
                tint = OverArtPrimary,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}
