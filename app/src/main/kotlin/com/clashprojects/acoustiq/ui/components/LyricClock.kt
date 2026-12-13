package com.clashprojects.acoustiq.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.clashprojects.acoustiq.NativeAudioEngine
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

/**
 * Snapshot of player transport state dated by [sampledAtNanos] so the 60fps lyric
 * clock can interpolate smoothly between 180ms engine emissions without recomposing.
 */
internal data class LyricClockReading(
    val positionMs: Long,
    val sampledAtNanos: Long,
    val discontinuity: Long,
    val isPlaying: Boolean,
)

/**
 * Pure-Kotlin rate-steered lyric clock.
 *
 * - Runs on display vsync (`withFrameNanos`) while playing, advancing smoothly between
 *   engine snapshots.
 * - Slews smoothly (`0.88x..1.12x`) toward `reading.positionMs + sampleAge` without ever
 *   reversing on minor audio-buffer jitter.
 * - Snaps immediately when [LyricClockReading.discontinuity] changes (seek, offset edit,
 *   or track switch) or when drift exceeds [HARD_SNAP_DRIFT_MS].
 */
internal class LyricClock(initialPositionMs: Long = 0L) {

    var displayedMs: Double = initialPositionMs.coerceAtLeast(0L).toDouble()
        private set

    private var lastDiscontinuity: Long = Long.MIN_VALUE
    private var lastFrameAtMs: Double = Double.NaN

    fun restart() {
        lastFrameAtMs = Double.NaN
    }

    fun observe(reading: LyricClockReading, nowNanos: Long): Long? {
        val clampedPos = reading.positionMs.coerceAtLeast(0L).toDouble()
        if (reading.discontinuity != lastDiscontinuity) {
            lastDiscontinuity = reading.discontinuity
            displayedMs = clampedPos
            lastFrameAtMs = Double.NaN
            return displayedMs.toLong()
        }
        if (!reading.isPlaying) {
            lastFrameAtMs = Double.NaN
            if (displayedMs != clampedPos) {
                displayedMs = clampedPos
                return displayedMs.toLong()
            }
        } else if (abs(clampedPos - displayedMs) > HARD_SNAP_DRIFT_MS) {
            val sampleAgeMs = sampleAgeMs(reading.sampledAtNanos, nowNanos)
            displayedMs = (clampedPos + sampleAgeMs).coerceAtLeast(0.0)
            return displayedMs.toLong()
        }
        return null
    }

    fun frame(nowNanos: Long, reading: LyricClockReading): Long {
        val clampedPos = reading.positionMs.coerceAtLeast(0L).toDouble()
        if (reading.discontinuity != lastDiscontinuity) {
            lastDiscontinuity = reading.discontinuity
            displayedMs = clampedPos
            lastFrameAtMs = nowNanos / 1_000_000.0
            return displayedMs.toLong()
        }
        if (!reading.isPlaying) {
            lastFrameAtMs = Double.NaN
            displayedMs = clampedPos
            return displayedMs.toLong()
        }

        val nowMs = nowNanos / 1_000_000.0
        val targetMs = clampedPos + sampleAgeMs(reading.sampledAtNanos, nowNanos)
        val dtMs = if (lastFrameAtMs.isNaN()) 0.0 else (nowMs - lastFrameAtMs).coerceIn(0.0, MAX_FRAME_DT_MS)
        lastFrameAtMs = nowMs

        val err = targetMs - displayedMs
        if (abs(err) > HARD_SNAP_DRIFT_MS) {
            displayedMs = targetMs
        } else {
            val slewRate = (1.0 + (err / SLEW_HORIZON_MS) * MAX_SLEW_DELTA).coerceIn(1.0 - MAX_SLEW_DELTA, 1.0 + MAX_SLEW_DELTA)
            val next = displayedMs + dtMs * slewRate
            displayedMs = maxOf(displayedMs, next)
        }
        return displayedMs.toLong()
    }

    private fun sampleAgeMs(sampledAtNanos: Long, nowNanos: Long): Double {
        if (sampledAtNanos <= 0L || nowNanos <= sampledAtNanos) return 0.0
        return ((nowNanos - sampledAtNanos) / 1_000_000.0).coerceIn(0.0, MAX_SAMPLE_AGE_MS)
    }

    private companion object {
        const val HARD_SNAP_DRIFT_MS = 450.0
        const val MAX_SAMPLE_AGE_MS = 380.0
        const val MAX_FRAME_DT_MS = 100.0
        const val SLEW_HORIZON_MS = 180.0
        const val MAX_SLEW_DELTA = 0.12
    }
}

/**
 * Collects [snapshotFlow] + [pendingRestorePositionMs] into a frame-clocked [MutableLongState]
 * that is read ONLY inside draw/layout/`derivedStateOf` lambdas — never during parent composition.
 */
@Composable
internal fun rememberLyricClock(
    trackKey: Any,
    snapshotFlow: StateFlow<NativeAudioEngine.PlaybackSnapshot>,
    pendingRestorePositionMs: StateFlow<Long>,
    lyricsOffsetMs: Long,
    active: Boolean = true,
): MutableLongState {
    val lifecycleOwner = LocalLifecycleOwner.current
    val initialSnap = remember(trackKey) { snapshotFlow.value }
    val initialPos = remember(trackKey) {
        if (initialSnap.isPlaying || initialSnap.isPaused) initialSnap.positionMs else pendingRestorePositionMs.value
    }

    val latestReading = remember(trackKey) {
        mutableStateOf(
            LyricClockReading(
                positionMs = (initialPos + lyricsOffsetMs).coerceAtLeast(0L),
                sampledAtNanos = initialSnap.sampledAtNanos,
                discontinuity = packDiscontinuity(initialSnap.seekGeneration, lyricsOffsetMs),
                isPlaying = initialSnap.isPlaying,
            ),
        )
    }
    val clock = remember(trackKey) {
        mutableLongStateOf((initialPos + lyricsOffsetMs).coerceAtLeast(0L))
    }
    val engine = remember(trackKey) { LyricClock(clock.longValue) }
    val offsetState by rememberUpdatedState(lyricsOffsetMs)
    val isPlayingState = remember(trackKey) { mutableStateOf(initialSnap.isPlaying) }

    LaunchedEffect(snapshotFlow, pendingRestorePositionMs, lifecycleOwner, trackKey) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            snapshotFlow.collect { snap ->
                val rawPos = if (snap.isPlaying || snap.isPaused) snap.positionMs else pendingRestorePositionMs.value
                val offset = offsetState
                isPlayingState.value = snap.isPlaying
                latestReading.value = LyricClockReading(
                    positionMs = (rawPos + offset).coerceAtLeast(0L),
                    sampledAtNanos = snap.sampledAtNanos,
                    discontinuity = packDiscontinuity(snap.seekGeneration, offset),
                    isPlaying = snap.isPlaying,
                )
            }
        }
    }

    // Also update immediately when lyricsOffsetMs or pendingRestore changes while stopped.
    LaunchedEffect(lyricsOffsetMs, trackKey, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            pendingRestorePositionMs.collect { restoreMs ->
                val snap = snapshotFlow.value
                val rawPos = if (snap.isPlaying || snap.isPaused) snap.positionMs else restoreMs
                latestReading.value = LyricClockReading(
                    positionMs = (rawPos + lyricsOffsetMs).coerceAtLeast(0L),
                    sampledAtNanos = snap.sampledAtNanos,
                    discontinuity = packDiscontinuity(snap.seekGeneration, lyricsOffsetMs),
                    isPlaying = snap.isPlaying,
                )
            }
        }
    }

    LaunchedEffect(engine, trackKey) {
        snapshotFlow { latestReading.value }.collect { reading ->
            engine.observe(reading, System.nanoTime())?.let { updated ->
                clock.longValue = updated
            }
        }
    }

    LaunchedEffect(engine, trackKey, active, isPlayingState.value) {
        if (!active || !isPlayingState.value) return@LaunchedEffect
        engine.restart()
        while (true) {
            withFrameNanos { frameNanos ->
                val sysNanos = System.nanoTime()
                val nowNanos = if (abs(sysNanos - frameNanos) < SAME_CLOCK_NANOS) frameNanos else sysNanos
                clock.longValue = engine.frame(nowNanos, latestReading.value)
            }
        }
    }

    return clock
}

private fun packDiscontinuity(seekGeneration: Long, lyricsOffsetMs: Long): Long =
    (seekGeneration shl 32) xor (lyricsOffsetMs and 0xFFFF_FFFFL)

private const val SAME_CLOCK_NANOS = 250_000_000L
