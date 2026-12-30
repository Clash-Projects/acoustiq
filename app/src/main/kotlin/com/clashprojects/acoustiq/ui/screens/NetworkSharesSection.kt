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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
    var showSetupGuide by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 22.dp, bottom = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Network shares",
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textSecondary,
        )
        Text(
            text = "How to set up",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = colors.accent,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable { showSetupGuide = true }
                .padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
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
            onOpenGuide = { showSetupGuide = true },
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

    if (showSetupGuide) {
        NetworkSetupGuideDialog(onDismiss = { showSetupGuide = false })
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
    onOpenGuide: () -> Unit,
    onSaved: (String) -> Unit,
    onRequestRemove: (NetworkShareConfig) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val scope = rememberCoroutineScope()

    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var serverUrl by remember(existing?.id) { mutableStateOf(existing?.endpoint.orEmpty()) }
    var folderPath by remember(existing?.id) { mutableStateOf(existing?.basePath.orEmpty()) }
    var username by remember(existing?.id) { mutableStateOf(existing?.username.orEmpty()) }
    // Pre-fill saved password masked in memory so Edit reflects what is stored.
    var password by remember(existing?.id) {
        mutableStateOf(if (existing != null && existing.hasPassword) manager.store.getPassword(existing.id) else "")
    }
    var showPassword by remember(existing?.id) { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var statusOk by remember { mutableStateOf(false) }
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

    // Fixed-width solid Dialog keeps typing smooth with zero AlertDialog resize jitter.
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
                    .heightIn(max = 650.dp)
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (existing == null) "Add WebDAV server" else "Edit WebDAV server",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 18.sp),
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "Setup help",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onOpenGuide)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }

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
                    MinimalField(
                        label = "Server URL",
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        placeholder = "http://192.168.1.10:8080/music",
                        keyboardType = KeyboardType.Uri,
                    )
                    MinimalField(
                        label = "Label",
                        value = name,
                        onValueChange = { name = it },
                        placeholder = "Home NAS (optional)",
                    )
                    MinimalField(
                        label = "Username",
                        value = username,
                        onValueChange = { username = it },
                        placeholder = "Optional",
                    )
                    MinimalField(
                        label = "Password",
                        value = password,
                        onValueChange = { password = it },
                        placeholder = "Optional",
                        keyboardType = KeyboardType.Password,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailing = {
                            IconButton(
                                onClick = { showPassword = !showPassword },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        },
                    )
                    MinimalField(
                        label = "Start folder",
                        value = folderPath,
                        onValueChange = { folderPath = it },
                        placeholder = "Optional (example: FLAC)",
                    )
                }

                // Full-width tonal test button; optional so offline servers can still be saved.
                val testBg = when {
                    statusOk -> colors.genuineEmerald.copy(alpha = if (colors.isDark) 0.16f else 0.12f)
                    statusText != null -> colors.fakeCoral.copy(alpha = if (colors.isDark) 0.15f else 0.10f)
                    else -> colors.textPrimary.copy(alpha = if (colors.isDark) 0.08f else 0.06f)
                }
                val testInk = when {
                    statusOk -> colors.genuineEmerald
                    statusText != null -> colors.fakeCoral
                    else -> colors.textPrimary
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(testBg)
                        .clickable(enabled = !testing) {
                            val urlError = NetworkCleartextPolicy.checkUrl(serverUrl)
                            if (urlError != null) {
                                statusOk = false
                                statusText = urlError
                                return@clickable
                            }
                            testing = true
                            statusOk = false
                            statusText = null
                            scope.launch {
                                val result = manager.testConnection(candidateConfig(), password)
                                testing = false
                                result.onSuccess {
                                    statusOk = true
                                    statusText = "Connected"
                                }.onFailure { err ->
                                    statusOk = false
                                    statusText = err.message ?: "Could not connect"
                                }
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (testing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "  Testing...",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                        )
                    } else if (statusOk) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = colors.genuineEmerald,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "  Connected",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.genuineEmerald,
                        )
                    } else {
                        Text(
                            text = if (statusText != null) "Test again" else "Test connection",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = testInk,
                        )
                    }
                }

                if (!statusOk && statusText != null) {
                    Text(
                        text = statusText.orEmpty(),
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp, lineHeight = 17.sp),
                        color = colors.fakeCoral,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (existing != null) {
                        Text(
                            text = "Remove",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.fakeCoral,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onRequestRemove(existing) }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                        )
                    } else {
                        Box(modifier = Modifier)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = onDismiss) {
                            Text("Cancel", color = colors.textSecondary)
                        }
                        TextButton(
                            onClick = {
                                val urlError = NetworkCleartextPolicy.checkUrl(serverUrl)
                                if (urlError != null) {
                                    statusOk = false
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
}

@Composable
private fun MinimalField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = LocalAcoustiQColors.current
    var focused by remember { mutableStateOf(false) }
    val borderColor = if (focused) colors.accent else colors.hairline
    val bgColor = if (colors.isDark) Color(0xFF14171B) else colors.canvas

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textSecondary,
            modifier = Modifier.padding(start = 2.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(bgColor)
                .border(if (focused) 1.dp else 0.5.dp, borderColor, RoundedCornerShape(12.dp))
                .padding(start = 12.dp, end = if (trailing != null) 4.dp else 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 14.sp),
                        color = colors.textSecondary.copy(alpha = 0.58f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = AcoustiQTypography.RowTitle.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                        color = colors.textPrimary,
                    ),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    visualTransformation = visualTransformation,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused },
                )
            }
            trailing?.invoke()
        }
    }
}

@Composable
private fun NetworkSetupGuideDialog(onDismiss: () -> Unit) {
    val colors = LocalAcoustiQColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = "How to set up WebDAV",
                style = AcoustiQTypography.RowTitle.copy(fontSize = 17.sp),
                color = colors.textPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GuidePoint(
                    title = "1. Same Wi-Fi or HTTPS",
                    body = "Put your computer or NAS and this device on the same Wi-Fi. Remote servers require HTTPS.",
                )
                GuidePoint(
                    title = "2. Turn on WebDAV",
                    body = "Enable WebDAV on your NAS, Nextcloud, or a WebDAV server app on Windows, macOS, or Linux, then copy its address and port.",
                )
                GuidePoint(
                    title = "3. Sign-in stays private",
                    body = "Username and password are optional. Saved logins are encrypted on this device and left out of backups.",
                )
                GuidePoint(
                    title = "4. Temporary cache",
                    body = "Songs download briefly while playing and never change your server files. Clear them anytime in Settings > Storage.",
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Got it", color = colors.accent, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
private fun GuidePoint(title: String, body: String) {
    val colors = LocalAcoustiQColors.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = AcoustiQTypography.RowTitle.copy(fontSize = 13.5.sp),
            color = colors.textPrimary,
        )
        Text(
            text = body,
            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
            color = colors.textSecondary,
        )
    }
}
