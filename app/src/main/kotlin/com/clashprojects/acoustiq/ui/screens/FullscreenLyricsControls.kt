package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.clashprojects.acoustiq.ui.theme.AcoustiQIcons
import com.clashprojects.acoustiq.ui.theme.GlassMode

/** Slim control row under full screen lyrics. */
@Composable
internal fun FullscreenLyricsControls(
    isPlaying: Boolean,
    enabled: Boolean,
    glassMode: GlassMode,
    onOpenLyricsOptions: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onExit: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerGlassCircleButton(
            onClick = onOpenLyricsOptions,
            glassMode = glassMode,
            enabled = enabled,
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = "Lyrics Options",
                tint = OverArtPrimary,
                modifier = Modifier.size(19.dp),
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SkipButton(AcoustiQIcons.SkipPrevious, "Previous", onPrevious, buttonSize = 44.dp, iconSize = 27.dp, enabled = enabled)
            PlayPauseButton(
                isPlaying = isPlaying,
                onClick = onTogglePlayPause,
                width = 60.dp,
                height = 46.dp,
                iconSize = 24.dp,
                enabled = enabled,
            )
            SkipButton(AcoustiQIcons.SkipNext, "Next", onNext, buttonSize = 44.dp, iconSize = 27.dp, enabled = enabled)
        }
        PlayerGlassCircleButton(
            onClick = onExit,
            glassMode = glassMode,
            enabled = enabled,
        ) {
            Icon(
                imageVector = Icons.Rounded.FullscreenExit,
                contentDescription = "Exit Fullscreen",
                tint = OverArtPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
