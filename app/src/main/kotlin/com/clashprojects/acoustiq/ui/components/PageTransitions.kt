package com.clashprojects.acoustiq.ui.components

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset

internal const val PAGE_SLIDE_MS = 280
internal const val PAGE_FADE_OUT_MS = 110

/** Shared page-to-page glide used across tabs, detail views, Settings pages, and network folders. */
internal fun acoustiQPageTransition(forward: Boolean): ContentTransform {
    val direction = if (forward) 1 else -1
    val slide = tween<IntOffset>(PAGE_SLIDE_MS, easing = FastOutSlowInEasing)
    return (
        fadeIn(tween(PAGE_SLIDE_MS, delayMillis = PAGE_FADE_OUT_MS / 2)) +
            slideInHorizontally(slide) { width -> direction * width / 10 }
        ) togetherWith (
        fadeOut(tween(PAGE_FADE_OUT_MS)) +
            slideOutHorizontally(slide) { width -> -direction * width / 16 }
        )
}
