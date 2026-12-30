package com.clashprojects.acoustiq.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.clashprojects.acoustiq.network.NetworkCleartextPolicy
import com.clashprojects.acoustiq.network.NetworkShareConfig
import com.clashprojects.acoustiq.network.NetworkShareManager
import com.clashprojects.acoustiq.network.NetworkShareType
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlinx.coroutines.launch

/**
 * Flat Network Shares group inside Settings -> Library & Folders.
 * Never scans the LAN automatically; connects only to servers the user adds.
 */
@Composable
internal fun NetworkSharesSection(
    shares: List<NetworkShareConfig>,
    manager: NetworkShareManager,
    onBrowseShare: (NetworkShareConfig) -> Unit,
    onMessage: (String) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    var editorTarget by remember { mutableStateOf<EditorState?>(null) }
    var pendingDelete by remember { mutableStateOf<NetworkShareConfig?>(null) }

    SettingsGroupLabel("Network shares")
    SettingsGroupCard {
        shares.forEachIndexed { idx, share ->
            if (idx > 0) HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onBrowseShare(share) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = share.name,
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 15.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(share.type.label)
                            append(" · ")
                            append(share.endpoint.removePrefix("https://").removePrefix("http://"))
                        },
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "Edit",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { editorTarget = EditorState.Edit(share) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                Text(
                    text = "Browse",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onBrowseShare(share) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }
        if (shares.isNotEmpty()) {
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
        }
        SettingsLinkRow(
            title = "Add WebDAV server",
            subtitle = "Connect to a home PC, NAS, or HTTPS server",
            titleColor = colors.accent,
            onClick = { editorTarget = EditorState.New },
        )
    }

    editorTarget?.let { state ->
        WebDavServerDialog(
            existing = (state as? EditorState.Edit)?.config,
            manager = manager,
            onDismiss = { editorTarget = null },
            onSaved = { msg ->
                editorTarget = null
                onMessage(msg)
            },
            onRequestRemove = { cfg ->
                editorTarget = null
                pendingDelete = cfg
            },
        )
    }

    pendingDelete?.let { cfg ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = colors.surface,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = "Remove ${cfg.name}?",
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 17.sp),
                    color = colors.textPrimary,
                )
            },
            text = {
                Text(
                    text = "Deletes this saved server and its encrypted login from this device. Music on the server is untouched.",
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 13.5.sp),
                    color = colors.textSecondary,
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        manager.store.removeShare(cfg.id)
                        pendingDelete = null
                        onMessage("Removed ${cfg.name}")
                    },
                ) {
                    Text("Remove", color = colors.fakeCoral, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}

private sealed interface EditorState {
    data object New : EditorState
    data class Edit(val config: NetworkShareConfig) : EditorState
}

@Composable
private fun WebDavServerDialog(
    existing: NetworkShareConfig?,
    manager: NetworkShareManager,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit,
    onRequestRemove: (NetworkShareConfig) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val scope = rememberCoroutineScope()

    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var serverUrl by remember(existing?.id) { mutableStateOf(existing?.endpoint.orEmpty()) }
    var folderPath by remember(existing?.id) { mutableStateOf(existing?.basePath.orEmpty()) }
    var username by remember(existing?.id) { mutableStateOf(existing?.username.orEmpty()) }
    // Pre-fill saved password masked in memory so Edit clearly reflects what is saved.
    var password by remember(existing?.id) {
        mutableStateOf(if (existing != null && existing.hasPassword) manager.store.getPassword(existing.id) else "")
    }
    var showPassword by remember(existing?.id) { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }

    DisposableEffect(existing?.id) {
        onDispose { password = "" }
    }

    fun candidateConfig(): NetworkShareConfig = NetworkShareConfig(
        id = existing?.id ?: "preview",
        name = name.trim().ifBlank { serverUrl.trim() },
        type = NetworkShareType.WEBDAV,
        endpoint = serverUrl.trim().trimEnd('/'),
        basePath = folderPath.trim(),
        username = username.trim(),
        hasPassword = password.isNotEmpty(),
    )

    // Fixed-width solid Dialog avoids AlertDialog wrap-content resize jitter while typing.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(colors.surface)
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(22.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (existing == null) "Add WebDAV server" else "Edit WebDAV server",
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 18.sp),
                    color = colors.textPrimary,
                )
                Text(
                    text = "Connects only to servers you add on your local network or HTTPS.",
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                    color = colors.textSecondary,
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Label (optional)") },
                        placeholder = { Text("Home NAS") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("Server URL") },
                        placeholder = { Text("http://192.168.1.10:8080/music") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = folderPath,
                        onValueChange = { folderPath = it },
                        label = { Text("Start folder (optional)") },
                        placeholder = { Text("FLAC") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password (optional)") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password",
                                    tint = colors.textSecondary,
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (testing) "Testing..." else "Test connection",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .border(0.5.dp, colors.hairline, RoundedCornerShape(8.dp))
                            .background(colors.accent.copy(alpha = 0.08f))
                            .clickable(enabled = !testing) {
                                val urlError = NetworkCleartextPolicy.checkUrl(serverUrl)
                                if (urlError != null) {
                                    statusIsError = true
                                    statusText = urlError
                                    return@clickable
                                }
                                testing = true
                                statusText = null
                                scope.launch {
                                    val result = manager.testConnection(candidateConfig(), password)
                                    testing = false
                                    result.onSuccess {
                                        statusIsError = false
                                        statusText = "Connected"
                                    }.onFailure { err ->
                                        statusIsError = true
                                        statusText = err.message ?: "Could not connect"
                                    }
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                    if (existing != null) {
                        Text(
                            text = "Remove",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.fakeCoral,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onRequestRemove(existing) }
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                        )
                    }
                }

                statusText?.let { msg ->
                    Text(
                        text = msg,
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp),
                        color = if (statusIsError) colors.fakeCoral else colors.genuineEmerald,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = colors.textSecondary)
                    }
                    TextButton(
                        onClick = {
                            val urlError = NetworkCleartextPolicy.checkUrl(serverUrl)
                            if (urlError != null) {
                                statusIsError = true
                                statusText = urlError
                                return@TextButton
                            }
                            val saved = manager.store.saveShare(
                                existingId = existing?.id,
                                name = name,
                                type = NetworkShareType.WEBDAV,
                                endpoint = serverUrl,
                                basePath = folderPath,
                                username = username,
                                password = password.takeIf { it.isNotEmpty() },
                                keepExistingPassword = false,
                            )
                            onSaved(if (existing == null) "Saved ${saved.name}" else "Updated ${saved.name}")
                        },
                    ) {
                        Text("Save", color = colors.accent, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
