package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.library.LibraryGapsSummary
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

/** Quiet flat summary row for missing covers, lyrics, genre, and year inside Library & Folders. */
@Composable
internal fun LibraryGapsRow(
    gaps: LibraryGapsSummary,
    hasTracks: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val subtitle = when {
        !hasTracks -> "Scan a folder to check missing info"
        gaps.allTagged -> "All tracks tagged"
        else -> buildList {
            if (gaps.noCover > 0) add("${gaps.noCover} no cover")
            if (gaps.noLyrics > 0) add("${gaps.noLyrics} no lyrics")
            if (gaps.noGenre > 0) add("${gaps.noGenre} no genre")
            if (gaps.noYear > 0) add("${gaps.noYear} no year")
        }.joinToString(" · ")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = hasTracks, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = "Library gaps",
                style = AcoustiQTypography.RowTitle.copy(fontSize = 15.sp),
                color = colors.textPrimary,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                style = AcoustiQTypography.RowSubtitle.copy(
                    fontSize = 12.5.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = if (hasTracks && gaps.allTagged) colors.genuineEmerald else colors.textSecondary,
                maxLines = 2,
            )
        }
        if (hasTracks) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
