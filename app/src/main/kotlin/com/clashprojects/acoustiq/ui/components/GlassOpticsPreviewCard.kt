package com.clashprojects.acoustiq.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.AppearanceState
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors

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
