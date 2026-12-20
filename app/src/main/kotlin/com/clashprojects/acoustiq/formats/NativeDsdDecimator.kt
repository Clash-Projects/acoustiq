package com.clashprojects.acoustiq.formats

/**
 * Thin JNI wrapper around DsdDecimator.cpp (hosted in libacoustiq_audio.so).
 * Safe to instantiate in JVM unit tests where native libraries are absent.
 */
class NativeDsdDecimator : AutoCloseable {

    private var handle: Long = if (NATIVE_AVAILABLE) runCatching { nativeCreate() }.getOrDefault(0L) else 0L

    val isAvailable: Boolean get() = handle != 0L

    fun configure(
        dsdRateHz: Int,
        targetPcmRateHz: Int,
        channels: Int,
        lsbFirst: Boolean,
        gainDb: Float = -6.0f,
    ): Boolean = handle != 0L && runCatching {
        nativeConfigure(handle, dsdRateHz, targetPcmRateHz, channels, lsbFirst, gainDb)
    }.getOrDefault(false)

    fun reset() {
        if (handle != 0L) runCatching { nativeReset(handle) }
    }

    fun processPlanar(
        leftBytes: ByteArray,
        rightBytes: ByteArray?,
        inputBytesPerChannel: Int,
        outFloat: FloatArray,
        maxOutFrames: Int,
    ): Int = if (handle == 0L) {
        0
    } else {
        runCatching {
            nativeProcessPlanar(handle, leftBytes, rightBytes, inputBytesPerChannel, outFloat, maxOutFrames)
        }.getOrDefault(0)
    }

    override fun close() {
        val h = handle
        handle = 0L
        if (h != 0L) runCatching { nativeDestroy(h) }
    }

    companion object {
        private val NATIVE_AVAILABLE: Boolean = runCatching {
            System.loadLibrary("acoustiq_audio")
            true
        }.getOrDefault(false)

        val nativeLoaded: Boolean get() = NATIVE_AVAILABLE

        fun chooseTargetPcmRate(dsdRateHz: Int, dacSupports176k: Boolean): Int {
            if (NATIVE_AVAILABLE) {
                return runCatching { nativeChooseTargetRate(dsdRateHz, dacSupports176k) }
                    .getOrDefault(fallbackTargetRate(dsdRateHz, dacSupports176k))
            }
            return fallbackTargetRate(dsdRateHz, dacSupports176k)
        }

        private fun fallbackTargetRate(dsdRateHz: Int, dacSupports176k: Boolean): Int {
            if (dsdRateHz <= 0) return 88200
            val isBase48 = (dsdRateHz % 48000) == 0 && (dsdRateHz % 44100) != 0
            return if (isBase48) {
                if (dacSupports176k) 192000 else 96000
            } else {
                if (dacSupports176k) 176400 else 88200
            }
        }

        @JvmStatic private external fun nativeCreate(): Long
        @JvmStatic private external fun nativeDestroy(handle: Long)
        @JvmStatic private external fun nativeConfigure(
            handle: Long,
            dsdRateHz: Int,
            targetPcmRateHz: Int,
            channels: Int,
            lsbFirst: Boolean,
            gainDb: Float,
        ): Boolean
        @JvmStatic private external fun nativeReset(handle: Long)
        @JvmStatic private external fun nativeProcessPlanar(
            handle: Long,
            leftBytes: ByteArray,
            rightBytes: ByteArray?,
            inputBytesPerChannel: Int,
            outFloat: FloatArray,
            maxOutFrames: Int,
        ): Int
        @JvmStatic private external fun nativeChooseTargetRate(dsdRateHz: Int, dacSupports176k: Boolean): Int
    }
}
