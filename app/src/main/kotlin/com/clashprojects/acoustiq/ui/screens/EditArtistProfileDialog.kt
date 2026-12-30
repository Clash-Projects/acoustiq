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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.clashprojects.acoustiq.online.MediaOverrideStore
import com.clashprojects.acoustiq.online.OnlineMediaCoordinator
import com.clashprojects.acoustiq.ui.components.EnableOnlineLookupDialog
import com.clashprojects.acoustiq.ui.components.ImageCropperDialog
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlinx.coroutines.launch
import java.io.File

@Composable
internal fun EditArtistProfileDialog(
    artistKey: String,
    artistName: String,
    initialImageUri: String?,
    onlinePhotoFile: File?,
    initialBio: String,
    onlineBio: String,
    onlineMediaEnabled: Boolean,
    wifiOnly: Boolean,
    onEnableOnlineMedia: () -> Unit,
    onSave: (imageUri: String?, bio: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalAcoustiQColors.current
    val scope = rememberCoroutineScope()
    var imageUri by remember(artistKey) { mutableStateOf(initialImageUri) }
    var pendingCropUri by remember(artistKey) { mutableStateOf<Uri?>(null) }
    var bio by remember(artistKey) { mutableStateOf(initialBio) }
    var isSearching by remember(artistKey) { mutableStateOf(false) }
    var searchNote by remember(artistKey) { mutableStateOf<String?>(null) }
    var showEnableNotice by remember(artistKey) { mutableStateOf(false) }
    var clearedOnline by remember(artistKey) { mutableStateOf(false) }

    val hasChanges = imageUri != initialImageUri || bio.trim() != initialBio.trim()
    val hasAnyCustomOrOnlinePhoto = !imageUri.isNullOrBlank() || (onlinePhotoFile != null && !clearedOnline)

    val pickPhoto = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            pendingCropUri = uri
        }
    }

    fun runOnlineSearch() {
        scope.launch {
            isSearching = true
            searchNote = null
            clearedOnline = false
            val result = OnlineMediaCoordinator.searchArtistExtrasInteractive(
                context = context,
                artistKey = artistKey,
                artistName = artistName,
                wifiOnly = wifiOnly,
            )
            isSearching = false
            searchNote = when {
                result.networkBlocked -> if (wifiOnly) "Connect to Wi-Fi to search" else "No internet connection"
                result.foundPhoto && result.foundBio -> "Updated photo and bio"
                result.foundPhoto -> "Updated artist photo"
                result.foundBio -> "Updated artist bio"
                else -> "No artist photo or bio found"
            }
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
                        val previewModel: Any? = imageUri?.takeIf { it.isNotBlank() }
                            ?: onlinePhotoFile?.takeIf { !clearedOnline }
                        if (previewModel != null) {
                            val req = if (previewModel is File) {
                                coil.request.ImageRequest.Builder(context)
                                    .data(previewModel)
                                    .memoryCacheKey("artist_dlg_${artistKey}_${previewModel.lastModified()}")
                                    .diskCacheKey("artist_dlg_${artistKey}_${previewModel.lastModified()}")
                                    .build()
                            } else {
                                previewModel
                            }
                            AsyncImage(
                                model = req,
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
                        Text(
                            text = if (isSearching) "Searching..." else "Search photo & bio online",
                            style = AcoustiQTypography.MonoBadge.copy(fontSize = 12.sp),
                            color = colors.textPrimary,
                            modifier = Modifier.clickable(enabled = !isSearching) {
                                if (onlineMediaEnabled) runOnlineSearch() else showEnableNotice = true
                            },
                        )
                        if (hasAnyCustomOrOnlinePhoto) {
                            Text(
                                text = "Use album cover",
                                style = AcoustiQTypography.MonoBadge,
                                color = colors.textSecondary,
                                modifier = Modifier.clickable {
                                    imageUri = null
                                    clearedOnline = true
                                    MediaOverrideStore.clearOnlineArtistMedia(context, artistKey)
                                },
                            )
                        }
                    }
                }
                if (!searchNote.isNullOrBlank()) {
                    Text(
                        text = searchNote!!,
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                        color = colors.textSecondary,
                    )
                }
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Artist bio (optional)", color = colors.textSecondary) },
                    placeholder = if (onlineBio.isNotBlank()) {
                        { Text("Using online bio", color = colors.textSecondary.copy(alpha = 0.7f)) }
                    } else null,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "Not what you expected? It can happen. Choose or upload your own.",
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    color = colors.textSecondary,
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

    if (showEnableNotice) {
        EnableOnlineLookupDialog(
            onConfirm = {
                showEnableNotice = false
                onEnableOnlineMedia()
                runOnlineSearch()
            },
            onDismiss = { showEnableNotice = false },
        )
    }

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
