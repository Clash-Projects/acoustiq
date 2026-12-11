package com.clashprojects.acoustiq.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clashprojects.acoustiq.ui.chrome.AcoustiQTab
import com.clashprojects.acoustiq.ui.chrome.LocalAppBackdrop
import com.clashprojects.acoustiq.ui.chrome.LocalGlassMode
import com.clashprojects.acoustiq.ui.chrome.LocalGlassPerformanceMode
import com.clashprojects.acoustiq.ui.chrome.OpticalTabBar
import com.clashprojects.acoustiq.ui.chrome.isLiquidGlassSupported
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.clashprojects.acoustiq.ui.theme.AccentPreset
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.AppearanceState
import com.clashprojects.acoustiq.ui.theme.GlassMode
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.clashprojects.acoustiq.ui.theme.ThemeMode

/**
 * Temporary Phase 3 Appearance settings sheet with scroll-touch guard and non-overlapping
 * accent-ringed selector chips (replaced by full multi-page Settings screens in Phase 5).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppearancePreviewSheet(
    appearance: AppearanceState,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectAccent: (AccentPreset) -> Unit,
    onSelectGlassMode: (GlassMode) -> Unit,
    onToggleBetterGlassPerformance: (Boolean) -> Unit,
    onToggleProgressiveBlur: (Boolean) -> Unit,
    onToggleAutoFoldDock: (Boolean) -> Unit,
    onToggleDynamicTint: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val apiSupportsGlass = isLiquidGlassSupported()
    val apiSupportsOptical = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .guardSheetFromContentTouches(sheetState)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Appearance",
                    style = AcoustiQTypography.ScreenTitle,
                    color = colors.textPrimary,
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.textPrimary.copy(alpha = 0.08f))
                        .border(0.5.dp, colors.hairline, CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            SectionBlock(title = "THEME") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        SelectableChip(
                            label = mode.label,
                            selected = appearance.themeMode == mode,
                            swatchColor = when (mode) {
                                ThemeMode.DARK -> Color(0xFF0D0D0F)
                                ThemeMode.AMOLED -> Color(0xFF000000)
                                ThemeMode.LIGHT -> Color(0xFFFFFFFF)
                                ThemeMode.BRAUN -> Color(0xFFECE8E1)
                            },
                            onClick = { onSelectTheme(mode) },
                        )
                    }
                }
            }

            SectionBlock(title = "ACCENT") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AccentPreset.entries.forEach { preset ->
                        SelectableChip(
                            label = preset.label,
                            selected = appearance.accentPreset == preset,
                            swatchColor = when (preset) {
                                AccentPreset.CYAN -> if (colors.isDark) Color(0xFF00D2FF) else Color(0xFF00739E)
                                AccentPreset.AMBER -> if (colors.isDark) Color(0xFFFFA726) else Color(0xFF9E5800)
                                AccentPreset.MONOCHROME -> if (colors.isDark) Color(0xFFFFFFFF) else Color(0xFF111317)
                            },
                            onClick = { onSelectAccent(preset) },
                        )
                    }
                }
            }

            SectionBlock(title = "LIQUID GLASS") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassMode.entries.forEach { mode ->
                        val enabled = when (mode) {
                            GlassMode.OPTICAL -> apiSupportsOptical || apiSupportsGlass
                            GlassMode.FROST -> apiSupportsGlass
                            GlassMode.OFF -> true
                        }
                        SelectableChip(
                            label = mode.label,
                            selected = appearance.glassMode == mode,
                            enabled = enabled,
                            onClick = { if (enabled) onSelectGlassMode(mode) },
                        )
                    }
                }
                val glassHint = when {
                    !apiSupportsGlass -> "Glass effects require Android 12 or higher."
                    appearance.glassMode == GlassMode.OPTICAL && !apiSupportsOptical ->
                        "Optical lens refraction requires Android 13+; frosted glass active."
                    appearance.glassMode == GlassMode.OPTICAL ->
                        "Refracting glass on navigation bar and mini-player."
                    appearance.glassMode == GlassMode.FROST ->
                        "Lighter translucent frost tuned for sustained frame rates."
                    else ->
                        "Solid matte surfaces with crisp borders."
                }
                Text(
                    text = glassHint,
                    style = AcoustiQTypography.RowSubtitle,
                    color = colors.textSecondary,
                )
                GlassOpticsPreviewCard(
                    appearance = appearance,
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceElevated)
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ToggleOptionRow(
                    title = "Better Performance for Glass",
                    subtitle = "Single-pass refraction tuned for smooth 120 Hz scrolling",
                    checked = appearance.betterGlassPerformance,
                    onCheckedChange = onToggleBetterGlassPerformance,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(colors.hairline),
                )
                ToggleOptionRow(
                    title = "Edge Blur",
                    subtitle = "Soften tracks scrolling behind the status bar",
                    checked = appearance.progressiveBlurEnabled,
                    onCheckedChange = onToggleProgressiveBlur,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(colors.hairline),
                )
                ToggleOptionRow(
                    title = "Fold Bar on Scroll",
                    subtitle = "Shrink tabs beside mini-player while scrolling",
                    checked = appearance.autoFoldDock,
                    onCheckedChange = onToggleAutoFoldDock,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(colors.hairline),
                )
                ToggleOptionRow(
                    title = "Cover Tint",
                    subtitle = "Subtle background tint matched to current cover",
                    checked = appearance.dynamicTintEnabled,
                    onCheckedChange = onToggleDynamicTint,
                )
            }
        }
    }
}

@Composable
private fun SectionBlock(
    title: String,
    content: @Composable () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            style = AcoustiQTypography.SectionHeader,
            color = colors.textSecondary,
        )
        content()
    }
}

@Composable
private fun SelectableChip(
    label: String,
    selected: Boolean,
    swatchColor: Color? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    // Tonal highlight + accent outline prevents accent-on-accent dot invisibility
    val bg = when {
        selected -> colors.accent.copy(alpha = 0.14f)
        else -> colors.surfaceElevated
    }
    val fg = when {
        !enabled -> colors.textSecondary.copy(alpha = 0.5f)
        selected -> colors.textPrimary
        else -> colors.textPrimary
    }
    val border = if (selected) colors.accent else colors.hairline
    val borderWidth = if (selected) 1.5.dp else 0.5.dp

    val chipShape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .clip(chipShape)
            .background(bg)
            .border(borderWidth, border, chipShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (swatchColor != null) {
            val dotRing = if (colors.isDark) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.22f)
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(swatchColor)
                    .border(0.75.dp, dotRing, CircleShape),
            )
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = label,
            style = AcoustiQTypography.RowSubtitle.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = fg,
        )
    }
}

@Composable
private fun ToggleOptionRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = AcoustiQTypography.RowTitle,
                color = colors.textPrimary,
            )
            Text(
                text = subtitle,
                style = AcoustiQTypography.RowSubtitle,
                color = colors.textSecondary,
            )
        }
        AcoustiQSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

/**
 * Interactive miniature optical preview stage allowing live touch & lens drag comparisons
 * across Glass Quality modes without leaving the Appearance sheet.
 */
@Composable
private fun GlassOpticsPreviewCard(
    appearance: AppearanceState,
) {
    val colors = LocalAcoustiQColors.current
    val previewBackdrop = rememberLayerBackdrop()
    var previewTab by remember { mutableStateOf(AcoustiQTab.HOME) }
    val glassActive = appearance.isLiquidGlass && isLiquidGlassSupported()

    val patternBrush = remember(colors.canvas, colors.accent) {
        Brush.linearGradient(
            colors = listOf(
                colors.accent.copy(alpha = if (colors.isDark) 0.42f else 0.30f),
                colors.canvas,
                colors.genuineEmerald.copy(alpha = if (colors.isDark) 0.32f else 0.22f),
                colors.suspiciousAmber.copy(alpha = if (colors.isDark) 0.34f else 0.24f),
            ),
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(114.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(0.5.dp, colors.hairline, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(if (glassActive) Modifier.layerBackdrop(previewBackdrop) else Modifier)
                .background(colors.canvas)
                .background(patternBrush),
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "LIVE LENS PREVIEW",
                    style = AcoustiQTypography.MonoBadge,
                    color = colors.textSecondary,
                )
                Text(
                    text = "· Tap or drag pill",
                    style = AcoustiQTypography.MonoBadge,
                    color = colors.textSecondary,
                )
            }
        }

        CompositionLocalProvider(
            LocalAppBackdrop provides if (glassActive) previewBackdrop else null,
            LocalGlassMode provides appearance.glassMode,
            LocalGlassPerformanceMode provides appearance.betterGlassPerformance,
        ) {
            OpticalTabBar(
                selectedTab = previewTab,
                glassMode = appearance.glassMode,
                onSelectTab = { previewTab = it },
                modifier = Modifier
                    .padding(top = 24.dp, bottom = 10.dp, start = 14.dp, end = 14.dp),
            )
        }
    }
}
