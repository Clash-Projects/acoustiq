package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.lyrics.LyricsDocument
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.playback.SignalPathVerdict
import com.clashprojects.acoustiq.ui.chrome.LocalGlassMode
import com.clashprojects.acoustiq.ui.chrome.playerGlassSurface
import com.clashprojects.acoustiq.ui.components.AudioXRayPanel
import com.clashprojects.acoustiq.ui.components.QueueListContent
import com.clashprojects.acoustiq.ui.components.SyncedLyricsPanel
import com.clashprojects.acoustiq.ui.theme.AcoustiQColors
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.AppearanceState
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

private enum class TabletRightPane(val label: String) {
    LYRICS("Lyrics"),
    QUEUE("Queue"),
    XRAY("Signal Path"),
}

/** Right half of the player on wide screens: lyrics, queue, or signal path. */
@Composable
internal fun TabletPlayerPane(
    controller: PlaybackController,
    current: AudioTrack,
    lyrics: LyricsDocument,
    appearance: AppearanceState,
    overArtColors: AcoustiQColors,
    isPlaying: Boolean,
    onOpenLyricsOptions: () -> Unit,
    onSearchLyricsOnline: () -> Unit = {},
    onOpenSignalPath: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val glassMode = LocalGlassMode.current
    val queueState by controller.queueState.collectAsStateWithLifecycle()
    val signalPath by controller.signalPath.collectAsStateWithLifecycle()
    val xRay by controller.xRayMetrics.collectAsStateWithLifecycle()
    val lyricsOffsetMs by controller.lyricsOffsetMs.collectAsStateWithLifecycle()
    var pane by remember { mutableStateOf(TabletRightPane.LYRICS) }
    val hasLyrics = lyrics !is LyricsDocument.Empty

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .playerGlassSurface(
                        shape = RoundedCornerShape(12.dp),
                        glassMode = glassMode,
                    )
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TabletRightPane.entries.forEach { option ->
                    val active = option == pane
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(
                                if (active) Color.White else Color.Transparent,
                            )
                            .clickable { pane = option }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = option.label,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) Color(0xFF101114) else OverArtSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (pane == TabletRightPane.LYRICS && hasLyrics) {
                PlayerGlassCircleButton(
                    onClick = { onOpenLyricsOptions() },
                    glassMode = glassMode,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Lyrics options",
                        tint = OverArtPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        when (pane) {
            TabletRightPane.LYRICS -> CompositionLocalProvider(
                LocalAcoustiQColors provides overArtColors,
            ) {
                SyncedLyricsPanel(
                    trackKey = current.id,
                    document = lyrics,
                    snapshotFlow = controller.snapshot,
                    pendingRestorePositionMs = controller.pendingRestorePositionMs,
                    isPlaying = isPlaying,
                    isActive = pane == TabletRightPane.LYRICS,
                    isFullscreen = false,
                    lyricsOffsetMs = lyricsOffsetMs,
                    fontScale = appearance.lyricsFontScale,
                    centered = appearance.lyricsCentered,
                    lyricsStyle = appearance.lyricsStyle,
                    onSeek = { controller.seekTo(it) },
                    onSearchLyricsOnline = onSearchLyricsOnline,
                    modifier = Modifier.weight(1f),
                )
            }

            TabletRightPane.QUEUE -> QueueListContent(
                queueState = queueState,
                onJumpToIndex = { controller.jumpToQueueIndex(it) },
                onMoveItem = { from, to -> controller.moveQueueTrack(from, to) },
                onRemoveItem = { controller.removeQueueTrackAt(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surface.copy(alpha = 0.92f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp)),
            )

            TabletRightPane.XRAY -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AudioXRayPanel(metrics = xRay)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surface.copy(alpha = 0.92f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenSignalPath)
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Signal Path",
                            style = AcoustiQTypography.RowTitle,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = signalPath.verdict.label,
                            style = AcoustiQTypography.MonoBadge,
                            color = if (signalPath.verdict == SignalPathVerdict.BIT_PERFECT) {
                                colors.genuineEmerald
                            } else {
                                colors.accent
                            },
                        )
                    }
                    Text(
                        text = "Inspect >",
                        style = AcoustiQTypography.MonoBadge,
                        color = colors.accent,
                    )
                }
            }
        }
    }
}
