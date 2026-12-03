package com.clashprojects.acoustiq.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.clashprojects.acoustiq.playback.SignalPathReport
import com.clashprojects.acoustiq.playback.SignalPathVerdict
import com.clashprojects.acoustiq.playback.StageState
import com.clashprojects.acoustiq.ui.chrome.TactileScrubber
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

/**
 * Signal chain inspection modal displaying bit-depth, rate, route, per-stage status,
 * and an optional compact scrubber when an active track is loaded.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignalPathDialog(
    signalPath: SignalPathReport,
    hasActiveTrack: Boolean = false,
    positionMs: Long = 0L,
    durationMs: Long = 0L,
    onSeek: ((Long) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val verdictColor = when (signalPath.verdict) {
        SignalPathVerdict.BIT_PERFECT -> colors.genuineEmerald
        SignalPathVerdict.DIRECT_TO_HAL -> colors.accent
        SignalPathVerdict.MIXED_OR_LOSSY -> colors.suspiciousAmber
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .guardSheetFromContentTouches(sheetState)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Signal Path",
                        style = AcoustiQTypography.ScreenTitle,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "${signalPath.verdict.label} · ${signalPath.outputBitDepth}-bit / ${signalPath.outputRateHz} Hz",
                        style = AcoustiQTypography.MonoTelemetry,
                        color = verdictColor,
                    )
                }
                Text(
                    text = "Done",
                    style = AcoustiQTypography.RowTitle,
                    color = colors.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }

            if (hasActiveTrack && onSeek != null && durationMs > 0L) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceElevated)
                        .border(0.5.dp, colors.hairline, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    TactileScrubber(
                        positionMs = positionMs,
                        durationMs = durationMs,
                        onSeek = onSeek,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceElevated)
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                signalPath.stages.forEach { stage ->
                    val dotColor = when (stage.state) {
                        StageState.PASSED, StageState.ACTIVE -> colors.genuineEmerald
                        StageState.BYPASSED -> colors.accent
                        StageState.LOSSY -> colors.suspiciousAmber
                        StageState.UNKNOWN -> colors.textSecondary
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = stage.title,
                                style = AcoustiQTypography.RowTitle,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (stage.detail.isNotBlank()) {
                                Text(
                                    text = stage.detail,
                                    style = AcoustiQTypography.RowSubtitle,
                                    color = colors.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Text(
                            text = stage.value,
                            style = AcoustiQTypography.MonoBadge,
                            color = dotColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
