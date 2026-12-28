package com.clashprojects.acoustiq.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration

enum class AcoustiQWidthClass(val albumGridColumns: Int) {
    COMPACT(albumGridColumns = 2),
    MEDIUM(albumGridColumns = 3),
    EXPANDED(albumGridColumns = 4),
    ;

    val isTabletOrWide: Boolean
        get() = this != COMPACT

    /** Distinct column choices with no duplicate Auto option. */
    fun albumGridChoices(): List<Int> =
        if (isTabletOrWide) listOf(3, 4, 5) else listOf(2, 3, 4)

    /** Resolves user column override (`0` = default) within safe per-device limits. */
    fun resolveAlbumGridColumns(preferred: Int): Int =
        if (preferred in albumGridChoices()) preferred else albumGridColumns

    companion object {
        fun fromWidthDp(widthDp: Int): AcoustiQWidthClass = when {
            widthDp < 600 -> COMPACT
            widthDp < 840 -> MEDIUM
            else -> EXPANDED
        }
    }
}

val LocalWindowWidthClass = staticCompositionLocalOf { AcoustiQWidthClass.COMPACT }
val LocalAlbumGridColumns = staticCompositionLocalOf { 0 }
val LocalOnSelectAlbumGridColumns = staticCompositionLocalOf<(Int) -> Unit> { {} }

@Composable
fun rememberWindowWidthClass(): AcoustiQWidthClass {
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    return AcoustiQWidthClass.fromWidthDp(screenWidthDp)
}
