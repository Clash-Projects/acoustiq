package com.clashprojects.acoustiq.ui.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
 * Appearance settings sheet with Dark/Light polarity, accent presets, and unified Glass switch.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearancePreviewSheet(
    appearance: AppearanceState,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectAccent: (AccentPreset) -> Unit,
    onSelectGlassMode: (GlassMode) -> Unit,
    onToggleProgressiveBlur: (Boolean) -> Unit,
    onToggleAutoFoldDock: (Boolean) -> Unit,
    onToggleDynamicTint: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    val apiSupportsGlass = isLiquidGlassSupported()

    AcoustiQModalSheet(
        onDismiss = onDismiss,
        maxWidth = 520.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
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

            SectionBlock(title = "Theme") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        SelectableChip(
                            label = mode.label,
                            selected = appearance.themeMode == mode,
                            swatchColor = when (mode) {
                                ThemeMode.DARK -> Color(0xFF000000)
                                ThemeMode.LIGHT -> Color(0xFFFFFFFF)
                                ThemeMode.SYSTEM -> Color(0xFF8E8E93)
                            },
                            onClick = { onSelectTheme(mode) },
                        )
                    }
                }
            }

            SectionBlock(title = "Accent") {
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

            SectionBlock(title = "Display & Chrome") {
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
                        title = "Liquid Glass",
                        subtitle = if (apiSupportsGlass) {
                            "Translucent frosted glass on dock, mini-player, and menus"
                        } else {
                            "Requires Android 12 or higher"
                        },
                        checked = appearance.isLiquidGlass && apiSupportsGlass,
                        enabled = apiSupportsGlass,
                        onCheckedChange = { enabled ->
                            if (apiSupportsGlass) {
                                onSelectGlassMode(if (enabled) GlassMode.OPTICAL else GlassMode.OFF)
                            }
                        },
                    )
                    HairlineDivider()
                    ToggleOptionRow(
                        title = "Edge Blur",
                        subtitle = "Soften tracks scrolling behind the status bar",
                        checked = appearance.progressiveBlurEnabled,
                        onCheckedChange = onToggleProgressiveBlur,
                    )
                    HairlineDivider()
                    ToggleOptionRow(
                        title = "Fold Bar on Scroll",
                        subtitle = "Shrink tabs beside mini-player while scrolling",
                        checked = appearance.autoFoldDock,
                        onCheckedChange = onToggleAutoFoldDock,
                    )
                    HairlineDivider()
                    ToggleOptionRow(
                        title = "Cover Tint",
                        subtitle = "Subtle background tint matched to current cover",
                        checked = appearance.dynamicTintEnabled,
                        onCheckedChange = onToggleDynamicTint,
                    )
                }
                GlassOpticsPreviewCard(
                    appearance = appearance,
                )
            }
        }
    }
}

@Composable
private fun HairlineDivider() {
    val colors = LocalAcoustiQColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(colors.hairline),
    )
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
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LocalAcoustiQColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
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
                color = if (enabled) colors.textPrimary else colors.textSecondary,
            )
            Text(
                text = subtitle,
                style = AcoustiQTypography.RowSubtitle,
                color = colors.textSecondary,
            )
        }
        AcoustiQSwitch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
        )
    }
}

/**
 * Interactive miniature optical preview stage allowing live touch & lens drag comparisons
 * across Glass Quality modes without leaving the Appearance sheet.
 */
@Composable
fun GlassOpticsPreviewCard(
    appearance: AppearanceState,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAcoustiQColors.current
    val previewBackdrop = rememberLayerBackdrop()
    var previewTab by remember { mutableStateOf(AcoustiQTab.HOME) }
    val glassActive = appearance.isLiquidGlass && isLiquidGlassSupported()

    val baseBg = if (colors.isDark) Color(0xFF0B0C10) else Color(0xFFECEDF2)
    val blobA = colors.accent.copy(alpha = if (colors.isDark) 0.34f else 0.24f)
    val blobB = if (colors.isDark) Color(0xFF3A3F52).copy(alpha = 0.55f) else Color(0xFFC7CCD8).copy(alpha = 0.72f)
    val blobC = if (colors.isDark) Color(0xFF1F2330) else Color(0xFFFFFFFF)

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(18.dp))
                .border(0.5.dp, colors.hairline, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            // Layered tonal surface behind the dock so refraction stays crisp instead of muddy rainbow colors
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .then(if (glassActive) Modifier.layerBackdrop(previewBackdrop) else Modifier)
                    .background(baseBg),
            ) {
                Box(
                    modifier = Modifier
                        .size(150.dp)
                        .align(Alignment.TopEnd)
                        .background(
                            Brush.radialGradient(colors = listOf(blobA, Color.Transparent)),
                        ),
                )
                Box(
                    modifier = Modifier
                        .size(130.dp)
                        .align(Alignment.BottomStart)
                        .background(
                            Brush.radialGradient(colors = listOf(blobB, Color.Transparent)),
                        ),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center)
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repeat(3) { idx ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (idx == 1) colors.accent.copy(alpha = 0.16f) else blobC.copy(alpha = 0.65f)),
                        )
                    }
                }
                Text(
                    text = "Preview",
                    style = AcoustiQTypography.MonoBadge.copy(fontWeight = FontWeight.Medium),
                    color = colors.textSecondary.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                )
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
                    modifier = Modifier.padding(top = 24.dp, bottom = 10.dp, start = 14.dp, end = 14.dp),
                )
            }
        }
    }
}
