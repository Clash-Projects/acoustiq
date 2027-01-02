package com.clashprojects.acoustiq.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.library.LibraryFormatFilter
import com.clashprojects.acoustiq.library.LibraryGapsSummary
import com.clashprojects.acoustiq.online.BatchCoverState
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

/** Flat, zero-blur bottom sheet listing exact library gaps with one-tap jumps to filtered Library views. */
@Composable
fun LibraryGapsSheet(
    gaps: LibraryGapsSummary,
    onlineMediaEnabled: Boolean,
    batchCoverState: BatchCoverState,
    onJumpToFilter: (LibraryFormatFilter) -> Unit,
    onFetchMissingCovers: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.48f))
            .clickable(interactionSource = null, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(colors.surfaceElevated)
                .border(0.75.dp, colors.hairline, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clickable(interactionSource = null, indication = null) {}
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .navigationBarsPadding(),
        ) {
            Text(
                text = "Library gaps",
                style = AcoustiQTypography.RowTitle.copy(fontSize = 19.sp, fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (gaps.allTagged) "All tracks tagged" else "Tap a row to open those tracks in Library.",
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 13.sp),
                color = if (gaps.allTagged) colors.genuineEmerald else colors.textSecondary,
            )
            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surface)
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp)),
            ) {
                GapJumpRow("No cover", gaps.noCover, onClick = { onJumpToFilter(LibraryFormatFilter.NO_COVER) })
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                GapJumpRow("No lyrics", gaps.noLyrics, onClick = { onJumpToFilter(LibraryFormatFilter.NO_LYRICS) })
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                GapJumpRow("No genre", gaps.noGenre, onClick = { onJumpToFilter(LibraryFormatFilter.NO_GENRE) })
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                GapJumpRow("No year", gaps.noYear, onClick = { onJumpToFilter(LibraryFormatFilter.NO_YEAR) })
            }

            if (onlineMediaEnabled && gaps.noCover > 0) {
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onFetchMissingCovers,
                    enabled = !batchCoverState.isRunning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val label = if (batchCoverState.isRunning && batchCoverState.total > 0) {
                        "Fetching covers ${batchCoverState.done}/${batchCoverState.total}"
                    } else {
                        "Fetch missing covers"
                    }
                    Text(label, fontWeight = FontWeight.SemiBold)
                }
            }
            batchCoverState.summary?.let { summary ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = summary,
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                    color = colors.textSecondary,
                )
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun GapJumpRow(
    label: String,
    count: Int,
    onClick: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = count > 0, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = AcoustiQTypography.RowTitle.copy(fontSize = 14.5.sp),
            color = if (count > 0) colors.textPrimary else colors.textSecondary,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = count.toString(),
                style = AcoustiQTypography.RowSubtitle.copy(
                    fontSize = 13.5.sp,
                    fontFeatureSettings = "tnum",
                    fontWeight = if (count > 0) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = if (count > 0) colors.textPrimary else colors.textSecondary,
            )
            if (count > 0) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
