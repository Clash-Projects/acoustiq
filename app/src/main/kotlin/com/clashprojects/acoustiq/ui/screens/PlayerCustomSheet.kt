package com.clashprojects.acoustiq.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.ui.chrome.playerGlassSurface
import com.clashprojects.acoustiq.ui.components.AcoustiQSwitch
import com.clashprojects.acoustiq.ui.theme.AcoustiQIcons
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Top bar shown while customizing Now Playing: Presets | Edit, live header badge, Hidden restore, Reset, Done. */
@Composable
internal fun PlayerCustomizeTopBar(
    showPresetsTab: Boolean,
    glassMode: GlassMode,
    canReset: Boolean = true,
    hiddenZones: List<PlayerZone> = emptyList(),
    underHeaderContent: (@Composable () -> Unit)? = null,
    onRestoreZone: (PlayerZone) -> Unit = {},
    onSelectPresets: () -> Unit,
    onSelectEdit: () -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLight = LocalPlayerIsLightBg.current
    val fg = if (isLight) Color(0xFF0F141C) else Color.White
    val bg = if (isLight) Color.White else Color(0xFF0F141C)
    val pillTint = if (isLight) Color(0xFF0F141C).copy(alpha = 0.06f) else Color.White.copy(alpha = 0.12f)
    val flatFill = if (isLight) Color(0xFF0F141C).copy(alpha = 0.07f) else Color(0xFF17181C).copy(alpha = 0.78f)
    val border = if (isLight) Color(0xFF0F141C).copy(alpha = 0.12f) else Color.White.copy(alpha = 0.14f)
    var showHiddenMenu by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .playerGlassSurface(CircleShape, glassMode, pillTint, flatFill, border)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                TopSwitchChip("Presets", showPresetsTab, fg, bg, onSelectPresets)
                TopSwitchChip("Edit", !showPresetsTab, fg, bg, onSelectEdit)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (hiddenZones.isNotEmpty()) {
                    Box {
                        Text(
                            text = "Hidden (${hiddenZones.size})",
                            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                            color = if (isLight) Color(0xFFA66000) else Color(0xFFFFC266),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { showHiddenMenu = true }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                        DropdownMenu(
                            expanded = showHiddenMenu,
                            onDismissRequest = { showHiddenMenu = false },
                        ) {
                            hiddenZones.forEach { zone ->
                                DropdownMenuItem(
                                    text = { Text("Show ${zone.label}") },
                                    onClick = {
                                        showHiddenMenu = false
                                        onRestoreZone(zone)
                                    },
                                )
                            }
                        }
                    }
                }
                Text(
                    text = "Reset",
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                    color = OverArtSecondary,
                    modifier = Modifier
                        .alpha(if (canReset) 1f else 0.35f)
                        .clip(CircleShape)
                        .clickable(enabled = canReset, onClick = onReset)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(fg)
                        .clickable(onClick = onDone)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = "Done",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 12.5.sp),
                        color = bg,
                    )
                }
            }
        }
        underHeaderContent?.invoke()
    }
}

@Composable
private fun TopSwitchChip(
    label: String,
    active: Boolean,
    fg: Color,
    bg: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (active) fg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            style = AcoustiQTypography.RowTitle.copy(fontSize = 12.sp),
            color = if (active) bg else OverArtSecondary,
        )
    }
}

/** Full-width bottom sheet inspector with visual mini-previews, labeled rows, and sheet-hosted reorder buttons. */
@Composable
internal fun PlayerCustomInspectorSheet(
    showPresetsTab: Boolean,
    selectedZone: PlayerZone?,
    config: PlayerLayoutConfig,
    savedPresets: List<SavedPlayerPreset> = emptyList(),
    activeSavedPresetId: String? = null,
    qualityBadge: PlayerQualityBadge,
    coverTintColor: Color = Color(0xFF4A4E58),
    glassMode: GlassMode,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    onMoveZone: (PlayerZone, Int) -> Unit = { _, _ -> },
    onApplyPreset: (PlayerPreset) -> Unit,
    onApplySavedPreset: (SavedPlayerPreset) -> Unit = {},
    onSavePreset: (String) -> Unit = {},
    onDeletePreset: (String) -> Unit = {},
    onUpdateConfig: (PlayerLayoutConfig) -> Unit,
    onCloseZone: () -> Unit,
    onSheetTopMeasured: (Float) -> Unit = {},
    isEmbeddedPanel: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (!showPresetsTab && selectedZone == null) return

    val isLight = LocalPlayerIsLightBg.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val fg = if (isLight) Color(0xFF0F141C) else Color.White
    val sub = if (isLight) Color(0xFF0F141C).copy(alpha = 0.62f) else Color.White.copy(alpha = 0.62f)
    val accent = if (isLight) Color(0xFFA66000) else Color(0xFFFFC266)
    val sheetBg = if (isLight) Color.White.copy(alpha = 0.88f) else Color(0xFF151619).copy(alpha = 0.86f)
    val flatBg = if (isLight) Color(0xFFF5F6F8) else Color(0xFF141518)
    val cardBg = if (isLight) Color(0xFF0F141C).copy(alpha = 0.04f) else Color.White.copy(alpha = 0.06f)
    val border = if (isLight) Color(0xFF0F141C).copy(alpha = 0.12f) else Color.White.copy(alpha = 0.12f)
    val sheetShape = if (isEmbeddedPanel) {
        RoundedCornerShape(24.dp)
    } else {
        RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    }

    var iconSlot by remember { mutableIntStateOf(1) }
    var hintMessage by remember(selectedZone, showPresetsTab) { mutableStateOf("") }
    var shakeKey by remember { mutableStateOf<String?>(null) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var draftPresetName by remember { mutableStateOf("") }
    var pendingDeletePreset by remember { mutableStateOf<SavedPlayerPreset?>(null) }
    var isDraggingFadeStrength by remember(selectedZone, showPresetsTab) { mutableStateOf(false) }
    var fadeTapPeeking by remember(selectedZone, showPresetsTab) { mutableStateOf(false) }
    var fadePeekToken by remember(selectedZone, showPresetsTab) { mutableIntStateOf(0) }
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(fadePeekToken) {
        if (fadePeekToken > 0) {
            fadeTapPeeking = true
            delay(1050L)
            fadeTapPeeking = false
        }
    }

    val shouldPeekFade = !isEmbeddedPanel &&
        !showPresetsTab &&
        selectedZone == PlayerZone.ARTWORK &&
        config.artworkStyle == PlayerArtworkStyle.FULL_BLEED &&
        (isDraggingFadeStrength || fadeTapPeeking)
    val peekProgressState = animateFloatAsState(
        targetValue = if (shouldPeekFade) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (shouldPeekFade) 260 else 420,
            easing = FastOutSlowInEasing,
        ),
        label = "fadePeekProgress",
    )
    val sheetChromeAlphaMod = Modifier.graphicsLayer { alpha = 1f - peekProgressState.value }

    LaunchedEffect(hintMessage) {
        if (hintMessage.isNotEmpty()) {
            delay(1800L)
            hintMessage = ""
            shakeKey = null
        }
    }

    fun reject(key: String, message: String) {
        shakeKey = key
        hintMessage = message
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            shakeOffset.snapTo(0f)
            // Subtle ±2.5px horizontal nudge instead of an aggressive bounce.
            listOf(-2.5f, 2.5f, -1f, 0f).forEach { target ->
                shakeOffset.animateTo(target, tween(42))
            }
        }
    }

    val shakeMod: (String) -> Modifier = { key ->
        if (shakeKey == key) Modifier.graphicsLayer { translationX = shakeOffset.value } else Modifier
    }
    val movable = selectedZone != null && selectedZone in config.order
    val visibleSheetOrder = remember(config.order, config.badgePlacement, config.timeMode, config.bottomBarStyle) {
        config.order.filter { zone ->
            when (zone) {
                PlayerZone.BADGE -> config.badgePlacement == PlayerBadgePlacement.ABOVE_SEEKBAR
                PlayerZone.TIMESTAMPS -> config.timeMode != PlayerTimeMode.HIDDEN
                PlayerZone.BOTTOM -> config.bottomBarStyle != PlayerBottomBarStyle.HIDDEN
                else -> true
            }
        }
    }
    val seekbarTimersPaired = remember(visibleSheetOrder) {
        val sIdx = visibleSheetOrder.indexOf(PlayerZone.SEEKBAR)
        val tIdx = visibleSheetOrder.indexOf(PlayerZone.TIMESTAMPS)
        sIdx >= 0 && tIdx == sIdx + 1
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords -> onSheetTopMeasured(coords.boundsInWindow().top) }
            // Consume all taps on the sheet surface so clicks never pass through to hidden items underneath.
            .clickable(interactionSource = null, indication = null, onClick = {}),
    ) {
        // Sheet surface sits on its own fading sibling layer so Fade peek never shifts slider positions.
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { alpha = 1f - peekProgressState.value }
                .playerGlassSurface(sheetShape, glassMode, sheetBg, flatBg, border),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isEmbeddedPanel) {
                        Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 18.dp)
                    } else {
                        Modifier
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    },
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!isEmbeddedPanel) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .then(sheetChromeAlphaMod)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(fg.copy(alpha = 0.24f)),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().then(sheetChromeAlphaMod),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
            Text(
                text = if (showPresetsTab) "Presets" else selectedZone!!.label,
                style = AcoustiQTypography.RowTitle.copy(fontSize = 15.sp),
                color = fg,
            )

            if (showPresetsTab) {
                Text(
                    text = "Tap to preview",
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                    color = sub,
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (movable) {
                        SheetMoveButton(
                            icon = Icons.Rounded.ArrowUpward,
                            label = "Move up",
                            enabled = canMoveUp,
                            fg = fg,
                            border = border,
                            onClick = { onMoveZone(selectedZone, -1) },
                        )
                        SheetMoveButton(
                            icon = Icons.Rounded.ArrowDownward,
                            label = "Move down",
                            enabled = canMoveDown,
                            fg = fg,
                            border = border,
                            onClick = { onMoveZone(selectedZone, 1) },
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(fg)
                            .clickable(onClick = onCloseZone)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "Done",
                            style = AcoustiQTypography.RowTitle.copy(fontSize = 12.sp),
                            color = if (isLight) Color.White else Color(0xFF0F141C),
                        )
                    }
                }
            }
        }

        if (hintMessage.isNotEmpty()) {
            Text(
                text = hintMessage,
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                color = accent,
            )
        }

        if (showPresetsTab) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                listOf(PlayerPreset.BALANCED, PlayerPreset.POSTER, PlayerPreset.STUDIO).forEach { preset ->
                    val presetCfg = PlayerLayoutConfig.forPreset(preset)
                    VisualOptionCard(
                        label = preset.label,
                        active = config.preset == preset,
                        fg = fg,
                        cardBg = cardBg,
                        border = border,
                        accent = accent,
                        modifier = Modifier.weight(1f),
                        onClick = { onApplyPreset(preset) },
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 28.dp, height = 36.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.dp, border, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            when (presetCfg.artworkStyle) {
                                PlayerArtworkStyle.FULL_BLEED -> Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(22.dp)
                                        .align(Alignment.TopCenter)
                                        .background(accent.copy(alpha = 0.72f)),
                                )
                                PlayerArtworkStyle.COMPACT -> Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(accent.copy(alpha = 0.72f)),
                                )
                                PlayerArtworkStyle.ROUNDED -> Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(accent.copy(alpha = 0.72f)),
                                )
                            }
                        }
                    }
                }
            }

            // Saved user presets (up to 5 local slots).
            val atLimit = savedPresets.size >= PlayerLayoutConfig.MAX_SAVED_PRESETS
            val duplicateReason = PlayerLayoutConfig.duplicatePresetReason(config, savedPresets)
            val saveBlocked = atLimit || duplicateReason != null
            val activeSavedId = if (config.preset == PlayerPreset.CUSTOM) {
                savedPresets.firstOrNull { it.id == activeSavedPresetId && config.sameLayoutAs(it.config) }?.id
                    ?: savedPresets.firstOrNull { config.sameLayoutAs(it.config) }?.id
            } else {
                null
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SheetRowLabel("Saved (${savedPresets.size}/${PlayerLayoutConfig.MAX_SAVED_PRESETS})", sub)
                Row(
                    modifier = shakeMod("save_limit")
                        .then(shakeMod("save_dup"))
                        .alpha(if (saveBlocked) 0.45f else 1f)
                        .clip(CircleShape)
                        .border(0.75.dp, border, CircleShape)
                        .clickable {
                            when {
                                atLimit -> reject("save_limit", "Delete a saved preset first (max 5)")
                                duplicateReason != null -> reject("save_dup", duplicateReason)
                                else -> {
                                    draftPresetName = ""
                                    showSaveDialog = true
                                }
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
                    Text(
                        text = "Save current",
                        style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                        color = fg,
                    )
                }
            }
            if (savedPresets.isEmpty()) {
                Text(
                    text = "Save your own layout to switch back anytime",
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                    color = sub,
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    savedPresets.forEach { saved ->
                        val isMatch = activeSavedId == saved.id
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isMatch) accent.copy(alpha = 0.14f) else cardBg)
                                .border(if (isMatch) 1.2.dp else 0.75.dp, if (isMatch) accent else border, RoundedCornerShape(12.dp))
                                .clickable { onApplySavedPreset(saved) }
                                .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = saved.name,
                                style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                                color = fg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .clickable { pendingDeletePreset = saved },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Delete ${saved.name}",
                                    tint = sub,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                }
            }

            SheetRowLabel("Spacing", sub)
            SheetSliderRow(
                label = "Row gap",
                valueLabel = "${config.rowSpacingDp} dp",
                value = config.rowSpacingDp.toFloat(),
                valueRange = 4f..18f,
                steps = 6,
                fg = fg,
                sub = sub,
                accent = accent,
                onValueChange = { raw ->
                    val snapped = ((raw / 2f).roundToInt() * 2).coerceIn(4, 18)
                    if (snapped != config.rowSpacingDp) {
                        onUpdateConfig(config.copy(rowSpacingDp = snapped).asCustom())
                    }
                },
            )
            if (seekbarTimersPaired) {
                SheetSliderRow(
                    label = "Seekbar gap",
                    valueLabel = "${config.seekbarTimeGapDp} dp",
                    value = config.seekbarTimeGapDp.toFloat(),
                    valueRange = 0f..14f,
                    steps = 6,
                    fg = fg,
                    sub = sub,
                    accent = accent,
                    onValueChange = { raw ->
                        val snapped = ((raw / 2f).roundToInt() * 2).coerceIn(0, 14)
                        if (snapped != config.seekbarTimeGapDp) {
                            onUpdateConfig(config.copy(seekbarTimeGapDp = snapped).asCustom())
                        }
                    },
                )
            }
        } else {
            PlayerCustomZoneEditor(
                selectedZone = selectedZone!!,
                config = config,
                qualityBadge = qualityBadge,
                coverTintColor = coverTintColor,
                isLight = isLight,
                fg = fg,
                sub = sub,
                accent = accent,
                cardBg = cardBg,
                border = border,
                seekbarTimersPaired = seekbarTimersPaired,
                iconSlot = iconSlot,
                onIconSlotChange = { iconSlot = it },
                peekProgressState = peekProgressState,
                sheetChromeAlphaMod = sheetChromeAlphaMod,
                onFadeDraggingChange = { isDraggingFadeStrength = it },
                onTriggerFadePeek = { fadePeekToken += 1 },
                onReject = ::reject,
                shakeMod = shakeMod,
                onUpdateConfig = onUpdateConfig,
            )
        }
        }
    }

    if (showSaveDialog) {
        val dialogBg = if (isLight) Color.White else Color(0xFF1A1B1F)
        val trimmedName = draftPresetName.trim()
        val nameTaken = trimmedName.isNotEmpty() && savedPresets.any { it.name.equals(trimmedName, ignoreCase = true) }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = dialogBg,
            title = {
                Text(
                    text = "Save preset",
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 16.sp),
                    color = fg,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = draftPresetName,
                        onValueChange = { if (it.length <= 24) draftPresetName = it },
                        placeholder = { Text("Preset name", color = sub) },
                        isError = nameTaken,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (nameTaken) {
                        Text(
                            text = "Name already used",
                            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp),
                            color = if (isLight) Color(0xFFB3261E) else Color(0xFFFF6B6B),
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Cancel", color = sub)
                }
            },
            confirmButton = {
                val canSave = trimmedName.isNotEmpty() && !nameTaken
                TextButton(
                    enabled = canSave,
                    onClick = {
                        onSavePreset(trimmedName)
                        showSaveDialog = false
                    },
                ) {
                    Text(
                        text = "Save",
                        color = if (canSave) fg else fg.copy(alpha = 0.35f),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
        )
    }

    pendingDeletePreset?.let { target ->
        val dialogBg = if (isLight) Color.White else Color(0xFF1A1B1F)
        val dangerColor = if (isLight) Color(0xFFB3261E) else Color(0xFFFF6B6B)
        AlertDialog(
            onDismissRequest = { pendingDeletePreset = null },
            containerColor = dialogBg,
            title = {
                Text(
                    text = "Delete preset?",
                    style = AcoustiQTypography.RowTitle.copy(fontSize = 16.sp),
                    color = fg,
                )
            },
            text = {
                Text(
                    text = "Remove \"${target.name}\" permanently? This cannot be undone.",
                    style = AcoustiQTypography.RowSubtitle.copy(fontSize = 13.5.sp),
                    color = sub,
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePreset = null }) {
                    Text("Cancel", color = sub)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePreset(target.id)
                        pendingDeletePreset = null
                    },
                ) {
                    Text("Delete", color = dangerColor, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}
