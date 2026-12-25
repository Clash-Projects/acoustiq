package com.clashprojects.acoustiq.playback

/**
 * Computes playback position from decoded PCM frame counts instead of trusting
 * `MediaCodec` presentation timestamps, which reset to 0 mid-track on some FLAC decoders.
 */
class PlaybackPositionTracker(
    private val sampleRateHz: Int,
    private val channelCount: Int,
) {
    private val safeRate = sampleRateHz.coerceAtLeast(1)
    private val safeChannels = channelCount.coerceAtLeast(1)

    private var basePositionMs: Long = 0L
    private var decodedFrames: Long = 0L

    fun reset(positionMs: Long) {
        basePositionMs = positionMs.coerceAtLeast(0L)
        decodedFrames = 0L
    }

    fun advance(byteSize: Int, bytesPerSample: Int): Long {
        val bytesPerFrame = bytesPerSample.coerceAtLeast(1) * safeChannels
        if (byteSize > 0) {
            decodedFrames += (byteSize / bytesPerFrame).toLong()
        }
        return currentPositionMs()
    }

    /** Decoded position minus what is still queued in the output, never before the last start or seek. */
    fun heardPositionMs(bufferedMs: Long): Long =
        (currentPositionMs() - bufferedMs).coerceAtLeast(basePositionMs)

    fun currentPositionMs(): Long =
        basePositionMs + (decodedFrames * 1000L) / safeRate.toLong()
}
