package com.clashprojects.acoustiq.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.clashprojects.acoustiq.ui.components.ImageCropperDialog
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

@Composable
internal fun EditArtistProfileDialog(
    artistName: String,
    initialImageUri: String?,
    initialBio: String,
    onSave: (imageUri: String?, bio: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    var imageUri by remember(artistName) { mutableStateOf(initialImageUri) }
    var pendingCropUri by remember(artistName) { mutableStateOf<Uri?>(null) }
    var bio by remember(artistName) { mutableStateOf(initialBio) }
    val hasChanges = imageUri != initialImageUri || bio.trim() != initialBio.trim()

    val pickPhoto = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            pendingCropUri = uri
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textPrimary,
        title = {
            Text(text = artistName, style = AcoustiQTypography.RowTitle.copy(fontSize = 18.sp))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                            .clickable { pickPhoto.launch(arrayOf("image/*")) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!imageUri.isNullOrBlank()) {
                            AsyncImage(
                                model = imageUri,
                                contentDescription = artistName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = colors.accent,
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Choose artist photo",
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 14.sp),
                            color = colors.accent,
                            modifier = Modifier.clickable { pickPhoto.launch(arrayOf("image/*")) },
                        )
                        if (!imageUri.isNullOrBlank()) {
                            Text(
                                text = "Reset photo",
                                style = AcoustiQTypography.MonoBadge,
                                color = colors.textSecondary,
                                modifier = Modifier.clickable { imageUri = null },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Artist bio (optional)", color = colors.textSecondary) },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = hasChanges,
                onClick = {
                    onSave(imageUri, bio.trim())
                    onDismiss()
                },
            ) {
                Text(
                    text = "Save",
                    color = if (hasChanges) colors.accent else colors.textSecondary.copy(alpha = 0.45f),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textSecondary)
            }
        },
    )

    pendingCropUri?.let { cropUri ->
        ImageCropperDialog(
            sourceUri = cropUri,
            title = "Crop Artist Photo",
            circleGuide = true,
            onCropped = { cropped ->
                imageUri = cropped.toString()
                pendingCropUri = null
            },
            onDismiss = { pendingCropUri = null },
        )
    }
}
