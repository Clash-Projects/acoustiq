package com.clashprojects.acoustiq.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

/**
 * Pure input validation for [EditTrackInfoDialog].
 */
data class EditTrackInfoInput(
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val genre: String,
    val year: Int,
    val trackNumber: Int,
)

internal fun validateEditTrackInfo(
    title: String,
    yearText: String,
    trackNumberText: String,
): String? {
    if (title.trim().isEmpty()) return "Title cannot be empty"
    val cleanYear = yearText.trim()
    if (cleanYear.isNotEmpty()) {
        val parsed = cleanYear.toIntOrNull()
        if (parsed == null || (parsed != 0 && parsed !in 1000..2100)) {
            return "Enter a valid year (1000–2100) or leave blank"
        }
    }
    val cleanNo = trackNumberText.trim()
    if (cleanNo.isNotEmpty()) {
        val parsed = cleanNo.toIntOrNull()
        if (parsed == null || parsed < 0 || parsed > 9999) {
            return "Enter a valid track number (1–9999) or leave blank"
        }
    }
    return null
}

/** Opaque in-app metadata editor. Edits stay strictly inside AcoustiQ's database. */
@Composable
fun EditTrackInfoDialog(
    track: AudioTrack,
    hasOverride: Boolean,
    onSave: (EditTrackInfoInput) -> Unit,
    onResetToFileInfo: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }
    var album by remember(track.id) { mutableStateOf(track.album) }
    var albumArtist by remember(track.id) { mutableStateOf(track.albumArtist) }
    var genre by remember(track.id) { mutableStateOf(track.genre) }
    var yearText by remember(track.id) { mutableStateOf(if (track.year > 0) track.year.toString() else "") }
    var trackNoText by remember(track.id) { mutableStateOf(if (track.trackNumber > 0) track.trackNumber.toString() else "") }
    var errorMessage by remember(track.id) { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.hairline,
        focusedLabelColor = colors.accent,
        unfocusedLabelColor = colors.textSecondary,
        cursorColor = colors.accent,
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .heightIn(max = 680.dp)
                .imePadding()
                .clip(RoundedCornerShape(24.dp))
                .background(colors.surfaceElevated)
                .border(0.75.dp, colors.hairline, RoundedCornerShape(24.dp))
                .padding(20.dp),
        ) {
            Text(
                text = "Edit info",
                style = AcoustiQTypography.RowTitle.copy(fontSize = 19.sp, fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Saved only inside AcoustiQ. Your audio file is never modified.",
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp),
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; errorMessage = null },
                    label = { Text("Title") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text("Artist") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = album,
                    onValueChange = { album = it },
                    label = { Text("Album") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = albumArtist,
                    onValueChange = { albumArtist = it },
                    label = { Text("Album artist") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = genre,
                    onValueChange = { genre = it },
                    label = { Text("Genre") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = yearText,
                        onValueChange = { yearText = it.filter(Char::isDigit).take(4); errorMessage = null },
                        label = { Text("Year") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = trackNoText,
                        onValueChange = { trackNoText = it.filter(Char::isDigit).take(4); errorMessage = null },
                        label = { Text("Track #") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f),
                    )
                }
                errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                        color = colors.fakeCoral,
                    )
                }
            }

            if (hasOverride) {
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = onResetToFileInfo,
                    modifier = Modifier.align(Alignment.Start),
                ) {
                    Text(
                        text = "Reset to file info",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 13.sp),
                        color = colors.textSecondary,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = colors.textSecondary)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        val err = validateEditTrackInfo(title, yearText, trackNoText)
                        if (err != null) {
                            errorMessage = err
                        } else {
                            onSave(
                                EditTrackInfoInput(
                                    title = title.trim(),
                                    artist = artist.trim(),
                                    album = album.trim(),
                                    albumArtist = albumArtist.trim(),
                                    genre = genre.trim(),
                                    year = yearText.trim().toIntOrNull() ?: 0,
                                    trackNumber = trackNoText.trim().toIntOrNull() ?: 0,
                                ),
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Save", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
