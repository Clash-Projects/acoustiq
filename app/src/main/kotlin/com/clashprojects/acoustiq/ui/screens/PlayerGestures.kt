package com.clashprojects.acoustiq.ui.screens

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.MutableFloatState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.util.fastFirstOrNull
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.lyrics.LyricsDocument
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Sideways drag on the cover: past the threshold it skips to the next or previous track. */
internal fun Modifier.artworkTrackSwipe(
    enabled: () -> Boolean,
    swipeThresholdPx: Float,
    dragX: Animatable<Float, *>,
    dragXRaw: MutableFloatState,
    isSwipingX: () -> Boolean,
    setSwipingX: (Boolean) -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
): Modifier = this
    .pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
            if (!enabled()) return@awaitEachGesture
            var lockedHorizontal = false
            var cancelled = false
            var lastPos = down.position

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.fastFirstOrNull { it.id == down.id }
                if (change == null) {
                    cancelled = true
                    break
                }
                if (change.changedToUpIgnoreConsumed()) {
                    if (lockedHorizontal) change.consume()
                    break
                }
                if (!change.pressed) {
                    cancelled = true
                    break
                }
                if (!lockedHorizontal) {
                    if (change.isConsumed || !enabled()) return@awaitEachGesture
                    val moved = change.position - down.position
                    if (moved.getDistance() < viewConfiguration.touchSlop) {
                        lastPos = change.position
                        continue
                    }
                    if (abs(moved.x) > abs(moved.y) * 1.15f) {
                        lockedHorizontal = true
                        dragXRaw.floatValue = dragX.value
                        setSwipingX(true)
                        change.consume()
                    } else {
                        return@awaitEachGesture
                    }
                } else {
                    change.consume()
                    dragXRaw.floatValue += change.position.x - lastPos.x
                }
                lastPos = change.position
            }

            if (!lockedHorizontal) return@awaitEachGesture
            val finalX = dragXRaw.floatValue
            setSwipingX(false)
            scope.launch {
                if (!cancelled) {
                    if (finalX < -swipeThresholdPx) {
                        onSkipNext()
                    } else if (finalX > swipeThresholdPx) {
                        onSkipPrevious()
                    }
                }
                dragX.snapTo(finalX)
                dragX.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 420f))
            }
        }
    }
    .graphicsLayer {
        val x = if (isSwipingX()) dragXRaw.floatValue else dragX.value
        translationX = x * 0.45f
        rotationZ = (x / 140f).coerceIn(-3.5f, 3.5f)
    }


/** Writes the lyrics as an .lrc file to Downloads. Returns the file name, or null when that failed. */
internal fun exportLyricsToDownloads(
    context: Context,
    track: AudioTrack,
    doc: LyricsDocument,
): String? {
    val content = when (doc) {
        is LyricsDocument.Empty -> return null
        is LyricsDocument.Unsynced -> doc.lines.joinToString("\n")
        is LyricsDocument.Synced -> doc.lines.joinToString("\n") { line ->
            val totalMs = line.startMs.coerceAtLeast(0L)
            val mm = totalMs / 60_000L
            val ss = (totalMs % 60_000L) / 1000L
            val cs = (totalMs % 1000L) / 10L
            String.format(Locale.US, "[%02d:%02d.%02d]%s", mm, ss, cs, line.text)
        }
    }.ifBlank { return null }

    val base = "${track.artist} - ${track.title}"
        .replace(Regex("[^A-Za-z0-9._ -]"), "_")
        .take(64)
        .trim()
        .ifEmpty { "lyrics" }
    val fileName = "$base.lrc"

    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return null
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
            }
            fileName
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            dir.mkdirs()
            File(dir, fileName).writeText(content, Charsets.UTF_8)
            fileName
        }
    }.getOrNull()
}
