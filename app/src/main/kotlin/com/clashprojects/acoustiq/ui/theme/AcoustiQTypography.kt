package com.clashprojects.acoustiq.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.clashprojects.acoustiq.R

@OptIn(ExperimentalTextApi::class)
private fun gsFlex(
    weight: Float,
    width: Float = 100f,
    round: Float = 0f,
    opticalSize: Float = 16f,
    grade: Float = 0f,
): FontFamily = FontFamily(
    Font(
        R.font.google_sans_flex,
        weight = when {
            weight >= 700f -> FontWeight.Bold
            weight >= 600f -> FontWeight.SemiBold
            weight >= 500f -> FontWeight.Medium
            else -> FontWeight.Normal
        },
        variationSettings = FontVariation.Settings(
            FontVariation.weight(weight.toInt().coerceIn(1, 1000)),
            FontVariation.width(width),
            FontVariation.Setting("ROND", round),
            FontVariation.Setting("opsz", opticalSize),
            FontVariation.Setting("GRAD", grade),
        ),
    ),
)

private val GsRegular = gsFlex(weight = 400f, opticalSize = 15f)
private val GsMedium = gsFlex(weight = 500f, opticalSize = 15f)
private val GsSemiBold = gsFlex(weight = 600f, opticalSize = 16f)
private val GsBold = gsFlex(weight = 700f, opticalSize = 20f)
private val GsBoldDisplay = gsFlex(weight = 700f, round = 20f, opticalSize = 26f)

private val JetBrainsMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_regular, FontWeight.Medium),
    Font(R.font.jetbrains_mono_bold, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

/**
 * Typography tokens obeying ui-invariants.md Section 4:
 * - Google Sans Flex variable font across UI, Player, and Lyrics
 * - Two weights apart: SemiBold (w600) titles over Regular (w400) subtitles
 * - Tabular monospace (`tnum`) strictly for telemetry, rates, timers, and hashes
 */
object AcoustiQTypography {
    val DisplayFont: FontFamily = GsBoldDisplay
    val BodyFont: FontFamily = GsRegular
    val MediumFont: FontFamily = GsMedium
    val SemiBoldFont: FontFamily = GsSemiBold

    val ScreenTitle = TextStyle(
        fontFamily = GsBoldDisplay,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    )

    val PlayerTitle = TextStyle(
        fontFamily = GsBold,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.25).sp,
    )

    val PlayerSubtitle = TextStyle(
        fontFamily = GsMedium,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )

    val SectionHeader = TextStyle(
        fontFamily = GsSemiBold,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.7.sp,
    )

    val RowTitle = TextStyle(
        fontFamily = GsSemiBold,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )

    val RowSubtitle = TextStyle(
        fontFamily = GsRegular,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )

    val MonoTelemetry = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum",
    )

    val MonoBadge = TextStyle(
        fontFamily = GsMedium,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontFeatureSettings = "tnum",
    )

    val PlayerTimer = TextStyle(
        fontFamily = GsMedium,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum",
    )

    val PlayerSpec = TextStyle(
        fontFamily = GsMedium,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 14.sp,
        fontFeatureSettings = "tnum",
    )

    val DockLabel = TextStyle(
        fontFamily = GsSemiBold,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 13.sp,
    )

    fun toMaterialTypography(): Typography = Typography(
        displaySmall = ScreenTitle,
        headlineMedium = ScreenTitle,
        headlineSmall = PlayerTitle,
        titleLarge = PlayerTitle,
        titleMedium = RowTitle,
        titleSmall = SectionHeader,
        bodyLarge = RowTitle.copy(fontFamily = GsRegular, fontWeight = FontWeight.Normal),
        bodyMedium = RowSubtitle,
        bodySmall = RowSubtitle.copy(fontSize = 12.sp, lineHeight = 16.sp),
        labelLarge = RowTitle.copy(fontSize = 14.sp),
        labelMedium = SectionHeader,
        labelSmall = DockLabel,
    )
}
