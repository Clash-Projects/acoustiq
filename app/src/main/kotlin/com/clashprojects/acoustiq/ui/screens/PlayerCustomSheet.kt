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
            when (selectedZone!!) {
                PlayerZone.ARTWORK -> {
                    val isFullBleedSelected = config.artworkStyle == PlayerArtworkStyle.FULL_BLEED
                    val upperMod = if (isFullBleedSelected) sheetChromeAlphaMod else Modifier
                    Column(
                        modifier = Modifier.fillMaxWidth().then(upperMod),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SheetRowLabel("Style", sub)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            VisualOptionCard("Boxed", config.artworkStyle == PlayerArtworkStyle.ROUNDED, fg, cardBg, border, accent, Modifier.weight(1f), onClick = {
                                onUpdateConfig(config.copy(artworkStyle = PlayerArtworkStyle.ROUNDED).asCustom())
                            }) { Box(Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).background(accent.copy(alpha = 0.75f))) }
                            VisualOptionCard("Full Art", isFullBleedSelected, fg, cardBg, border, accent, Modifier.weight(1f), onClick = {
                                onUpdateConfig(config.copy(artworkStyle = PlayerArtworkStyle.FULL_BLEED).asCustom())
                            }) { Box(Modifier.size(width = 28.dp, height = 22.dp).clip(RoundedCornerShape(5.dp)).background(accent.copy(alpha = 0.85f))) }
                            VisualOptionCard("Compact", config.artworkStyle == PlayerArtworkStyle.COMPACT, fg, cardBg, border, accent, Modifier.weight(1f), onClick = {
                                onUpdateConfig(config.copy(artworkStyle = PlayerArtworkStyle.COMPACT).asCustom())
                            }) { Box(Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(accent.copy(alpha = 0.75f))) }
                        }
                    }
                    if (isFullBleedSelected) {
                        // Keep Fade + Strength anchored inside a soft pill backing while the rest of the sheet dissolves for live preview.
                        val peekPillColor = if (isLight) Color.White else Color(0xFF101114)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .drawBehind {
                                    val p = peekProgressState.value
                                    if (p > 0.01f) {
                                        val padX = 12.dp.toPx()
                                        val padY = 10.dp.toPx()
                                        val r = 18.dp.toPx()
                                        drawRoundRect(
                                            color = peekPillColor.copy(alpha = 0.72f * p),
                                            topLeft = Offset(-padX, -padY),
                                            size = Size(size.width + padX * 2f, size.height + padY * 2f),
                                            cornerRadius = CornerRadius(r, r),
                                        )
                                    }
                                },
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SheetRowLabel("Fade", sub)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PlayerFullBleedFade.entries.forEach { fade ->
                                    val active = config.fullBleedFade == fade
                                    val swatchBrush = remember(fade, coverTintColor, isLight) {
                                        when (fade) {
                                            PlayerFullBleedFade.NONE -> Brush.verticalGradient(
                                                listOf(Color.Transparent, Color.Transparent),
                                            )
                                            PlayerFullBleedFade.SOFT_DARK -> Brush.verticalGradient(
                                                listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.72f)),
                                            )
                                            PlayerFullBleedFade.STRONG -> Brush.verticalGradient(
                                                listOf(Color.Black.copy(alpha = 0.65f), Color.Black),
                                            )
                                            PlayerFullBleedFade.COVER_TINT -> Brush.verticalGradient(
                                                listOf(
                                                    lerp(coverTintColor, Color.Black, 0.30f),
                                                    lerp(coverTintColor, Color.Black, 0.78f),
                                                ),
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (active) fg else Color.Transparent)
                                            .border(0.75.dp, if (active) fg else border, RoundedCornerShape(10.dp))
                                            .clickable {
                                                onUpdateConfig(config.copy(fullBleedFade = fade).asCustom())
                                                fadePeekToken += 1
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(swatchBrush)
                                                .border(
                                                    width = 0.6.dp,
                                                    color = if (active) {
                                                        if (isLight) Color.White.copy(alpha = 0.45f) else Color(0xFF0F141C).copy(alpha = 0.35f)
                                                    } else {
                                                        border
                                                    },
                                                    shape = CircleShape,
                                                ),
                                        )
                                        Text(
                                            text = fade.label,
                                            style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                                            color = if (active) (if (isLight) Color.White else Color(0xFF0F141C)) else fg,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            val fadeEnabled = config.fullBleedFade != PlayerFullBleedFade.NONE
                            SheetSliderRow(
                                label = "Strength",
                                valueLabel = "${(config.fullBleedFadeStrength * 100).roundToInt()}%",
                                value = config.fullBleedFadeStrength,
                                valueRange = 0.15f..1.0f,
                                steps = 16,
                                enabled = fadeEnabled,
                                fg = fg,
                                sub = sub,
                                accent = accent,
                                onValueChange = { raw ->
                                    isDraggingFadeStrength = true
                                    val snapped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.15f, 1.0f)
                                    if (snapped != config.fullBleedFadeStrength) {
                                        onUpdateConfig(config.copy(fullBleedFadeStrength = snapped).asCustom())
                                    }
                                },
                                onValueChangeFinished = {
                                    isDraggingFadeStrength = false
                                    fadePeekToken += 1
                                },
                            )
                        }
                    } else {
                        SheetSliderRow(
                            label = "Size",
                            valueLabel = "${(config.artworkSizeScale * 100).roundToInt()}%",
                            value = config.artworkSizeScale,
                            valueRange = 0.80f..1.10f,
                            steps = 5,
                            fg = fg,
                            sub = sub,
                            accent = accent,
                            onValueChange = { raw ->
                                val snapped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.80f, 1.10f)
                                if (snapped != config.artworkSizeScale) {
                                    onUpdateConfig(config.copy(artworkSizeScale = snapped).asCustom())
                                }
                            },
                        )
                        SheetSliderRow(
                            label = "Corners",
                            valueLabel = "${config.artworkCornerDp} dp",
                            value = config.artworkCornerDp.toFloat(),
                            valueRange = 0f..36f,
                            steps = 17,
                            fg = fg,
                            sub = sub,
                            accent = accent,
                            onValueChange = { raw ->
                                val snapped = ((raw / 2f).roundToInt() * 2).coerceIn(0, 36)
                                if (snapped != config.artworkCornerDp) {
                                    onUpdateConfig(config.copy(artworkCornerDp = snapped).asCustom())
                                }
                            },
                        )
                    }
                }

                PlayerZone.TITLE -> {
                    val titleIdx = config.order.indexOf(PlayerZone.TITLE)
                    val actionsIdx = config.order.indexOf(PlayerZone.ACTIONS)
                    val pairedWithIcons = config.actionsWithTitle && titleIdx >= 0 && actionsIdx >= 0 &&
                        kotlin.math.abs(titleIdx - actionsIdx) == 1
                    SheetRowLabel("Alignment", sub)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        PlayerTitleAlign.entries.forEach { align ->
                            TextChoiceChip(align.label, config.titleAlign == align, fg, isLight, border, Modifier.weight(1f)) {
                                val nextOrder = if (pairedWithIcons && align != PlayerTitleAlign.CENTER) {
                                    val without = config.order.filterNot { it == PlayerZone.ACTIONS }.toMutableList()
                                    val tIdx = without.indexOf(PlayerZone.TITLE).coerceAtLeast(0)
                                    val insertAt = if (align == PlayerTitleAlign.RIGHT) tIdx else (tIdx + 1).coerceAtMost(without.size)
                                    without.add(insertAt, PlayerZone.ACTIONS)
                                    without
                                } else {
                                    config.order
                                }
                                onUpdateConfig(config.copy(titleAlign = align, order = nextOrder).asCustom())
                            }
                        }
                    }
                    SheetRowLabel("Subtitle", sub)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TextChoiceChip("Artist & album", config.showAlbum, fg, isLight, border, Modifier.weight(1f)) {
                            onUpdateConfig(config.copy(showAlbum = true).asCustom())
                        }
                        TextChoiceChip("Artist only", !config.showAlbum, fg, isLight, border, Modifier.weight(1f)) {
                            onUpdateConfig(config.copy(showAlbum = false).asCustom())
                        }
                    }
                }

                PlayerZone.ACTIONS -> {
                    val titleIdx = config.order.indexOf(PlayerZone.TITLE)
                    val actionsIdx = config.order.indexOf(PlayerZone.ACTIONS)
                    val isAdjacent = titleIdx >= 0 && actionsIdx >= 0 && kotlin.math.abs(titleIdx - actionsIdx) == 1
                    val isWithTitle = config.actionsWithTitle && isAdjacent
                    val iconsOnLeft = isWithTitle && actionsIdx < titleIdx
                    SheetRowLabel("Position", sub)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TextChoiceChip("With title", isWithTitle, fg, isLight, border, Modifier.weight(1f)) {
                            if (!isWithTitle) {
                                val without = config.order.filterNot { it == PlayerZone.ACTIONS }.toMutableList()
                                val tIdx = without.indexOf(PlayerZone.TITLE).coerceAtLeast(0)
                                without.add((tIdx + 1).coerceAtMost(without.size), PlayerZone.ACTIONS)
                                onUpdateConfig(config.copy(order = without, actionsWithTitle = true).asCustom())
                            }
                        }
                        TextChoiceChip("Own row", !isWithTitle, fg, isLight, border, Modifier.weight(1f)) {
                            if (isWithTitle) {
                                onUpdateConfig(config.copy(actionsWithTitle = false).asCustom())
                            }
                        }
                    }
                    if (isWithTitle) {
                        val isTitleCentered = config.titleAlign == PlayerTitleAlign.CENTER
                        SheetRowLabel(if (isTitleCentered) "Placement" else "Side", sub)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            TextChoiceChip(if (isTitleCentered) "Above" else "Left", iconsOnLeft, fg, isLight, border, Modifier.weight(1f)) {
                                val without = config.order.filterNot { it == PlayerZone.ACTIONS }.toMutableList()
                                val tIdx = without.indexOf(PlayerZone.TITLE).coerceAtLeast(0)
                                without.add(tIdx, PlayerZone.ACTIONS)
                                val nextTitleAlign = if (isTitleCentered) PlayerTitleAlign.CENTER else PlayerTitleAlign.RIGHT
                                onUpdateConfig(config.copy(order = without, actionsWithTitle = true, titleAlign = nextTitleAlign).asCustom())
                            }
                            TextChoiceChip(if (isTitleCentered) "Below" else "Right", !iconsOnLeft, fg, isLight, border, Modifier.weight(1f)) {
                                val without = config.order.filterNot { it == PlayerZone.ACTIONS }.toMutableList()
                                val tIdx = without.indexOf(PlayerZone.TITLE).coerceAtLeast(0)
                                without.add((tIdx + 1).coerceAtMost(without.size), PlayerZone.ACTIONS)
                                val nextTitleAlign = if (isTitleCentered) PlayerTitleAlign.CENTER else PlayerTitleAlign.LEFT
                                onUpdateConfig(config.copy(order = without, actionsWithTitle = true, titleAlign = nextTitleAlign).asCustom())
                            }
                        }
                    } else {
                        SheetRowLabel("Alignment", sub)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            PlayerZoneAlign.entries.forEach { align ->
                                TextChoiceChip(align.label, config.actionsAlign == align, fg, isLight, border, Modifier.weight(1f)) {
                                    onUpdateConfig(config.copy(actionsAlign = align).asCustom())
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TextChoiceChip("Slot 1 · ${config.actionSlot1.label}", iconSlot == 1, fg, isLight, border, Modifier.weight(1f)) { iconSlot = 1 }
                        TextChoiceChip("Slot 2 · ${config.actionSlot2.label}", iconSlot == 2, fg, isLight, border, Modifier.weight(1f)) { iconSlot = 2 }
                    }
                    val currentAction = if (iconSlot == 1) config.actionSlot1 else config.actionSlot2
                    PlayerQuickAction.entries.chunked(3).forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            rowItems.forEach { action ->
                                val loc = PlayerLayoutConfig.controlLocation(action, config, ignoreSlot = iconSlot)
                                val locked = loc != null
                                val key = "ac_${action.name}"
                                val shortLoc = loc?.replace("Quick Icon ", "Slot ")
                                VisualOptionCard(
                                    label = action.label,
                                    subLabel = shortLoc,
                                    active = currentAction == action && !locked,
                                    fg = fg,
                                    cardBg = cardBg,
                                    border = border,
                                    accent = accent,
                                    locked = locked,
                                    cardHeight = 76.dp,
                                    modifier = Modifier.weight(1f).then(shakeMod(key)),
                                    onClick = {
                                        if (locked) {
                                            reject(key, "Already in $loc")
                                        } else {
                                            val updated = if (iconSlot == 1) {
                                                config.copy(actionSlot1 = action)
                                            } else {
                                                config.copy(actionSlot2 = action)
                                            }
                                            onUpdateConfig(updated.asCustom())
                                        }
                                    },
                                ) {
                                    val icon = pickerIconFor(action)
                                    if (icon != null) {
                                        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(17.dp))
                                    } else {
                                        Text("-", style = AcoustiQTypography.MonoBadge, color = sub)
                                    }
                                }
                            }
                        }
                    }
                }

                PlayerZone.BADGE -> {
                    SheetRowLabel("Style", sub)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PlayerBadgeStyle.entries.forEach { style ->
                            VisualOptionCard(
                                label = style.label,
                                active = config.badgeStyle == style,
                                fg = fg,
                                cardBg = cardBg,
                                border = border,
                                accent = accent,
                                modifier = Modifier.width(104.dp),
                                onClick = { onUpdateConfig(config.copy(badgeStyle = style).asCustom()) },
                            ) {
                                BadgePreviewSwatch(style = style, glyph = qualityBadge.glyph, fg = fg, sub = sub, border = border)
                            }
                        }
                    }
                    SheetRowLabel("Position", sub)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        PlayerBadgePlacement.entries.forEach { place ->
                            TextChoiceChip(place.label, config.badgePlacement == place, fg, isLight, border, Modifier.weight(1f)) {
                                onUpdateConfig(config.copy(badgePlacement = place).asCustom())
                            }
                        }
                    }
                    if (config.badgePlacement == PlayerBadgePlacement.ABOVE_SEEKBAR) {
                        SheetRowLabel("Alignment", sub)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            PlayerZoneAlign.entries.forEach { align ->
                                TextChoiceChip(align.label, config.badgeAlign == align, fg, isLight, border, Modifier.weight(1f)) {
                                    onUpdateConfig(config.copy(badgeAlign = align).asCustom())
                                }
                            }
                        }
                    }
                }

                PlayerZone.SEEKBAR -> {
                    SheetRowLabel("Style", sub)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        VisualOptionCard("Thin", config.seekbarStyle == PlayerSeekbarStyle.SLIM, fg, cardBg, border, accent, Modifier.weight(1f), onClick = {
                            onUpdateConfig(config.copy(seekbarStyle = PlayerSeekbarStyle.SLIM).asCustom())
                        }) { SeekbarSketch(heightDp = 3, withTick = false, fg = fg) }
                        VisualOptionCard("Classic", config.seekbarStyle == PlayerSeekbarStyle.TICK, fg, cardBg, border, accent, Modifier.weight(1f), onClick = {
                            onUpdateConfig(config.copy(seekbarStyle = PlayerSeekbarStyle.TICK).asCustom())
                        }) { SeekbarSketch(heightDp = 3, withTick = true, fg = fg) }
                        VisualOptionCard("Thick", config.seekbarStyle == PlayerSeekbarStyle.THICK, fg, cardBg, border, accent, Modifier.weight(1f), onClick = {
                            onUpdateConfig(config.copy(seekbarStyle = PlayerSeekbarStyle.THICK).asCustom())
                        }) { SeekbarSketch(heightDp = 7, withTick = false, fg = fg) }
                    }
                }

                PlayerZone.TIMESTAMPS -> {
                    SheetRowLabel("Display", sub)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        PlayerTimeMode.entries.forEach { mode ->
                            TextChoiceChip(mode.label, config.timeMode == mode, fg, isLight, border, Modifier.weight(1f)) {
                                onUpdateConfig(config.copy(timeMode = mode).asCustom())
                            }
                        }
                    }
                    if (seekbarTimersPaired) {
                        SheetSliderRow(
                            label = "Seekbar gap",
                            valueLabel = "${config.seekbarTimeGapDp} dp",
                            value = config.seekbarTimeGapDp.toFloat(),
                            valueRange = 0f..14f,
                            steps = 6,
                            enabled = config.timeMode != PlayerTimeMode.HIDDEN,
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
                }

                PlayerZone.TRANSPORT -> {
                    SheetRowLabel("Play button", sub)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        PlayerPlayStyle.entries.forEach { style ->
                            VisualOptionCard(
                                label = style.label,
                                active = config.playStyle == style,
                                fg = fg,
                                cardBg = cardBg,
                                border = border,
                                accent = accent,
                                modifier = Modifier.weight(1f),
                                onClick = { onUpdateConfig(config.copy(playStyle = style).asCustom()) },
                            ) {
                                when (style) {
                                    PlayerPlayStyle.FILLED -> Icon(AcoustiQIcons.Play, null, tint = fg, modifier = Modifier.size(18.dp))
                                    PlayerPlayStyle.CIRCLE -> Box(Modifier.size(26.dp).clip(CircleShape).background(fg), contentAlignment = Alignment.Center) {
                                        Icon(AcoustiQIcons.Play, null, tint = if (isLight) Color.White else Color(0xFF0F141C), modifier = Modifier.size(14.dp).graphicsLayer { translationX = 1.dp.toPx() })
                                    }
                                    PlayerPlayStyle.OUTLINE -> Box(Modifier.size(26.dp).border(1.4.dp, fg, CircleShape), contentAlignment = Alignment.Center) {
                                        Icon(AcoustiQIcons.Play, null, tint = fg, modifier = Modifier.size(13.dp).graphicsLayer { translationX = 1.dp.toPx() })
                                    }
                                    PlayerPlayStyle.BOX -> Box(Modifier.size(width = 30.dp, height = 22.dp).clip(RoundedCornerShape(7.dp)).border(1.dp, border, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
                                        Icon(AcoustiQIcons.Play, null, tint = fg, modifier = Modifier.size(13.dp).graphicsLayer { translationX = 1.dp.toPx() })
                                    }
                                }
                            }
                        }
                    }
                    SheetRowLabel("Layout", sub)
                    val fiveConflict = config.transportLayout != PlayerTransportLayout.FIVE &&
                        PlayerLayoutConfig.hasFiveButtonConflict(config)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TextChoiceChip("3 buttons", config.transportLayout == PlayerTransportLayout.THREE, fg, isLight, border, Modifier.weight(1f)) {
                            onUpdateConfig(config.copy(transportLayout = PlayerTransportLayout.THREE).asCustom())
                        }
                        TextChoiceChip(
                            label = "5 buttons",
                            active = config.transportLayout == PlayerTransportLayout.FIVE,
                            fg = fg,
                            isLight = isLight,
                            border = border,
                            locked = fiveConflict,
                            modifier = Modifier.weight(1f).then(shakeMod("tr_5")),
                        ) {
                            if (fiveConflict) {
                                reject("tr_5", "Shuffle or Repeat is used elsewhere")
                            } else {
                                onUpdateConfig(config.copy(transportLayout = PlayerTransportLayout.FIVE).asCustom())
                            }
                        }
                        TextChoiceChip("10s skips", config.transportLayout == PlayerTransportLayout.SKIP_10, fg, isLight, border, Modifier.weight(1f)) {
                            onUpdateConfig(config.copy(transportLayout = PlayerTransportLayout.SKIP_10).asCustom())
                        }
                    }
                }

                PlayerZone.BOTTOM -> {
                    SheetRowLabel("Style", sub)
                    val isHidden = config.bottomBarStyle == PlayerBottomBarStyle.HIDDEN
                    val bottomConflict = isHidden && PlayerLayoutConfig.hasBottomBarConflict(config)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PlayerBottomBarStyle.entries.forEach { bar ->
                            val locked = bottomConflict && bar != PlayerBottomBarStyle.HIDDEN
                            val key = "bb_${bar.name}"
                            TextChoiceChip(
                                label = bar.label,
                                active = config.bottomBarStyle == bar,
                                fg = fg,
                                isLight = isLight,
                                border = border,
                                locked = locked,
                                modifier = Modifier.width(92.dp).then(shakeMod(key)),
                            ) {
                                if (locked) {
                                    reject(key, "Remove duplicates from other slots first")
                                } else {
                                    onUpdateConfig(config.copy(bottomBarStyle = bar).asCustom())
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Output name",
                            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.5.sp),
                            color = if (isHidden) sub else fg,
                            modifier = Modifier.alpha(if (isHidden) 0.5f else 1f),
                        )
                        val switchColors = LocalAcoustiQColors.current.let { currentColors ->
                            if (isLight) {
                                currentColors.copy(
                                    isDark = false,
                                    accent = Color(0xFF0F141C),
                                    onAccent = Color.White,
                                    textSecondary = Color(0xFF0F141C).copy(alpha = 0.62f),
                                )
                            } else {
                                currentColors.copy(
                                    isDark = true,
                                    accent = Color.White,
                                    onAccent = Color(0xFF0F141C),
                                    textSecondary = Color.White.copy(alpha = 0.62f),
                                )
                            }
                        }
                        Box(
                            modifier = shakeMod("out_lbl")
                                .then(
                                    if (isHidden) {
                                        Modifier.clickable(interactionSource = null, indication = null) {
                                            reject("out_lbl", "Turn on Bottom bar first")
                                        }
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            CompositionLocalProvider(LocalAcoustiQColors provides switchColors) {
                                AcoustiQSwitch(
                                    checked = config.showOutputLabel && !isHidden,
                                    onCheckedChange = { checked ->
                                        onUpdateConfig(config.copy(showOutputLabel = checked).asCustom())
                                    },
                                    enabled = !isHidden,
                                )
                            }
                        }
                    }
                    if (config.showOutputLabel && !isHidden) {
                        SheetRowLabel("Output position", sub)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            TextChoiceChip("Above", config.outputLabelAbove, fg, isLight, border, Modifier.weight(1f)) {
                                onUpdateConfig(config.copy(outputLabelAbove = true).asCustom())
                            }
                            TextChoiceChip("Below", !config.outputLabelAbove, fg, isLight, border, Modifier.weight(1f)) {
                                onUpdateConfig(config.copy(outputLabelAbove = false).asCustom())
                            }
                        }
                    }
                }
            }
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

@Composable
private fun SheetRowLabel(text: String, color: Color) {
    Text(
        text = text,
        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
        color = color,
    )
}

@Composable
private fun SheetSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    fg: Color,
    sub: Color,
    accent: Color,
    enabled: Boolean = true,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.4f),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = AcoustiQTypography.RowSubtitle.copy(fontSize = 12.sp),
                color = sub,
            )
            Text(
                text = valueLabel,
                style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.sp),
                color = fg,
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            steps = steps,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = fg.copy(alpha = 0.16f),
                disabledThumbColor = sub,
                disabledActiveTrackColor = sub,
                disabledInactiveTrackColor = fg.copy(alpha = 0.10f),
            ),
            modifier = Modifier.height(30.dp),
        )
    }
}

@Composable
private fun SheetMoveButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    fg: Color,
    border: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .alpha(if (enabled) 1f else 0.3f)
            .clip(CircleShape)
            .border(0.75.dp, border, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = fg, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun BadgePreviewSwatch(
    style: PlayerBadgeStyle,
    glyph: ImageVector,
    fg: Color,
    sub: Color,
    border: Color,
) {
    when (style) {
        PlayerBadgeStyle.SPEC_PILL -> Row(
            modifier = Modifier
                .border(0.8.dp, border, RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(glyph, contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
            Text("16/44.1", style = AcoustiQTypography.MonoBadge.copy(fontSize = 9.5.sp), color = fg)
        }
        PlayerBadgeStyle.COMPACT_PILL -> Box(
            modifier = Modifier
                .border(0.8.dp, border, CircleShape)
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text("FLAC", style = AcoustiQTypography.MonoBadge.copy(fontSize = 9.5.sp), color = fg)
        }
        PlayerBadgeStyle.PLAIN_TEXT -> Text(
            text = "Lossless",
            style = AcoustiQTypography.MonoBadge.copy(fontSize = 10.sp),
            color = sub,
        )
        PlayerBadgeStyle.MINIMAL_DOT -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFF00E676)))
            Text("44.1", style = AcoustiQTypography.MonoBadge.copy(fontSize = 10.sp), color = sub)
        }
    }
}

@Composable
private fun VisualOptionCard(
    label: String,
    active: Boolean,
    fg: Color,
    cardBg: Color,
    border: Color,
    accent: Color,
    modifier: Modifier = Modifier,
    subLabel: String? = null,
    locked: Boolean = false,
    cardHeight: Dp = Dp.Unspecified,
    onClick: () -> Unit,
    preview: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .then(if (cardHeight != Dp.Unspecified) Modifier.height(cardHeight) else Modifier)
            .alpha(if (locked) 0.42f else 1f)
            .clip(shape)
            .background(if (active && !locked) accent.copy(alpha = 0.14f) else cardBg)
            .border(if (active && !locked) 1.2.dp else 0.75.dp, if (active && !locked) accent else border, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Box(modifier = Modifier.height(26.dp), contentAlignment = Alignment.Center) { preview() }
        Text(
            text = label,
            style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subLabel.isNullOrBlank()) {
            Text(
                text = subLabel,
                style = AcoustiQTypography.MonoBadge.copy(fontSize = 9.sp),
                color = fg.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TextChoiceChip(
    label: String,
    active: Boolean,
    fg: Color,
    isLight: Boolean,
    border: Color,
    modifier: Modifier = Modifier,
    locked: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .alpha(if (locked) 0.42f else 1f)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active && !locked) fg else Color.Transparent)
            .border(0.75.dp, if (active && !locked) fg else border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
            color = if (active && !locked) (if (isLight) Color.White else Color(0xFF0F141C)) else fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SeekbarSketch(heightDp: Int, withTick: Boolean, fg: Color) {
    // Tick is centered directly on the exact 24dp end of the active bar.
    Box(
        modifier = Modifier
            .width(48.dp)
            .height(14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(heightDp.dp).clip(CircleShape).background(fg.copy(alpha = 0.25f)))
        Box(Modifier.width(24.dp).height(heightDp.dp).clip(CircleShape).background(fg))
        if (withTick) {
            Box(Modifier.padding(start = 22.75.dp).width(2.5.dp).height(12.dp).clip(CircleShape).background(fg))
        }
    }
}

private fun pickerIconFor(action: PlayerQuickAction): ImageVector? = when (action) {
    PlayerQuickAction.HEART -> AcoustiQIcons.HeartOutline
    PlayerQuickAction.LYRICS -> AcoustiQIcons.Quote
    PlayerQuickAction.QUEUE -> AcoustiQIcons.Queue
    PlayerQuickAction.OUTPUT -> Icons.Rounded.Headphones
    PlayerQuickAction.SIGNAL -> Icons.Rounded.GraphicEq
    PlayerQuickAction.SLEEP -> Icons.Rounded.Bedtime
    PlayerQuickAction.SHUFFLE -> AcoustiQIcons.Shuffle
    PlayerQuickAction.REPEAT -> AcoustiQIcons.Repeat
    PlayerQuickAction.NONE -> null
}
