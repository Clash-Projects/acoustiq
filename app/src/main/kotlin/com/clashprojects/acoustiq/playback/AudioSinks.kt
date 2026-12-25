package com.clashprojects.acoustiq.playback

import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import com.clashprojects.acoustiq.InternalDirectStream
import com.clashprojects.acoustiq.Resampler
import com.clashprojects.acoustiq.UsbDirectOutput
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The single open hardware output of a playback session, and everything written to it.
 * Only the audio thread touches it, except for the outputs' own thread-safe pause and start calls.
 */
internal class AudioSinks {
    var usb: UsbDirectOutput? = null
        private set
    var direct: InternalDirectStream? = null
        private set
    var track: AudioTrack? = null
        private set

    private var resampler: Resampler? = null
    private var sourceRateHz = 0
    private var sourceBitDepth = 0
    private var sourceChannels = 0
    private var outputRateHz = 0
    private var openedAtMs = 0L

    /** How many times in a row the output died soon after it was opened. */
    var quickFailures = 0
        private set

    private var resampled = FloatArray(0)
    private var scratch: ByteBuffer = ByteBuffer.allocateDirect(0)
    private var trackFramesWritten = 0L
    private var trackHeadBase = 0L

    val isOpen: Boolean get() = usb != null || direct != null || track != null

    /** The float path is needed anyway, so decoding once up front saves a second pass. */
    val needsFloats: Boolean get() = track != null || resampler != null

    fun matches(source: PcmSource): Boolean = isOpen &&
        sourceRateHz == source.sampleRateHz &&
        sourceBitDepth == source.bitDepth &&
        sourceChannels == source.channels

    fun attachUsb(output: UsbDirectOutput, source: PcmSource) {
        attached(source, source.sampleRateHz)
        usb = output
    }

    fun attachDirect(output: InternalDirectStream, source: PcmSource, outputRateHz: Int) {
        attached(source, outputRateHz)
        direct = output
        if (outputRateHz != source.sampleRateHz) {
            resampler = Resampler(source.sampleRateHz, outputRateHz, source.channels)
        }
    }

    fun attachTrack(output: AudioTrack, source: PcmSource) {
        attached(source, source.sampleRateHz)
        track = output
        trackFramesWritten = 0L
        trackHeadBase = 0L
    }

    private fun attached(source: PcmSource, outputRate: Int) {
        sourceRateHz = source.sampleRateHz
        sourceBitDepth = source.bitDepth
        sourceChannels = source.channels
        outputRateHz = outputRate
        openedAtMs = SystemClock.elapsedRealtime()
    }

    fun noteFailure() {
        val livedMs = SystemClock.elapsedRealtime() - openedAtMs
        quickFailures = if (livedMs < HEALTHY_RUN_MS) quickFailures + 1 else 1
    }

    fun isAlive(): Boolean =
        usb?.isAlive() ?: direct?.isAlive ?: (track != null)

    fun pause() {
        usb?.setPaused(true)
        direct?.pause()
        runCatching { track?.pause() }
    }

    fun resume() {
        usb?.setPaused(false)
        direct?.start()
        runCatching { track?.play() }
    }

    /** Drops everything queued but not yet heard. */
    fun flush() {
        usb?.flush()
        direct?.flush()
        track?.let { out ->
            // AudioTrack ignores flush while it is playing.
            val playing = out.playState != AudioTrack.PLAYSTATE_PAUSED
            runCatching {
                out.pause()
                out.flush()
                trackFramesWritten = 0L
                trackHeadBase = headFrames(out)
                if (playing) out.play()
            }
        }
        resampler?.reset()
    }

    /** Audio already accepted but not heard yet. Subtracted from the decoder position for the seekbar. */
    fun bufferedMs(): Long {
        usb?.let { return it.bufferedMs() }
        direct?.let { return framesToMs(it.bufferedFrames()) }
        val out = track ?: return 0L
        val waiting = trackFramesWritten - (headFrames(out) - trackHeadBase)
        return framesToMs(waiting.coerceIn(0L, out.bufferSizeInFrames.toLong()))
    }

    /**
     * Blocks until the output has taken the whole block. Pass [raw] only while the samples are
     * untouched, so bit-exact outputs get the original bytes. Returns false when the output died.
     */
    fun write(
        raw: ByteBuffer?,
        encoding: Int,
        byteSize: Int,
        floats: FloatArray?,
        keepGoing: () -> Boolean,
    ): Boolean {
        usb?.let { return it.writePcm(raw, encoding, byteSize, floats, keepGoing) }
        direct?.let { return writeDirect(it, raw, encoding, byteSize, floats, keepGoing) }
        val out = track ?: return false
        return writeTrack(out, floats ?: decodePcmToFloats(raw!!, encoding, byteSize), keepGoing)
    }

    private fun writeDirect(
        out: InternalDirectStream,
        raw: ByteBuffer?,
        encoding: Int,
        byteSize: Int,
        floats: FloatArray?,
        keepGoing: () -> Boolean,
    ): Boolean {
        val converter = resampler
        val input: ByteBuffer
        val inputEncoding: Int
        if (raw != null && converter == null) {
            input = if (raw.isDirect) raw else scratchOf(byteSize).put(raw).apply { flip() }
            inputEncoding = when (encoding) {
                AudioFormat.ENCODING_PCM_FLOAT -> InternalDirectStream.ENC_FLOAT
                AudioFormat.ENCODING_PCM_32BIT -> InternalDirectStream.ENC_I32
                AudioFormat.ENCODING_PCM_24BIT_PACKED -> InternalDirectStream.ENC_I24
                else -> InternalDirectStream.ENC_I16
            }
        } else {
            var samples = floats ?: decodePcmToFloats(raw!!, encoding, byteSize)
            var count = samples.size
            if (converter != null) {
                val maxOut = converter.maxOutFrames(count / sourceChannels) * sourceChannels
                if (resampled.size < maxOut) resampled = FloatArray(maxOut)
                count = converter.process(samples, count, resampled)
                samples = resampled
            }
            input = scratchOf(count * 4)
            input.asFloatBuffer().put(samples, 0, count)
            input.limit(count * 4)
            inputEncoding = InternalDirectStream.ENC_FLOAT
        }
        while (input.hasRemaining()) {
            if (!keepGoing()) return true
            if (out.write(input, inputEncoding, sourceChannels) <= 0) {
                if (!out.isAlive) return false
                Thread.sleep(2)
            }
        }
        return true
    }

    private fun writeTrack(out: AudioTrack, samples: FloatArray, keepGoing: () -> Boolean): Boolean {
        var offset = 0
        while (offset < samples.size) {
            if (!keepGoing()) return true
            val written = out.write(samples, offset, samples.size - offset, AudioTrack.WRITE_BLOCKING)
            if (written < 0) return false
            // A paused track takes a short write and then nothing until it plays again.
            if (written == 0) Thread.sleep(5)
            offset += written
            trackFramesWritten += written / sourceChannels.coerceAtLeast(1)
        }
        return true
    }

    /** Lets the queued tail play out, so the last second of a track is not cut off by closing. */
    fun drain(keepGoing: () -> Boolean, isPaused: () -> Boolean, onTick: () -> Unit) {
        if (!isOpen) return
        var budgetMs = bufferedMs() + DRAIN_SLACK_MS
        runCatching { track?.stop() }
        while (budgetMs > 0L && keepGoing() && isAlive()) {
            if (track == null && bufferedMs() <= 0L) break
            Thread.sleep(DRAIN_POLL_MS)
            onTick()
            if (!isPaused()) budgetMs -= DRAIN_POLL_MS
        }
        if (keepGoing()) Thread.sleep(DEVICE_TAIL_MS)
    }

    fun closeAll() {
        runCatching { usb?.close() }
        runCatching { direct?.close() }
        runCatching { track?.release() }
        usb = null
        direct = null
        track = null
        resampler = null
    }

    private fun scratchOf(bytes: Int): ByteBuffer {
        if (scratch.capacity() < bytes) {
            scratch = ByteBuffer.allocateDirect(bytes).order(ByteOrder.LITTLE_ENDIAN)
        }
        scratch.clear()
        return scratch
    }

    private fun framesToMs(frames: Long): Long = frames * 1000L / outputRateHz.coerceAtLeast(1)

    private fun headFrames(out: AudioTrack): Long = out.playbackHeadPosition.toLong() and 0xFFFFFFFFL

    companion object {
        private const val HEALTHY_RUN_MS = 3_000L
        private const val DRAIN_SLACK_MS = 250L
        private const val DRAIN_POLL_MS = 10L
        private const val DEVICE_TAIL_MS = 60L

        fun channelMaskFor(channels: Int): Int = when (channels) {
            1 -> AudioFormat.CHANNEL_OUT_MONO
            3 -> AudioFormat.CHANNEL_OUT_STEREO or AudioFormat.CHANNEL_OUT_FRONT_CENTER
            4 -> AudioFormat.CHANNEL_OUT_QUAD
            5 -> AudioFormat.CHANNEL_OUT_QUAD or AudioFormat.CHANNEL_OUT_FRONT_CENTER
            6 -> AudioFormat.CHANNEL_OUT_5POINT1
            7 -> AudioFormat.CHANNEL_OUT_5POINT1 or AudioFormat.CHANNEL_OUT_BACK_CENTER
            8 -> AudioFormat.CHANNEL_OUT_7POINT1_SURROUND
            else -> AudioFormat.CHANNEL_OUT_STEREO
        }
    }
}
