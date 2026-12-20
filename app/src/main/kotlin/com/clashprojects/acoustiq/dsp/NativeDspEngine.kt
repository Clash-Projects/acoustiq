package com.clashprojects.acoustiq.dsp

import com.clashprojects.acoustiq.InternalDirectStream

/**
 * Thin JNI wrapper around DspChain.cpp (hosted in libacoustiq_audio.so).
 * Safe to instantiate in JVM unit tests where native libraries are absent.
 */
class NativeDspEngine : AutoCloseable {

    private var handle: Long = if (NATIVE_AVAILABLE) runCatching { nativeCreate() }.getOrDefault(0L) else 0L

    val isAvailable: Boolean get() = handle != 0L

    fun configure(sampleRateHz: Double, channels: Int) {
        if (handle != 0L) runCatching { nativeConfigure(handle, sampleRateHz, channels) }
    }

    fun reset() {
        if (handle != 0L) runCatching { nativeReset(handle) }
    }

    fun setBitPerfectBypass(bypass: Boolean) {
        if (handle != 0L) runCatching { nativeSetBitPerfectBypass(handle, bypass) }
    }

    fun setExtraGainDb(gainDb: Float) {
        if (handle != 0L) runCatching { nativeSetExtraGainDb(handle, gainDb) }
    }

    fun applyConfig(config: DspConfig) {
        if (handle == 0L) return
        val bands = config.bands.take(DspConfig.MAX_EQ_BANDS)
        val types = IntArray(bands.size) { bands[it].type.nativeId }
        val freqs = FloatArray(bands.size) { bands[it].freqHz }
        val gains = FloatArray(bands.size) { bands[it].gainDb }
        val qs = FloatArray(bands.size) { bands[it].q }
        val enabled = BooleanArray(bands.size) { bands[it].enabled }

        runCatching {
            nativeSetEq(
                handle,
                config.eqEnabled,
                config.manualPreampDb,
                config.autoPreamp,
                types,
                freqs,
                gains,
                qs,
                enabled,
            )
            nativeSetCrossfeed(handle, config.crossfeed.nativeId)
            nativeSetLimiter(handle, config.limiterEnabled, config.limiterCeilingDbfs)
            nativeSetDither(handle, config.dither.nativeId)
        }
    }

    fun isEngaged(): Boolean =
        handle != 0L && runCatching { nativeIsEngaged(handle) }.getOrDefault(false)

    fun effectivePreampDb(): Float =
        if (handle == 0L) 0f else runCatching { nativeEffectivePreampDb(handle) }.getOrDefault(0f)

    fun processFloat(samples: FloatArray, frameCount: Int, channelCount: Int): Boolean =
        handle != 0L && runCatching {
            nativeProcessFloat(handle, samples, frameCount, channelCount)
        }.getOrDefault(false)

    /** Uses [InternalDirectStream] encoding constants (ENC_I16, ENC_I24, ENC_I32, ENC_FLOAT). */
    fun processPcm(pcmBytes: ByteArray, byteCount: Int, encoding: Int): Boolean =
        handle != 0L && runCatching {
            nativeProcessPcm(handle, pcmBytes, byteCount, encoding)
        }.getOrDefault(false)

    fun computeResponseDb(sampleRateHz: Double, freqsHz: FloatArray): FloatArray {
        val out = FloatArray(freqsHz.size)
        if (handle == 0L || freqsHz.isEmpty()) return out
        runCatching { nativeComputeResponseDb(handle, sampleRateHz, freqsHz, out) }
        return out
    }

    override fun close() {
        val h = handle
        handle = 0L
        if (h != 0L) runCatching { nativeDestroy(h) }
    }

    companion object {
        const val PCM_I16 = InternalDirectStream.ENC_I16
        const val PCM_I24 = InternalDirectStream.ENC_I24
        const val PCM_I32 = InternalDirectStream.ENC_I32
        const val PCM_FLOAT = InternalDirectStream.ENC_FLOAT

        private val NATIVE_AVAILABLE: Boolean = runCatching {
            System.loadLibrary("acoustiq_audio")
            true
        }.getOrDefault(false)

        val nativeLoaded: Boolean get() = NATIVE_AVAILABLE

        @JvmStatic private external fun nativeCreate(): Long
        @JvmStatic private external fun nativeDestroy(handle: Long)
        @JvmStatic private external fun nativeConfigure(handle: Long, sampleRateHz: Double, channels: Int)
        @JvmStatic private external fun nativeReset(handle: Long)
        @JvmStatic private external fun nativeSetBitPerfectBypass(handle: Long, bypass: Boolean)
        @JvmStatic private external fun nativeSetExtraGainDb(handle: Long, gainDb: Float)
        @JvmStatic private external fun nativeSetEq(
            handle: Long,
            enabled: Boolean,
            manualPreampDb: Float,
            autoPreamp: Boolean,
            types: IntArray,
            freqs: FloatArray,
            gains: FloatArray,
            qs: FloatArray,
            enabledFlags: BooleanArray,
        )
        @JvmStatic private external fun nativeSetCrossfeed(handle: Long, modeOrdinal: Int)
        @JvmStatic private external fun nativeSetLimiter(handle: Long, enabled: Boolean, ceilingDbfs: Float)
        @JvmStatic private external fun nativeSetDither(handle: Long, modeOrdinal: Int)
        @JvmStatic private external fun nativeIsEngaged(handle: Long): Boolean
        @JvmStatic private external fun nativeEffectivePreampDb(handle: Long): Float
        @JvmStatic private external fun nativeProcessFloat(
            handle: Long,
            samples: FloatArray,
            frameCount: Int,
            channelCount: Int,
        ): Boolean
        @JvmStatic private external fun nativeProcessPcm(
            handle: Long,
            pcmBytes: ByteArray,
            byteCount: Int,
            encoding: Int,
        ): Boolean
        @JvmStatic private external fun nativeComputeResponseDb(
            handle: Long,
            sampleRateHz: Double,
            freqsHz: FloatArray,
            outDb: FloatArray,
        ): Boolean
    }
}
