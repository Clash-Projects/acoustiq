package com.clashprojects.acoustiq.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.clashprojects.acoustiq.dsp.CrossfeedMode
import com.clashprojects.acoustiq.dsp.DitherMode
import com.clashprojects.acoustiq.dsp.DspConfig
import com.clashprojects.acoustiq.dsp.DspPreferencesState
import com.clashprojects.acoustiq.dsp.DspRouteKey
import com.clashprojects.acoustiq.dsp.EqPreset
import com.clashprojects.acoustiq.dsp.PresetImporter
import com.clashprojects.acoustiq.dsp.ReplayGainMode
import com.clashprojects.acoustiq.ui.chrome.LocalAppBackdrop
import com.clashprojects.acoustiq.ui.chrome.LocalGlassMode
import com.clashprojects.acoustiq.ui.chrome.frostedPopupSurface
import com.clashprojects.acoustiq.ui.chrome.isLiquidGlassSupported
import com.clashprojects.acoustiq.ui.components.AcoustiQSwitch
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.clashprojects.acoustiq.ui.components.AnchoredFrostPopover
import com.clashprojects.acoustiq.ui.components.AnimatedOverlayPresence
import com.clashprojects.acoustiq.ui.components.DspDropdownRow
import com.clashprojects.acoustiq.ui.components.DspGlassDialog
import com.clashprojects.acoustiq.ui.components.DspLabelWithHint
import com.clashprojects.acoustiq.ui.components.DspMenuItem
import com.clashprojects.acoustiq.ui.components.DspMenuTrigger
import com.clashprojects.acoustiq.ui.components.DspPrimaryDialogButton
import com.clashprojects.acoustiq.ui.components.DspSwitchRow
import com.clashprojects.acoustiq.ui.components.EqCurveCanvas
import com.clashprojects.acoustiq.ui.components.LocalOverlayActive
import com.clashprojects.acoustiq.ui.components.PreampHairlineSlider
import com.clashprojects.acoustiq.ui.components.rememberOverlayProgress
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.AcoustiQWidthClass
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.LocalWindowWidthClass
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class DspMenuKind { PRESET, PRESET_ACTIONS, REPLAY_GAIN, CROSSFEED, DITHER }

private data class DspHint(val title: String, val body: String)

private val HINT_AUTO_PREAMP = DspHint(
    title = "Auto Preamp",
    body = "When you boost bass or treble, this quietly lowers overall volume slightly so loud notes stay clean and never crackle.",
)
private val HINT_REPLAY_GAIN = DspHint(
    title = "Volume Leveling",
    body = "Reads loudness info saved inside your music files so quiet albums and loud singles play at a comfortable, even volume.",
)
private val HINT_CROSSFEED = DspHint(
    title = "Headphone Crossfeed",
    body = "Blends a tiny touch of left sound into the right ear (and vice versa). Headphones feel wider and less tiring, closer to speakers in a room.",
)
private val HINT_LIMITER = DspHint(
    title = "Peak Limiter",
    body = "Catches sudden loud spikes so the audio never clips or buzzes, while leaving normal parts of the song untouched.",
)
private val HINT_DITHER = DspHint(
    title = "Dither",
    body = "Adds an ultra-quiet smoothing step only when audio drops down to 16-bit. Leave it on Auto and it stays completely off when not needed.",
)

/**
 * Clean Equalizer & Sound screen usable both as a full Settings page (`asSheet = false`)
 * and as an in-place sheet over Now Playing (`asSheet = true`).
 */
@Composable
fun DspSettingsPage(
    dspState: DspPreferencesState,
    activeRoute: DspRouteKey,
    isUsbConnected: Boolean,
    showBack: Boolean,
    onBack: () -> Unit,
    onUpdateProfile: (DspRouteKey, DspConfig, String) -> Unit,
    onSetReplayGainMode: (ReplayGainMode) -> Unit,
    onSetReplayGainPreampDb: (Float) -> Unit,
    onSetAllowDspOnBitPerfect: (Boolean) -> Unit,
    onSaveCustomPreset: (EqPreset) -> Unit,
    onShowMessage: (String) -> Unit,
    asSheet: Boolean = false,
) {
    val colors = LocalAcoustiQColors.current
    val context = LocalContext.current
    val isExpanded = !asSheet && LocalWindowWidthClass.current == AcoustiQWidthClass.EXPANDED
    val glassActive = LocalGlassMode.current != GlassMode.OFF && isLiquidGlassSupported()
    val parentBackdrop = LocalAppBackdrop.current
    // Capture only the scrolling page so dropdowns/dialogs never blur themselves when inside Settings.
    val dspContentBackdrop = rememberLayerBackdrop()
    val overlayBackdrop = if (asSheet) parentBackdrop else if (glassActive) dspContentBackdrop else null

    var selectedRoute by remember(activeRoute) { mutableStateOf(activeRoute) }
    var activeDragBand by remember { mutableIntStateOf(-1) }
    var openMenu by remember { mutableStateOf<DspMenuKind?>(null) }
    var lastMenu by remember { mutableStateOf<DspMenuKind?>(null) }
    var menuAnchor by remember { mutableStateOf<Rect?>(null) }
    var moreBtnBounds by remember { mutableStateOf<Rect?>(null) }
    var activeHint by remember { mutableStateOf<DspHint?>(null) }
    var pendingBitPerfectAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetNameDraft by remember { mutableStateOf("") }

    val profile = dspState.profileFor(selectedRoute)
    val presetName = dspState.presetNameFor(selectedRoute)
    val isUsbProtected = selectedRoute == DspRouteKey.USB_DAC && !dspState.allowDspOnBitPerfect
    val eqIsFlat = remember(profile.bands) { profile.bands.all { abs(it.gainDb) < 0.05f } }
    val allPresets = remember(dspState.customPresets) {
        PresetImporter.builtInPresets + dspState.customPresets
    }

    fun guardBitPerfect(action: () -> Unit) {
        if (isUsbProtected) pendingBitPerfectAction = action else action()
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Could not read file")
            val fallbackName = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Imported"
            val imported = PresetImporter.importText(text, fallbackName)
                ?: error("Unsupported preset format")
            onSaveCustomPreset(imported)
            guardBitPerfect {
                onUpdateProfile(
                    selectedRoute,
                    profile.copy(
                        eqEnabled = true,
                        manualPreampDb = imported.preampDb,
                        bands = imported.bands,
                        crossfeed = imported.crossfeed,
                    ),
                    imported.name,
                )
            }
            onShowMessage("Imported ${imported.name}")
        }.onFailure { err ->
            onShowMessage(err.message ?: "Import failed")
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val content = PresetImporter.exportFacJson(presetName, profile)
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(content) }
            onShowMessage("Exported .fac preset")
        }.onFailure {
            onShowMessage("Export failed")
        }
    }

    val eqPane: @Composable (Modifier) -> Unit = { mod ->
        Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (selectedRoute == DspRouteKey.USB_DAC) {
                val dotColor = if (isUsbProtected) colors.genuineEmerald else colors.suspiciousAmber
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(dotColor))
                        Text(
                            text = if (isUsbProtected) {
                                if (isUsbConnected) "Bit-Perfect active — processing bypassed" else "Protected for Bit-Perfect USB DAC"
                            } else {
                                "Processing enabled — left Bit-Perfect"
                            },
                            fontSize = 12.sp,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = if (isUsbProtected) "Override" else "Restore",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.accent,
                        modifier = Modifier.clickable {
                            if (isUsbProtected) pendingBitPerfectAction = {} else onSetAllowDspOnBitPerfect(false)
                        },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Equalizer",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 14.5.sp),
                        color = colors.textPrimary,
                    )
                    val preampDb = profile.effectivePreampDb()
                    if (!isUsbProtected && profile.eqEnabled && profile.autoPreamp && preampDb < -0.1f) {
                        Text(
                            text = String.format(Locale.US, "%.1f dB", preampDb),
                            style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 11.5.sp),
                            color = colors.textSecondary,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!eqIsFlat) {
                        Text(
                            text = "Reset",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.accent,
                            modifier = Modifier.clickable {
                                onUpdateProfile(
                                    selectedRoute,
                                    profile.copy(bands = DspConfig.defaultIsoBands(), manualPreampDb = 0f),
                                    "Flat",
                                )
                            },
                        )
                    }
                    AcoustiQSwitch(
                        checked = profile.eqEnabled && !isUsbProtected,
                        onCheckedChange = { enable ->
                            if (!enable) {
                                onUpdateProfile(selectedRoute, profile.copy(eqEnabled = false), presetName)
                            } else {
                                guardBitPerfect {
                                    onUpdateProfile(selectedRoute, profile.copy(eqEnabled = true), presetName)
                                }
                            }
                        },
                    )
                }
            }

            Box(modifier = Modifier.fillMaxWidth().height(160.dp)) {
                EqCurveCanvas(
                    config = profile,
                    isActive = !isUsbProtected,
                    onBandGainChange = { idx, gainDb ->
                        val updated = profile.bands.toMutableList()
                        if (idx in updated.indices) {
                            updated[idx] = updated[idx].copy(gainDb = gainDb)
                            onUpdateProfile(
                                selectedRoute,
                                profile.copy(eqEnabled = true, bands = updated),
                                "Custom",
                            )
                        }
                    },
                    onDragStateChange = { activeDragBand = it },
                    onBlockedInteraction = {
                        pendingBitPerfectAction = {
                            onUpdateProfile(selectedRoute, profile.copy(eqEnabled = true), presetName)
                        }
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                listOf("31", "125", "500", "1k", "4k", "16k").forEach { lbl ->
                    Text(
                        text = lbl,
                        style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 11.sp),
                        color = colors.textSecondary.copy(alpha = 0.72f),
                    )
                }
            }

            val readout = when {
                isUsbProtected -> "Bypassed for Bit-Perfect USB DAC"
                activeDragBand in profile.bands.indices -> {
                    val b = profile.bands[activeDragBand]
                    val fLabel = if (b.freqHz >= 1000f) "${(b.freqHz / 1000f).roundToInt()}k Hz" else "${b.freqHz.roundToInt()} Hz"
                    String.format(Locale.US, "%s · %+.1f dB", fLabel, b.gainDb)
                }
                !profile.eqEnabled -> "Equalizer off"
                eqIsFlat -> "Drag any point along the line"
                else -> {
                    val movedCount = profile.bands.count { abs(it.gainDb) >= 0.05f }
                    val preampDb = profile.effectivePreampDb()
                    val headText = if (profile.autoPreamp && preampDb < -0.1f) {
                        String.format(Locale.US, " · %.1f dB headroom", preampDb)
                    } else {
                        ""
                    }
                    "$movedCount ${if (movedCount == 1) "band" else "bands"} adjusted$headText"
                }
            }
            Text(
                text = readout,
                style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 11.5.sp),
                color = colors.textSecondary,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    val rowsPane: @Composable (Modifier) -> Unit = { mod ->
        val displayedRg = if (isUsbProtected) ReplayGainMode.OFF else dspState.replayGainMode
        val displayedCf = if (isUsbProtected) CrossfeedMode.OFF else profile.crossfeed
        val ditherShort = when (profile.dither) {
            DitherMode.AUTO -> "Auto"
            DitherMode.OFF -> "Off"
            DitherMode.TPDF -> "Standard"
            DitherMode.NOISE_SHAPED -> "Shaped"
        }
        val cfShort = if (displayedCf == CrossfeedMode.SPEAKER_ANGLE) "Wide" else displayedCf.label

        Column(modifier = mod) {
            // Preset dropdown + quiet ⋮ menu for Import / Save / Export
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Preset",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DspMenuTrigger(
                        value = presetName,
                        isActive = profile.eqEnabled && !isUsbProtected && presetName != "Flat",
                        onClick = { bounds ->
                            menuAnchor = bounds
                            lastMenu = DspMenuKind.PRESET
                            openMenu = DspMenuKind.PRESET
                        },
                    )
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Preset actions",
                        tint = colors.textSecondary.copy(alpha = 0.78f),
                        modifier = Modifier
                            .size(20.dp)
                            .onGloballyPositioned { moreBtnBounds = it.boundsInWindow() }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    menuAnchor = moreBtnBounds
                                    lastMenu = DspMenuKind.PRESET_ACTIONS
                                    openMenu = DspMenuKind.PRESET_ACTIONS
                                },
                            ),
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)

            DspSwitchRow(
                label = "Auto Preamp",
                checked = profile.autoPreamp,
                onHint = { activeHint = HINT_AUTO_PREAMP },
                onCheckedChange = { auto ->
                    onUpdateProfile(selectedRoute, profile.copy(autoPreamp = auto), presetName)
                },
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)

            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    DspLabelWithHint("Volume Leveling") { activeHint = HINT_REPLAY_GAIN }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (dspState.replayGainMode != ReplayGainMode.OFF || abs(dspState.replayGainPreampDb) > 0.05f) {
                            Text(
                                text = "Reset",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.accent,
                                modifier = Modifier.clickable {
                                    onSetReplayGainMode(ReplayGainMode.OFF)
                                    onSetReplayGainPreampDb(0f)
                                },
                            )
                        }
                        DspMenuTrigger(
                            value = displayedRg.label,
                            isActive = displayedRg != ReplayGainMode.OFF,
                            onClick = { bounds ->
                                menuAnchor = bounds
                                lastMenu = DspMenuKind.REPLAY_GAIN
                                openMenu = DspMenuKind.REPLAY_GAIN
                            },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(text = "Preamp", fontSize = 12.5.sp, color = colors.textSecondary)
                    PreampHairlineSlider(
                        valueDb = dspState.replayGainPreampDb,
                        onValueDbChange = { db ->
                            if (abs(db) > 0.05f && isUsbProtected) {
                                pendingBitPerfectAction = { onSetReplayGainPreampDb(db) }
                            } else {
                                onSetReplayGainPreampDb(db)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = String.format(Locale.US, "%+.1f dB", dspState.replayGainPreampDb),
                        style = AcoustiQTypography.MonoTelemetry.copy(fontSize = 12.sp),
                        color = colors.textPrimary,
                        modifier = Modifier.width(58.dp),
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)

            DspDropdownRow(
                label = "Headphone Crossfeed",
                value = cfShort,
                valueIsActive = displayedCf != CrossfeedMode.OFF,
                hasHint = true,
                showReset = profile.crossfeed != CrossfeedMode.OFF,
                onReset = {
                    onUpdateProfile(selectedRoute, profile.copy(crossfeed = CrossfeedMode.OFF), presetName)
                },
                onHint = { activeHint = HINT_CROSSFEED },
                onOpenMenu = { bounds ->
                    menuAnchor = bounds
                    lastMenu = DspMenuKind.CROSSFEED
                    openMenu = DspMenuKind.CROSSFEED
                },
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)

            DspSwitchRow(
                label = "Peak Limiter",
                checked = profile.limiterEnabled && !isUsbProtected,
                onHint = { activeHint = HINT_LIMITER },
                onCheckedChange = { enabled ->
                    if (!enabled) {
                        onUpdateProfile(selectedRoute, profile.copy(limiterEnabled = false), presetName)
                    } else {
                        guardBitPerfect {
                            onUpdateProfile(selectedRoute, profile.copy(limiterEnabled = true), presetName)
                        }
                    }
                },
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)

            DspDropdownRow(
                label = "Dither",
                value = ditherShort,
                valueIsActive = profile.dither != DitherMode.AUTO,
                hasHint = true,
                showReset = profile.dither != DitherMode.AUTO,
                onReset = {
                    onUpdateProfile(selectedRoute, profile.copy(dither = DitherMode.AUTO), presetName)
                },
                onHint = { activeHint = HINT_DITHER },
                onOpenMenu = { bounds ->
                    menuAnchor = bounds
                    lastMenu = DspMenuKind.DITHER
                    openMenu = DspMenuKind.DITHER
                },
            )
        }
    }

    val bodyContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = if (asSheet) 4.dp else 12.dp),
        ) {
            if (asSheet) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(colors.textSecondary.copy(alpha = 0.35f)),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Equalizer & Sound",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                    )
                    val routeName = if (selectedRoute == DspRouteKey.WIRED) "Wired" else selectedRoute.label
                    Text(
                        text = if (selectedRoute == activeRoute) "$routeName · Active" else routeName,
                        fontSize = 12.5.sp,
                        color = if (selectedRoute == activeRoute) colors.accent else colors.textSecondary,
                    )
                }
            } else {
                SettingsHeaderBar(title = "Equalizer & Sound", showBack = showBack, onBack = onBack)
            }

            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    DspRouteKey.entries.forEach { route ->
                        val selected = selectedRoute == route
                        val label = if (route == DspRouteKey.WIRED) "Wired" else route.label
                        Column(
                            modifier = Modifier
                                .width(IntrinsicSize.Max)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { selectedRoute = route },
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = label,
                                fontSize = 13.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) colors.textPrimary else colors.textSecondary,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(if (selected) colors.accent else Color.Transparent),
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
            }

            if (isExpanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    eqPane(Modifier.weight(1f))
                    rowsPane(Modifier.weight(1f))
                }
            } else {
                eqPane(Modifier.fillMaxWidth())
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(thickness = 0.5.dp, color = colors.hairline)
                rowsPane(Modifier.fillMaxWidth())
            }

            Spacer(Modifier.height(if (asSheet) 18.dp else 28.dp))
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (asSheet) {
            val overlayActive = LocalOverlayActive.current
            val progress = rememberOverlayProgress()
            val anyChildOpen = openMenu != null || activeHint != null || pendingBitPerfectAction != null || showSaveDialog
            BackHandler(enabled = overlayActive && !anyChildOpen) { onBack() }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = progress.coerceIn(0f, 1f) }
                    .background(Color.Black.copy(alpha = 0.52f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { if (overlayActive && !anyChildOpen) onBack() },
                    ),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { translationY = lerp(80f, 0f, progress.coerceIn(0f, 1f)) }
                        .frostedPopupSurface(shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .navigationBarsPadding(),
                ) {
                    bodyContent()
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (glassActive) Modifier.layerBackdrop(dspContentBackdrop) else Modifier),
            ) {
                bodyContent()
            }
        }

        // Provide an acyclic backdrop so every dropdown and dialog renders real frosted glass without self-recursion.
        CompositionLocalProvider(LocalAppBackdrop provides overlayBackdrop) {
            // Custom frosted/matte anchored dropdown menu (keeps lastMenu mounted while fading out)
            AnimatedOverlayPresence(visible = openMenu != null) {
            val currentMenu = openMenu ?: lastMenu
            AnchoredFrostPopover(
                anchorBoundsInWindow = menuAnchor,
                width = 200.dp,
                onDismiss = { openMenu = null },
            ) {
                when (currentMenu) {
                    DspMenuKind.PRESET -> {
                        allPresets.forEach { preset ->
                            DspMenuItem(
                                label = preset.name,
                                selected = presetName.equals(preset.name, ignoreCase = true),
                                onClick = {
                                    openMenu = null
                                    guardBitPerfect {
                                        onUpdateProfile(
                                            selectedRoute,
                                            profile.copy(
                                                eqEnabled = true,
                                                manualPreampDb = preset.preampDb,
                                                bands = preset.bands,
                                                crossfeed = if (preset.crossfeed != CrossfeedMode.OFF) preset.crossfeed else profile.crossfeed,
                                            ),
                                            preset.name,
                                        )
                                    }
                                },
                            )
                        }
                    }

                    DspMenuKind.PRESET_ACTIONS -> {
                        DspMenuItem(
                            label = "Import preset…",
                            selected = false,
                            leadingIcon = Icons.Rounded.FileUpload,
                            onClick = {
                                openMenu = null
                                importLauncher.launch(arrayOf("text/plain", "application/json", "*/*"))
                            },
                        )
                        DspMenuItem(
                            label = "Save preset…",
                            selected = false,
                            leadingIcon = Icons.Rounded.BookmarkAdd,
                            onClick = {
                                openMenu = null
                                presetNameDraft = if (presetName == "Flat") "" else presetName
                                showSaveDialog = true
                            },
                        )
                        DspMenuItem(
                            label = "Export .fac…",
                            selected = false,
                            leadingIcon = Icons.Rounded.FileDownload,
                            onClick = {
                                openMenu = null
                                exportLauncher.launch("${presetName.lowercase().replace(' ', '_')}.fac")
                            },
                        )
                    }

                    DspMenuKind.REPLAY_GAIN -> {
                        ReplayGainMode.entries.forEach { mode ->
                            DspMenuItem(
                                label = mode.label,
                                selected = dspState.replayGainMode == mode,
                                onClick = {
                                    openMenu = null
                                    if (mode == ReplayGainMode.OFF) onSetReplayGainMode(mode)
                                    else guardBitPerfect { onSetReplayGainMode(mode) }
                                },
                            )
                        }
                    }

                    DspMenuKind.CROSSFEED -> {
                        CrossfeedMode.entries.forEach { mode ->
                            val label = if (mode == CrossfeedMode.SPEAKER_ANGLE) "Wide" else mode.label
                            DspMenuItem(
                                label = label,
                                selected = profile.crossfeed == mode,
                                onClick = {
                                    openMenu = null
                                    if (mode == CrossfeedMode.OFF) {
                                        onUpdateProfile(selectedRoute, profile.copy(crossfeed = mode), presetName)
                                    } else {
                                        guardBitPerfect {
                                            onUpdateProfile(selectedRoute, profile.copy(crossfeed = mode), presetName)
                                        }
                                    }
                                },
                            )
                        }
                    }

                    DspMenuKind.DITHER -> {
                        DitherMode.entries.forEach { mode ->
                            val label = when (mode) {
                                DitherMode.AUTO -> "Auto"
                                DitherMode.OFF -> "Off"
                                DitherMode.TPDF -> "Standard"
                                DitherMode.NOISE_SHAPED -> "Shaped"
                            }
                            DspMenuItem(
                                label = label,
                                selected = profile.dither == mode,
                                onClick = {
                                    openMenu = null
                                    onUpdateProfile(selectedRoute, profile.copy(dither = mode), presetName)
                                },
                            )
                        }
                    }

                    null -> Unit
                }
            }
        }

        AnimatedOverlayPresence(visible = activeHint != null) {
            val hint = activeHint ?: return@AnimatedOverlayPresence
            DspGlassDialog(onDismiss = { activeHint = null }) {
                Text(hint.title, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text(hint.body, color = colors.textSecondary, fontSize = 13.5.sp, lineHeight = 20.sp)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    DspPrimaryDialogButton("Got it") { activeHint = null }
                }
            }
        }

        AnimatedOverlayPresence(visible = pendingBitPerfectAction != null) {
            DspGlassDialog(onDismiss = { pendingBitPerfectAction = null }) {
                Text("Leave Bit-Perfect mode?", color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text(
                    "Turning on sound processing will leave Bit-Perfect mode for this USB DAC.",
                    color = colors.textSecondary,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Keep Bit-Perfect",
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { pendingBitPerfectAction = null }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    )
                    DspPrimaryDialogButton("Enable Anyway") {
                        val action = pendingBitPerfectAction
                        pendingBitPerfectAction = null
                        onSetAllowDspOnBitPerfect(true)
                        action?.invoke()
                    }
                }
            }
        }

        AnimatedOverlayPresence(visible = showSaveDialog) {
            DspGlassDialog(onDismiss = { showSaveDialog = false }) {
                Text("Save Preset", color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                OutlinedTextField(
                    value = presetNameDraft,
                    onValueChange = { presetNameDraft = it },
                    placeholder = { Text("Preset name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Cancel",
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showSaveDialog = false }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    )
                    DspPrimaryDialogButton("Save") {
                        val name = presetNameDraft.trim().ifBlank { "Custom" }
                        onSaveCustomPreset(
                            EqPreset(
                                name = name,
                                preampDb = profile.manualPreampDb,
                                bands = profile.bands,
                                crossfeed = profile.crossfeed,
                                sourceFormat = "Saved",
                            ),
                        )
                        onUpdateProfile(selectedRoute, profile, name)
                        showSaveDialog = false
                        onShowMessage("Saved preset $name")
                    }
                }
            }
        }
        } // end CompositionLocalProvider(LocalAppBackdrop provides overlayBackdrop)
    }
}
