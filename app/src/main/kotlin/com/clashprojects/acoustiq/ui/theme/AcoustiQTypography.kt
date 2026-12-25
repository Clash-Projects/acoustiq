package com.clashprojects.acoustiq.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
 * Typography tokens obeying ui-invariants.md Section 4.
 * Backed by Compose state so switching `AppFontOption` updates headings, titles, and body text
 * immediately across every screen without per-screen plumbing. `MonoTelemetry` stays JetBrains Mono.
 */
object AcoustiQTypography {
    private var activeAppFont by mutableStateOf(AppFontOption.GOOGLE_SANS_FLEX)

    fun applyAppFont(option: AppFontOption) {
        if (activeAppFont != option) {
            activeAppFont = option
        }
    }

    fun fontFamilyFor(option: AppFontOption): FontFamily = when (option) {
        AppFontOption.GOOGLE_SANS_FLEX -> GsRegular
        AppFontOption.SYSTEM_DEFAULT -> FontFamily.Default
        AppFontOption.SERIF -> FontFamily.Serif
        AppFontOption.MONOSPACE -> JetBrainsMonoFamily
    }

    private fun familyOr(defaultFamily: FontFamily): FontFamily =
        if (activeAppFont == AppFontOption.GOOGLE_SANS_FLEX) defaultFamily else fontFamilyFor(activeAppFont)

    val DisplayFont: FontFamily get() = familyOr(GsBoldDisplay)
    val BodyFont: FontFamily get() = familyOr(GsRegular)
    val MediumFont: FontFamily get() = familyOr(GsMedium)
    val SemiBoldFont: FontFamily get() = familyOr(GsSemiBold)

    val ScreenTitle: TextStyle
        get() = TextStyle(
            fontFamily = familyOr(GsBoldDisplay),
            fontWeight = FontWeight.Bold,
            fontSize = 32.sp,
            lineHeight = 38.sp,
            letterSpacing = (-0.6).sp,
        )

    val SectionTitle: TextStyle
        get() = TextStyle(
            fontFamily = familyOr(GsBold),
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = (-0.2).sp,
        )

    val PlayerTitle: TextStyle
        get() = TextStyle(
            fontFamily = familyOr(GsBold),
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            lineHeight = 27.sp,
            letterSpacing = (-0.25).sp,
        )

    val PlayerSubtitle: TextStyle
        get() = TextStyle(
            fontFamily = familyOr(GsMedium),
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            lineHeight = 20.sp,
        )

    val SectionHeader: TextStyle
        get() = TextStyle(
            fontFamily = familyOr(GsSemiBold),
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.7.sp,
        )

    val RowTitle: TextStyle
        get() = TextStyle(
            fontFamily = familyOr(GsSemiBold),
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 20.sp,
        )

    val RowSubtitle: TextStyle
        get() = TextStyle(
            fontFamily = familyOr(GsRegular),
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

    val MonoBadge: TextStyle
        get() = TextStyle(
            fontFamily = familyOr(GsMedium),
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontFeatureSettings = "tnum",
        )

    val PlayerTimer: TextStyle
        get() = TextStyle(
            fontFamily = familyOr(GsMedium),
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFeatureSettings = "tnum",
        )

    val PlayerSpec: TextStyle
        get() = TextStyle(
            fontFamily = familyOr(GsMedium),
            fontWeight = FontWeight.Medium,
            fontSize = 11.5.sp,
            lineHeight = 14.sp,
            fontFeatureSettings = "tnum",
        )

    val DockLabel: TextStyle
        get() = TextStyle(
            fontFamily = familyOr(GsSemiBold),
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            lineHeight = 13.sp,
        )

    fun toMaterialTypography(appFont: AppFontOption = activeAppFont): Typography {
        applyAppFont(appFont)
        val fam = fontFamilyFor(appFont)
        val bodyFam = if (appFont == AppFontOption.GOOGLE_SANS_FLEX) GsRegular else fam
        return Typography(
            displaySmall = ScreenTitle,
            headlineMedium = ScreenTitle,
            headlineSmall = PlayerTitle,
            titleLarge = PlayerTitle,
            titleMedium = RowTitle,
            titleSmall = SectionHeader,
            bodyLarge = RowTitle.copy(fontFamily = bodyFam, fontWeight = FontWeight.Normal),
            bodyMedium = RowSubtitle,
            bodySmall = RowSubtitle.copy(fontSize = 12.sp, lineHeight = 16.sp),
            labelLarge = RowTitle.copy(fontSize = 14.sp),
            labelMedium = SectionHeader,
            labelSmall = DockLabel,
        )
    }
}
