package com.clashprojects.acoustiq.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.lyrics.LyricsDocument
import com.clashprojects.acoustiq.lyrics.LyricsSource
import com.clashprojects.acoustiq.online.MediaOverrideStore
import com.clashprojects.acoustiq.playback.ActiveAudioOutput
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.playback.QueueState
import com.clashprojects.acoustiq.playback.SignalPathReport
import com.clashprojects.acoustiq.playback.SignalPathVerdict
import com.clashprojects.acoustiq.ui.chrome.LocalAppBackdrop
import com.clashprojects.acoustiq.ui.components.AnimatedOverlayPresence
import com.clashprojects.acoustiq.ui.components.LyricsOptionsDialog
import com.clashprojects.acoustiq.ui.components.SleepTimerSheet
import com.clashprojects.acoustiq.ui.theme.AcoustiQColors
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.AppearanceState
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.kyant.backdrop.backdrops.LayerBackdrop
import kotlinx.coroutines.CoroutineScope

/** Wide/tablet side-by-side Now Playing layout (left player stays uncovered, right hosts Lyrics or Customizer). */
@Composable
internal fun NowPlayingTabletSplit(
    context: Context,
    controller: PlaybackController,
    current: AudioTrack,
    imageLoader: ImageLoader,
    isLightPlayerBg: Boolean,
    coverSeed: Color?,
    colors: AcoustiQColors,
    overArtColors: AcoustiQColors,
    OverArtPrimary: Color,
    OverArtSecondary: Color,
    layoutConfig: PlayerLayoutConfig,
    savedPresets: List<SavedPlayerPreset>,
    activeSavedPresetId: String?,
    qualityBadge: PlayerQualityBadge,
    signalPath: SignalPathReport,
    activeOutput: ActiveAudioOutput,
    routeCaption: String,
    isPlaying: Boolean,
    durationMs: Long,
    queueState: QueueState,
    glassMode: GlassMode,
    appearance: AppearanceState,
    lyricsDoc: LyricsDocument,
    lyricsOffsetMs: Long,
    customizeMode: Boolean,
    showPresetsTab: Boolean,
    selectedZone: PlayerZone?,
    artScaleState: State<Float>,
    currentIsDismissing: Boolean,
    swipeThresholdPx: Float,
    dragX: Animatable<Float, AnimationVector1D>,
    dragXRaw: MutableFloatState,
    isSwipingX: Boolean,
    setSwipingX: (Boolean) -> Unit,
    scope: CoroutineScope,
    onSelectZone: (PlayerZone?) -> Unit,
    onShowPresetsTabChange: (Boolean) -> Unit,
    onUpdateLayout: (PlayerLayoutConfig, String?) -> Unit,
    onSavedPresetsChanged: (List<SavedPlayerPreset>, String?) -> Unit,
    onOpenAlbum: (AudioTrack) -> Unit,
    onOpenArtist: (AudioTrack) -> Unit,
    onOpenLyricsOptions: () -> Unit,
    onSearchLyricsOnline: () -> Unit = {},
    onOpenQueueSheet: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenSignalPath: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Tablet / Landscape >= 600dp Split Layout: left stays fully uncovered, right hosts Lyrics or Customizer.
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tabletFullBleed = layoutConfig.artworkStyle == PlayerArtworkStyle.FULL_BLEED
        Box(
            modifier = Modifier
                .weight(0.46f)
                .fillMaxHeight()
                .then(
                    if (tabletFullBleed) {
                        Modifier.clip(RoundedCornerShape(24.dp))
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (tabletFullBleed) {
                FullBleedArtworkBackdrop(
                    track = current,
                    imageLoader = imageLoader,
                    isLightBg = isLightPlayerBg,
                    fadeStyle = layoutConfig.fullBleedFade,
                    fadeStrength = layoutConfig.fullBleedFadeStrength,
                    tintColor = coverSeed ?: colors.accent,
                    artScaleProvider = { artScaleState.value },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            CustomNowPlayingPortraitBody(
                controller = controller,
                current = current,
                imageLoader = imageLoader,
                config = layoutConfig,
                qualityBadge = qualityBadge,
                isBitPerfect = signalPath.verdict == SignalPathVerdict.BIT_PERFECT,
                activeOutput = activeOutput,
                routeCaption = routeCaption,
                isPlaying = isPlaying,
                durationMs = durationMs,
                shuffleEnabled = queueState.shuffleEnabled,
                repeatMode = queueState.repeatMode,
                glassMode = glassMode,
                appearance = appearance,
                overArtColors = overArtColors,
                lyricsDoc = lyricsDoc,
                hasLyrics = false,
                lyricsOffsetMs = lyricsOffsetMs,
                showLyrics = false,
                fullscreenLyrics = false,
                fullscreenChromeAlpha = 1f,
                lyricsProgressProvider = { 0f },
                fullscreenProgressProvider = { 0f },
                isEditing = customizeMode,
                showPresetsTab = showPresetsTab,
                selectedZone = selectedZone,
                artScaleProvider = { artScaleState.value },
                cameraZoomProvider = { 1f },
                cameraTxProvider = { 0f },
                cameraTyProvider = { 0f },
                artworkSwipeModifier = Modifier.artworkTrackSwipe(
                    enabled = { !customizeMode && !currentIsDismissing },
                    swipeThresholdPx = swipeThresholdPx,
                    dragX = dragX,
                    dragXRaw = dragXRaw,
                    isSwipingX = { isSwipingX },
                    setSwipingX = setSwipingX,
                    scope = scope,
                    onSkipNext = onNext,
                    onSkipPrevious = onPrevious,
                ),
                onSelectZone = onSelectZone,
                onBodyViewportMeasured = { _, _, _ -> },
                onZoneRectMeasured = { _, _ -> },
                onUpdateLayout = { updated -> onUpdateLayout(updated, null) },
                onOpenAlbum = onOpenAlbum,
                onOpenArtist = onOpenArtist,
                onFlipLyrics = {},
                onCloseLyrics = {},
                onEnterFullscreen = {},
                onExitFullscreen = {},
                onTapLyricsStage = {},
                onOpenLyricsOptions = onOpenLyricsOptions,
                onOpenQueueSheet = onOpenQueueSheet,
                onOpenAudioOutput = onOpenAudioOutput,
                onOpenSignalPath = onOpenSignalPath,
                onOpenSleepTimer = onOpenSleepTimer,
                onPrevious = onPrevious,
                onTogglePlayPause = onTogglePlayPause,
                onNext = onNext,
                tabletSplitPreview = true,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (tabletFullBleed) Modifier.padding(horizontal = 12.dp, vertical = 8.dp) else Modifier),
            )
        }

        if (customizeMode) {
            val selectedIdx = selectedZone?.let { layoutConfig.order.indexOf(it) } ?: -1
            Box(
                modifier = Modifier
                    .weight(0.54f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                if (!showPresetsTab && selectedZone == null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Text(
                            text = "Tap any part of the player on the left to edit it",
                            style = AcoustiQTypography.RowSubtitle.copy(fontSize = 14.sp),
                            color = OverArtSecondary,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(OverArtPrimary)
                                .clickable { onShowPresetsTabChange(true) }
                                .padding(horizontal = 18.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = "Browse presets",
                                style = AcoustiQTypography.RowTitle.copy(fontSize = 13.sp),
                                color = if (isLightPlayerBg) Color.White else Color(0xFF0F141C),
                            )
                        }
                    }
                } else {
                    PlayerCustomInspectorSheet(
                        showPresetsTab = showPresetsTab,
                        selectedZone = selectedZone,
                        config = layoutConfig,
                        savedPresets = savedPresets,
                        activeSavedPresetId = activeSavedPresetId,
                        qualityBadge = qualityBadge,
                        coverTintColor = coverSeed ?: colors.accent,
                        glassMode = glassMode,
                        canMoveUp = selectedIdx > 0,
                        canMoveDown = selectedIdx >= 0 && selectedIdx < layoutConfig.order.lastIndex,
                        onMoveZone = { zone, dir ->
                            onUpdateLayout(
                                layoutConfig.copy(
                                    order = PlayerLayoutConfig.moveZone(layoutConfig.order, zone, dir),
                                ).asCustom(),
                                null,
                            )
                        },
                        onApplyPreset = { preset -> onUpdateLayout(PlayerLayoutConfig.forPreset(preset), null) },
                        onApplySavedPreset = { saved -> onUpdateLayout(saved.config.asCustom(), saved.id) },
                        onSavePreset = { name ->
                            val nextList = PlayerLayoutPreferences.savePreset(context, name, layoutConfig)
                            onSavedPresetsChanged(nextList, PlayerLayoutPreferences.loadActiveSavedPresetId(context))
                        },
                        onDeletePreset = { id ->
                            onSavedPresetsChanged(
                                PlayerLayoutPreferences.deletePreset(context, id),
                                PlayerLayoutPreferences.loadActiveSavedPresetId(context),
                            )
                        },
                        onUpdateConfig = { updated -> onUpdateLayout(updated, null) },
                        onCloseZone = { onSelectZone(null) },
                        isEmbeddedPanel = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            TabletPlayerPane(
                controller = controller,
                current = current,
                lyrics = lyricsDoc,
                appearance = appearance,
                overArtColors = overArtColors,
                isPlaying = isPlaying,
                onOpenLyricsOptions = onOpenLyricsOptions,
                onSearchLyricsOnline = onSearchLyricsOnline,
                onOpenSignalPath = onOpenSignalPath,
                modifier = Modifier
                    .weight(0.54f)
                    .fillMaxHeight(),
            )
        }
    }
}

/** Sibling overlays rendered outside overlayBackdrop so every popup blurs the full Now Playing surface. */
@Composable
internal fun NowPlayingOverlays(
    context: Context,
    controller: PlaybackController,
    current: AudioTrack,
    glassActive: Boolean,
    overlayBackdrop: LayerBackdrop,
    isLightPlayerBg: Boolean,
    isTabletOrWide: Boolean,
    customizeMode: Boolean,
    showPresetsTab: Boolean,
    selectedZone: PlayerZone?,
    layoutConfig: PlayerLayoutConfig,
    savedPresets: List<SavedPlayerPreset>,
    activeSavedPresetId: String?,
    qualityBadge: PlayerQualityBadge,
    coverSeed: Color?,
    colors: AcoustiQColors,
    glassMode: GlassMode,
    showPlayerMenu: Boolean,
    moreAnchorBounds: Rect?,
    sleepTimer: PlaybackController.SleepTimerState,
    showLyrics: Boolean,
    showSleepTimerSheet: Boolean,
    showLyricsOptions: Boolean,
    showResetConfirm: Boolean,
    lyricsDoc: LyricsDocument,
    appearance: AppearanceState,
    lyricsOffsetMs: Long,
    onShowPresetsTabChange: (Boolean) -> Unit,
    onSelectZone: (PlayerZone?) -> Unit,
    onUpdateLayout: (PlayerLayoutConfig, String?) -> Unit,
    onSavedPresetsChanged: (List<SavedPlayerPreset>, String?) -> Unit,
    onSheetTopMeasured: (Float) -> Unit,
    onDismissPlayerMenu: () -> Unit,
    onToggleLyrics: (() -> Unit)?,
    onOpenSleepTimer: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenSignalPath: () -> Unit,
    onEnterCustomize: () -> Unit,
    onOpenCoverAndLyrics: (AudioTrack) -> Unit = {},
    onEditInfo: ((AudioTrack) -> Unit)? = null,
    onOpenTrackOptions: (AudioTrack, Rect?) -> Unit,
    onDismissSleepTimer: () -> Unit,
    onChangeLyricsFontScale: (Float) -> Unit,
    onChangeLyricsCentered: (Boolean) -> Unit,
    onChangeLyricsStyle: (String) -> Unit,
    onDismissLyricsOptions: () -> Unit,
    onDismissResetConfirm: () -> Unit,
    onConfirmResetLayout: () -> Unit,
) {
CompositionLocalProvider(
    LocalAppBackdrop provides if (glassActive) overlayBackdrop else null,
    LocalPlayerIsLightBg provides isLightPlayerBg,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Dismiss open sheet when tapping outside it so clicks never fall through to hidden items.
        val customSheetOpen = customizeMode && !isTabletOrWide && !showLyrics &&
            (showPresetsTab || selectedZone != null)
        if (customSheetOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(interactionSource = null, indication = null) {
                        if (showPresetsTab) onShowPresetsTabChange(false) else onSelectZone(null)
                    },
            )
        }
        AnimatedVisibility(
            visible = customizeMode && !isTabletOrWide && !showLyrics,
            enter = fadeIn(tween(180)) + slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 2 },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            val selectedIdx = selectedZone?.let { layoutConfig.order.indexOf(it) } ?: -1
            PlayerCustomInspectorSheet(
                showPresetsTab = showPresetsTab,
                selectedZone = selectedZone,
                config = layoutConfig,
                savedPresets = savedPresets,
                activeSavedPresetId = activeSavedPresetId,
                qualityBadge = qualityBadge,
                coverTintColor = coverSeed ?: colors.accent,
                glassMode = glassMode,
                canMoveUp = selectedIdx > 0,
                canMoveDown = selectedIdx >= 0 && selectedIdx < layoutConfig.order.lastIndex,
                onMoveZone = { zone, dir ->
                    onUpdateLayout(
                        layoutConfig.copy(
                            order = PlayerLayoutConfig.moveZone(layoutConfig.order, zone, dir),
                        ).asCustom(),
                        null,
                    )
                },
                onApplyPreset = { preset -> onUpdateLayout(PlayerLayoutConfig.forPreset(preset), null) },
                onApplySavedPreset = { saved -> onUpdateLayout(saved.config.asCustom(), saved.id) },
                onSavePreset = { name ->
                    val nextList = PlayerLayoutPreferences.savePreset(context, name, layoutConfig)
                    onSavedPresetsChanged(nextList, PlayerLayoutPreferences.loadActiveSavedPresetId(context))
                },
                onDeletePreset = { id ->
                    onSavedPresetsChanged(
                        PlayerLayoutPreferences.deletePreset(context, id),
                        PlayerLayoutPreferences.loadActiveSavedPresetId(context),
                    )
                },
                onUpdateConfig = { updated -> onUpdateLayout(updated, null) },
                onCloseZone = { onSelectZone(null) },
                onSheetTopMeasured = onSheetTopMeasured,
            )
        }
        PlayerMenu(
            visible = showPlayerMenu,
            anchor = moreAnchorBounds,
            sleepTimer = sleepTimer,
            lyricsOpen = showLyrics,
            onDismiss = onDismissPlayerMenu,
            onToggleLyrics = onToggleLyrics,
            onOpenSleepTimer = onOpenSleepTimer,
            onOpenAudioOutput = onOpenAudioOutput,
            onOpenSignalPath = onOpenSignalPath,
            onCustomizePlayer = onEnterCustomize,
            onOpenCoverAndLyrics = { onOpenCoverAndLyrics(current) },
            onEditInfo = if (onEditInfo != null && current.id >= 0L) {
                { onEditInfo(current) }
            } else {
                null
            },
            onOpenTrackOptions = { onOpenTrackOptions(current, moreAnchorBounds) },
        )

        AnimatedOverlayPresence(visible = showSleepTimerSheet) {
            SleepTimerSheet(
                state = sleepTimer,
                onSelectMinutes = { minutes ->
                    controller.startSleepTimer(minutes * 60_000L)
                },
                onSelectEndOfTrack = {
                    controller.startSleepAfterTrack()
                },
                onCancelTimer = {
                    controller.cancelSleepTimer()
                },
                onDismiss = onDismissSleepTimer,
            )
        }

        AnimatedOverlayPresence(visible = showLyricsOptions) {
            LyricsOptionsDialog(
                document = lyricsDoc,
                fontScale = appearance.lyricsFontScale,
                centered = appearance.lyricsCentered,
                lyricsStyle = appearance.lyricsStyle,
                lyricsOffsetMs = lyricsOffsetMs,
                onChangeFontScale = onChangeLyricsFontScale,
                onChangeCentered = onChangeLyricsCentered,
                onChangeStyle = onChangeLyricsStyle,
                onAdjustOffset = { controller.adjustLyricsOffsetMs(it) },
                onResetOffset = { controller.setLyricsOffsetMs(0L) },
                onExportLrc = {
                    val savedName = exportLyricsToDownloads(context, current, lyricsDoc)
                    val msg = if (savedName != null) "Saved to Downloads/$savedName" else "Nothing to export"
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                },
                onChangeLyrics = { onOpenCoverAndLyrics(current) },
                onUseFileLyrics = if (
                    lyricsDoc.source == LyricsSource.ONLINE_SELECTED ||
                    lyricsDoc.source == LyricsSource.ONLINE_FETCHED ||
                    lyricsDoc.source == LyricsSource.CUSTOM_LOCAL
                ) {
                    {
                        MediaOverrideStore.clearLyricsOverrides(context, current.id)
                        Toast.makeText(context, "Switched back to file lyrics", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    null
                },
                onDismiss = onDismissLyricsOptions,
            )
        }

        if (showResetConfirm) {
            val dialogBg = if (isLightPlayerBg) Color.White else Color(0xFF1A1B1F)
            val dialogFg = if (isLightPlayerBg) Color(0xFF0F141C) else Color.White
            val dialogSub = dialogFg.copy(alpha = 0.65f)
            val dangerColor = if (isLightPlayerBg) Color(0xFFB3261E) else Color(0xFFFF6B6B)
            AlertDialog(
                onDismissRequest = onDismissResetConfirm,
                containerColor = dialogBg,
                title = {
                    Text(
                        text = "Reset layout?",
                        style = AcoustiQTypography.RowTitle.copy(fontSize = 16.sp),
                        color = dialogFg,
                    )
                },
                text = {
                    Text(
                        text = "Put all player items back to the default layout? Saved presets will not be deleted.",
                        style = AcoustiQTypography.RowSubtitle.copy(fontSize = 13.5.sp),
                        color = dialogSub,
                    )
                },
                dismissButton = {
                    TextButton(onClick = onDismissResetConfirm) {
                        Text("Cancel", color = dialogSub)
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = onConfirmResetLayout,
                    ) {
                        Text("Reset", color = dangerColor, fontWeight = FontWeight.SemiBold)
                    }
                },
            )
        }
    }
}
        }

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
