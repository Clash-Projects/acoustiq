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

    companion object {
        fun fromWidthDp(widthDp: Int): AcoustiQWidthClass = when {
            widthDp < 600 -> COMPACT
            widthDp < 840 -> MEDIUM
            else -> EXPANDED
        }
    }
}

val LocalWindowWidthClass = staticCompositionLocalOf { AcoustiQWidthClass.COMPACT }

@Composable
fun rememberWindowWidthClass(): AcoustiQWidthClass {
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    return AcoustiQWidthClass.fromWidthDp(screenWidthDp)
}
