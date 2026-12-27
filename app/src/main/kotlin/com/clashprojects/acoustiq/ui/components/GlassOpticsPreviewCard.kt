package com.clashprojects.acoustiq.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.ui.chrome.AcoustiQTab
import com.clashprojects.acoustiq.ui.chrome.LocalAppBackdrop
import com.clashprojects.acoustiq.ui.chrome.LocalGlassMode
import com.clashprojects.acoustiq.ui.chrome.LocalGlassPerformanceMode
import com.clashprojects.acoustiq.ui.chrome.OpticalTabBar
import com.clashprojects.acoustiq.ui.chrome.isLiquidGlassSupported
import com.clashprojects.acoustiq.ui.theme.AcoustiQTypography
import com.clashprojects.acoustiq.ui.theme.AppearanceState
import com.clashprojects.acoustiq.ui.theme.LocalAcoustiQColors
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * Interactive dock preview with crisp miniature album cards underneath so Liquid Glass refraction
 * and flat Matte mode are immediately distinguishable.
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

    val baseBg = if (colors.isDark) Color(0xFF0D0E12) else Color(0xFFE8EBF0)
    val tilePalettes = remember {
        listOf(
            Color(0xFF8A1727) to Color(0xFF26103C),
            Color(0xFF0C4A6E) to Color(0xFF0891B2),
            Color(0xFF5C4308) to Color(0xFFD97706),
            Color(0xFF2E1065) to Color(0xFF7C3AED),
        )
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .height(126.dp)
                .clip(RoundedCornerShape(18.dp))
                .border(0.5.dp, colors.hairline, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .then(if (glassActive) Modifier.layerBackdrop(previewBackdrop) else Modifier)
                    .background(baseBg),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tilePalettes.forEach { (start, end) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(88.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Brush.linearGradient(listOf(start, end))),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    (if (colors.isDark) Color.Black else Color(0xFFF2F4F7)).copy(alpha = 0.45f),
                                ),
                            ),
                        ),
                )
            }

            Text(
                text = if (glassActive) "Liquid Glass" else "Matte",
                style = AcoustiQTypography.MonoBadge.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                color = if (colors.isDark) Color.White else Color(0xFF0B0D12),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background((if (colors.isDark) Color.Black else Color.White).copy(alpha = if (colors.isDark) 0.48f else 0.78f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )

            CompositionLocalProvider(
                LocalAppBackdrop provides if (glassActive) previewBackdrop else null,
                LocalGlassMode provides appearance.glassMode,
                LocalGlassPerformanceMode provides appearance.betterGlassPerformance,
            ) {
                OpticalTabBar(
                    selectedTab = previewTab,
                    glassMode = appearance.glassMode,
                    onSelectTab = { previewTab = it },
                    modifier = Modifier.padding(bottom = 12.dp, start = 14.dp, end = 14.dp),
                )
            }
        }
    }
}
