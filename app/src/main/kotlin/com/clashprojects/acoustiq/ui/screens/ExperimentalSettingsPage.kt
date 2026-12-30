package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.settings.AppSettingsState
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

/**
 * Opt-in sub-screen for higher-risk or fuzzy helpers (all OFF by default).
 * Never modifies original audio files; database overrides can always be reset.
 */
@Composable
fun ExperimentalSettingsPage(
    settings: AppSettingsState,
    showBack: Boolean,
    onBack: () -> Unit,
    onToggleFillMissingInfo: (Boolean) -> Unit,
    onToggleOfferHiResCovers: (Boolean) -> Unit,
    onToggleFetchArtistProfiles: (Boolean) -> Unit,
    onToggleFilenameGuesser: (Boolean) -> Unit,
) {
    val colors = LocalAcoustiQColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        SettingsHeaderBar(title = "Experimental", showBack = showBack, onBack = onBack)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = colors.textSecondary.copy(alpha = 0.72f),
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(15.dp),
            )
            Text(
                text = "Optional features that may occasionally mismatch or change in future updates. Your original music files are never modified.",
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                color = colors.textSecondary,
            )
        }

        SettingsGroupLabel("Online helpers")
        SettingsGroupCard {
            SettingsToggleRow(
                title = "Fill missing song info",
                subtitle = "Fills blank genre, year, album, album artist, and track number only.",
                checked = settings.expFillMissingInfo,
                onCheckedChange = onToggleFillMissingInfo,
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            SettingsToggleRow(
                title = "Offer higher-res cover replacements",
                subtitle = "Suggest sharper art when embedded cover is under 500 px.",
                checked = settings.expOfferHiResCovers,
                onCheckedChange = onToggleOfferHiResCovers,
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            SettingsToggleRow(
                title = "Fetch artist photos & bios",
                subtitle = "Loads artist photos and short bios when opening an artist page.",
                checked = settings.expFetchArtistProfiles,
                onCheckedChange = onToggleFetchArtistProfiles,
            )
        }

        SettingsGroupLabel("Offline helpers")
        SettingsGroupCard {
            SettingsToggleRow(
                title = "Filename-to-tag guesser",
                subtitle = "Preview guesses from paths like Artist/Album/01 - Title.flac.",
                checked = settings.expFilenameTagGuesser,
                onCheckedChange = onToggleFilenameGuesser,
            )
        }
    }
}
