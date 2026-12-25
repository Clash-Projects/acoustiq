package com.clashprojects.acoustiq

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.media.AudioFormat
import android.media.AudioManager
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.clashprojects.acoustiq.playback.bytesPerSample
import com.clashprojects.acoustiq.playback.decodePcmToFloats
import com.decent.usbaudio.UsbAudioDevice
import com.decent.usbaudio.UsbAudioStream
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Exclusive USB DAC session around `decent-usb-audio-driver`.
 *
 * - Routes PCM to isochronous URBs bypassing AudioFlinger completely.
 * - Hooks `STREAM_MUSIC` volume keys -> probes `UacFeatureVolume` (`SET_CUR` + `GET_CUR` verified)
 *   for bit-identical hardware attenuation, or falls back cleanly to ramped `ExclusivePcmGain`.
 * - Protects ears on DAC re-attach via [attachMaxPinFallbackGain].
 * - Verifies hardware sample clock via `GET_CUR` (`clockMatched`).
 */
class UsbDirectOutput(context: Context) : AutoCloseable {
    private val appContext = context.applicationContext
    private val configLock = Any()
    private val stateLock = Any()
    private val pcmLock = Object()
    private val volumeLock = Object()

    private val usbAudio = UsbAudioDevice.getInstance(appContext)
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val volumePrefs = appContext.getSharedPreferences("acoustiq_exclusive_usb", Context.MODE_PRIVATE)

    private var stream: UsbAudioStream? = null
    private var featureVolume: UacFeatureVolume? = null
    private var resampler: Resampler? = null
    private var writer: Thread? = null
    private var volumeWorker: Thread? = null
    private var volumeReceiverRegistered = false
    private var pendingHwVolume = Float.NaN
    @Volatile private var volumeWorkerStop = false

    private val pcmQueue = ArrayDeque<QueuedPcm>()
    private val spareFloats = ArrayDeque<FloatArray>()
    private val spareBytes = ArrayDeque<ByteArray>()
    private var resampleScratch = FloatArray(0)

    @Volatile private var queuedFrames = 0
    @Volatile private var flushRequested = false
    @Volatile private var writerStop = false
    @Volatile private var paused = false
    @Volatile private var active = false

    @Volatile var clockMatched: Boolean = false
        private set
    @Volatile var hardwareVolume: Boolean = false
        private set
    @Volatile var configuredRateHz: Int = 0
        private set
    @Volatile var activeWireBits: Int = 0
        private set
    @Volatile var uacClassLabel: String = "UAC"
        private set
    @Volatile var endpointDescription: String = "USB DAC"
        private set
    @Volatile var isResampled: Boolean = false
        private set

    private var upmixMono = false
    @Volatile private var listeningGain = 1f
    @Volatile private var softwareGainValue = 1f
    @Volatile private var lastPcmGain = 1f
    @Volatile private var lastAppliedListening = Float.NaN
    @Volatile private var lastNonMaxListeningGain = Float.NaN
    @Volatile private var ignoreStreamMusicMax = false
    @Volatile private var cachedMaxVolume = -1
    @Volatile private var lastKnownStreamGain = 1f
    @Volatile private var lastStreamGainReadMs = 0L

    init {
        lastNonMaxListeningGain = volumePrefs.getFloat(KEY_LAST_NON_MAX_GAIN, Float.NaN)
    }

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action != VOLUME_CHANGED_ACTION) return
            val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, AudioManager.STREAM_MUSIC)
            if (streamType != AudioManager.STREAM_MUSIC) return
            val extraVol = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_VALUE", -1).takeIf { it >= 0 }
            syncListeningGain(extraVol)
        }
    }

    /** Handles mono and stereo; DAC streams here are always stereo, so mono is sent to both sides. */
    fun openAndStart(
        usbDevice: UsbDevice,
        sourceRateHz: Int,
        sourceBitDepth: Int,
        channels: Int,
        allowHardwareVolume: Boolean = true,
    ): Boolean {
        if (channels !in 1..WIRE_CHANNELS) return false
        synchronized(configLock) {
            closeInternal()

            val info = usbAudio.openDevice(usbDevice) ?: return false
            val hwRates = usbAudio.querySupportedSampleRates()

            var effectiveRate = sourceRateHz
            var autoResampled = false
            if (hwRates.isNotEmpty() && effectiveRate !in hwRates) {
                val fallback = pickPlayableHardwareRate(effectiveRate, hwRates)
                if (fallback != null && fallback != effectiveRate) {
                    Log.i(TAG, "DAC lacks ${effectiveRate}Hz (supports $hwRates); negotiating ${fallback}Hz")
                    effectiveRate = fallback
                    autoResampled = true
                }
            }

            // 16-bit sources ride a 24-bit alt when available so software gain has 8 extra bits of headroom.
            val requestBits = if (sourceBitDepth in 1..16) 24 else sourceBitDepth.coerceIn(16, 32)
            var (alt, wireBits) = usbAudio.findAltSetting(requestBits, effectiveRate)
            var rateSetOk = usbAudio.setSampleRate(effectiveRate)
            if (!usbAudio.setAltSetting(alt)) {
                val fallbackAlt = usbAudio.findAltSetting(24, effectiveRate)
                if (fallbackAlt.first != alt && usbAudio.setAltSetting(fallbackAlt.first)) {
                    alt = fallbackAlt.first
                    wireBits = fallbackAlt.second
                } else {
                    usbAudio.closeDevice()
                    return false
                }
            }

            var reported = usbAudio.readSampleRate()
            if (!rateSetOk || (reported > 0 && reported != effectiveRate)) {
                rateSetOk = usbAudio.setSampleRate(effectiveRate)
                reported = usbAudio.readSampleRate()
            }

            if (reported > 0 && reported != effectiveRate) {
                val candidates = (hwRates + reported).distinct()
                val candidateRate = pickPlayableHardwareRate(sourceRateHz, candidates) ?: reported
                val candidateSet = if (candidateRate != reported) usbAudio.setSampleRate(candidateRate) else true
                val afterFallback = usbAudio.readSampleRate().takeIf { it > 0 } ?: candidateRate
                effectiveRate = if (candidateSet && afterFallback == candidateRate) candidateRate else afterFallback
                autoResampled = effectiveRate != sourceRateHz
                val updatedAlt = usbAudio.findAltSetting(24, effectiveRate)
                if (updatedAlt.first != alt && usbAudio.setAltSetting(updatedAlt.first)) {
                    alt = updatedAlt.first
                    wireBits = updatedAlt.second
                }
                reported = usbAudio.readSampleRate()
            }

            val selected = (0 until usbDevice.interfaceCount)
                .map { usbDevice.getInterface(it) }
                .firstOrNull {
                    it.interfaceClass == UsbConstants.USB_CLASS_AUDIO &&
                        it.interfaceSubclass == 2 &&
                        it.id == info.interfaceId &&
                        it.alternateSetting == alt &&
                        it.endpointCount > 0
                }
            val selectedOut = selected?.let { iface ->
                (0 until iface.endpointCount).map { iface.getEndpoint(it) }
                    .firstOrNull {
                        it.type == UsbConstants.USB_ENDPOINT_XFER_ISOC &&
                            it.direction == UsbConstants.USB_DIR_OUT
                    }
            } ?: run {
                usbAudio.closeDevice()
                return false
            }
            val selectedFeedback = selected.let { iface ->
                (0 until iface.endpointCount).map { iface.getEndpoint(it) }
                    .firstOrNull {
                        it.type == UsbConstants.USB_ENDPOINT_XFER_ISOC &&
                            it.direction == UsbConstants.USB_DIR_IN
                    }
            }

            val maxPacket = isoPacketBytes(selectedOut.maxPacketSize)
            val dataInterval = selectedOut.interval.coerceAtLeast(1)
            val fbPacketSize = selectedFeedback?.maxPacketSize?.let { isoPacketBytes(it) } ?: info.feedbackPacketSize
            val fbInterval = selectedFeedback?.interval?.coerceAtLeast(1) ?: dataInterval
            val pollFeedback = selectedFeedback != null &&
                UsbAudioDevice.needsContinuousFeedback(usbDevice.vendorId, usbDevice.productId)

            if (pollFeedback) waitForClockValid()

            val created = UsbAudioStream(
                info.fd,
                info.interfaceId,
                selectedOut.address,
                selectedFeedback?.address ?: 0,
                effectiveRate,
                WIRE_CHANNELS,
                wireBits,
                maxPacket,
                dataInterval,
                fbPacketSize,
                fbInterval,
                pollFeedback,
            )
            if (!created.isReady || !created.start()) {
                created.release()
                usbAudio.closeDevice()
                return false
            }

            stream = created
            upmixMono = channels == 1
            configuredRateHz = effectiveRate
            activeWireBits = wireBits
            isResampled = autoResampled || effectiveRate != sourceRateHz
            resampler = if (isResampled) Resampler(sourceRateHz, effectiveRate, WIRE_CHANNELS) else null
            clockMatched = if (reported > 0) {
                reported == effectiveRate && !isResampled
            } else {
                rateSetOk && !isResampled
            }
            uacClassLabel = when (info.uacVersion) {
                200 -> "UAC 2.0"
                300 -> "UAC 3.0"
                100 -> "UAC 1.0"
                else -> "UAC"
            }

            val controlId = (0 until usbDevice.interfaceCount)
                .map { usbDevice.getInterface(it) }
                .firstOrNull {
                    it.interfaceClass == UsbConstants.USB_CLASS_AUDIO && it.interfaceSubclass == 1
                }?.id ?: 0
            if (allowHardwareVolume) {
                val fv = UacFeatureVolume(info.connection, controlId)
                featureVolume = fv
                hardwareVolume = fv.attach()
            } else {
                // Skip UAC Feature Unit SET_CUR/GET_CUR probing when hardware volume is disabled.
                featureVolume = null
                hardwareVolume = false
            }
            active = true
            paused = false

            synchronized(stateLock) {
                startVolumeWorkerLocked()
                ensureVolumeObserverLocked()
                listeningGain = listeningGainForDac()
                lastAppliedListening = Float.NaN
                applyVolumeLocked()
            }
            lastPcmGain = softwareGainValue

            val volMode = if (hardwareVolume) "HW Vol" else "SW Gain"
            endpointDescription = "${effectiveRate / 1000.0} kHz / ${wireBits}-bit • $volMode"
            Log.i(
                TAG,
                "Started decent USB: ${usbDevice.productName} rate=${effectiveRate}Hz " +
                    "wireBits=$wireBits reported=$reported clockMatched=$clockMatched hwVol=$hardwareVolume",
            )
            DebugLogBuffer.record(
                TAG,
                "open ${usbDevice.productName ?: "USB DAC"} rate=${effectiveRate}Hz wire=${wireBits}b " +
                    "reported=$reported clock=$clockMatched hwVol=$hardwareVolume resampled=$isResampled",
            )
            startWriterLocked(created)
            return true
        }
    }

    fun isAlive(): Boolean = active && stream?.isAlive == true

    fun setPaused(value: Boolean) {
        paused = value
        synchronized(pcmLock) { pcmLock.notifyAll() }
    }

    fun flush() {
        resampler?.reset()
        synchronized(pcmLock) {
            pcmQueue.clear()
            queuedFrames = 0
            flushRequested = true
            pcmLock.notifyAll()
        }
    }

    fun bufferedMs(): Long = queuedFrames * 1000L / configuredRateHz.coerceAtLeast(1)

    /**
     * Queues one block, waiting while the queue is full. [raw] keeps the original bytes for
     * bit-exact output; [floats] is used, and kept, when the samples were processed.
     * Returns false once the DAC has stopped taking audio.
     */
    fun writePcm(
        raw: ByteBuffer?,
        encoding: Int,
        byteSize: Int,
        floats: FloatArray?,
        keepGoing: () -> Boolean,
    ): Boolean {
        if (!isAlive()) return false
        val chunk = buildChunk(raw, encoding, byteSize, floats) ?: return true
        val maxQueuedFrames = configuredRateHz / 2
        synchronized(pcmLock) {
            while (queuedFrames > 0 && queuedFrames + chunk.frames > maxQueuedFrames && keepGoing()) {
                if (!isAlive()) return false
                try {
                    pcmLock.wait(10)
                } catch (_: InterruptedException) {
                    return true
                }
            }
            if (writerStop || !keepGoing()) return true
            pcmQueue.addLast(chunk)
            queuedFrames += chunk.frames
            pcmLock.notifyAll()
        }
        return true
    }

    private fun buildChunk(raw: ByteBuffer?, encoding: Int, byteSize: Int, floats: FloatArray?): QueuedPcm? {
        val r = resampler
        val rawEncoding = if (raw != null && r == null) toRawEncoding(encoding) else null
        if (raw != null && rawEncoding != null) {
            val spare = synchronized(pcmLock) { spareBytes.removeFirstOrNull() }
            var bytes = spare?.takeIf { it.size == byteSize && !upmixMono } ?: ByteArray(byteSize)
            raw.get(bytes, 0, byteSize)
            if (upmixMono) bytes = ExclusivePcmGain.monoToStereo(bytes, bytesPerSample(encoding))
            return QueuedPcm(null, bytes, rawEncoding, bytes.size / (bytesPerSample(encoding) * WIRE_CHANNELS))
        }
        var samples = floats ?: decodePcmToFloats(raw!!, encoding, byteSize)
        if (upmixMono) samples = FloatArray(samples.size * 2) { samples[it / 2] }
        if (r != null) {
            val maxOut = r.maxOutFrames(samples.size / WIRE_CHANNELS) * WIRE_CHANNELS
            if (resampleScratch.size < maxOut) resampleScratch = FloatArray(maxOut)
            val count = r.process(samples, samples.size, resampleScratch)
            if (count <= 0) return null
            samples = synchronized(pcmLock) { spareFloats.removeFirstOrNull() }
                ?.takeIf { it.size == count } ?: FloatArray(count)
            System.arraycopy(resampleScratch, 0, samples, 0, count)
        }
        return QueuedPcm(samples, null, 0, samples.size / WIRE_CHANNELS)
    }

    private fun startWriterLocked(target: UsbAudioStream) {
        stopWriterLocked()
        writerStop = false
        flushRequested = false
        val thread = Thread({ writeLoop(target) }, "AcoustiQUsbWriter")
        writer = thread
        thread.start()
    }

    /** Returns false when the writer is still inside a native call after the timeout. */
    private fun stopWriterLocked(): Boolean {
        writerStop = true
        synchronized(pcmLock) {
            pcmQueue.clear()
            queuedFrames = 0
            pcmLock.notifyAll()
        }
        val stopped = writer?.joinUninterruptibly(WRITER_JOIN_TIMEOUT_MS) ?: true
        writer = null
        return stopped
    }

    private fun writeLoop(target: UsbAudioStream) {
        runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO) }
        while (!writerStop) {
            val next = synchronized(pcmLock) {
                if (!writerStop && !flushRequested && (paused || pcmQueue.isEmpty())) {
                    try {
                        pcmLock.wait(20)
                    } catch (_: InterruptedException) {
                        return@synchronized null
                    }
                }
                if (writerStop) return@synchronized null
                if (flushRequested) {
                    flushRequested = false
                    return@synchronized FLUSH_MARKER
                }
                if (paused || pcmQueue.isEmpty()) return@synchronized IDLE_MARKER
                val chunk = pcmQueue.removeFirst()
                queuedFrames = (queuedFrames - chunk.frames).coerceAtLeast(0)
                pcmLock.notifyAll()
                chunk
            } ?: break

            if (next === FLUSH_MARKER) {
                runCatching { target.flush() }
                continue
            }
            if (next === IDLE_MARKER) {
                runCatching { target.pump() }
                continue
            }
            if (!target.isAlive) break

            writeScaled(target, next)

            synchronized(pcmLock) {
                next.floats?.let { if (spareFloats.size < MAX_SPARE_CHUNKS) spareFloats.addLast(it) }
                next.raw?.let { if (spareBytes.size < MAX_SPARE_CHUNKS) spareBytes.addLast(it) }
            }
        }
    }

    private fun writeScaled(target: UsbAudioStream, chunk: QueuedPcm) {
        val gain = if (!active) 1f else softwareGainValue
        val fromGain = lastPcmGain
        lastPcmGain = gain
        val rampFrames = (configuredRateHz / 100).coerceAtLeast(1)

        chunk.floats?.let { floats ->
            ExclusivePcmGain.applyRamped(floats, fromGain, gain, WIRE_CHANNELS, rampFrames)
            target.write(floats)
            return
        }

        val bytes = chunk.raw ?: return
        val attenuate = gain >= 0f && (gain < 1f - 1e-6f || fromGain < 1f - 1e-6f)
        if (attenuate && chunk.encoding == ExclusivePcmGain.RAW_PCM16 && activeWireBits > 16) {
            val scaled24 = ExclusivePcmGain.scalePcm16To24(bytes, fromGain, gain, WIRE_CHANNELS, rampFrames)
            target.writeRaw(scaled24, ExclusivePcmGain.RAW_PCM24)
            return
        }
        if (attenuate) {
            ExclusivePcmGain.scalePcmRamped(bytes, chunk.encoding, fromGain, gain, WIRE_CHANNELS, rampFrames)
        }
        target.writeRaw(bytes, chunk.encoding)
    }

    /**
     * Steps USB DAC listening gain (hardware Feature Unit or perceptual fallback) by one step
     * and syncs STREAM_MUSIC so Android's system volume bar matches hardware key presses.
     */
    fun stepListeningGain(direction: Int): Float? {
        if (!active || direction == 0) return null
        val manager = audioManager
        val maxSteps = if (manager != null) {
            if (cachedMaxVolume > 0) cachedMaxVolume else runCatching {
                manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            }.getOrDefault(25).also { if (it > 0) cachedMaxVolume = it }
        } else {
            25
        }.coerceAtLeast(1)
        val stepDelta = 1f / maxSteps.toFloat()
        val updated = synchronized(stateLock) {
            ignoreStreamMusicMax = false
            val nextGain = (listeningGain + direction * stepDelta).coerceIn(0f, 1f)
            listeningGain = nextGain
            applyVolumeLocked()
            rememberStreamGain(nextGain)
            nextGain
        }
        if (manager != null) {
            val targetStep = (updated * maxSteps).roundToInt().coerceIn(0, maxSteps)
            runCatching {
                manager.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, AudioManager.FLAG_SHOW_UI)
            }
        }
        return updated
    }

    fun syncListeningGain(explicitVol: Int? = null) {
        val streamGain = readStreamMusicGain(explicitVol) ?: return
        if (ignoreStreamMusicMax && streamGain >= ATTACH_MAX_PIN_GAIN) return
        if (streamGain < ATTACH_MAX_PIN_GAIN) ignoreStreamMusicMax = false
        if (active) rememberStreamGain(streamGain)
        if (lastAppliedListening.isFinite() && abs(streamGain - listeningGain) < 1e-4f) {
            listeningGain = streamGain
            return
        }
        synchronized(stateLock) {
            listeningGain = streamGain
            applyVolumeLocked()
        }
    }

    private fun startVolumeWorkerLocked() {
        stopVolumeWorkerLocked()
        volumeWorkerStop = false
        pendingHwVolume = Float.NaN
        val thread = Thread({ volumeWorkerLoop() }, "AcoustiQUsbVol")
        thread.isDaemon = true
        volumeWorker = thread
        thread.start()
    }

    private fun stopVolumeWorkerLocked() {
        volumeWorkerStop = true
        synchronized(volumeLock) {
            pendingHwVolume = Float.NaN
            volumeLock.notifyAll()
        }
        val worker = volumeWorker
        volumeWorker = null
        if (worker != null && worker !== Thread.currentThread()) {
            worker.joinUninterruptibly(VOLUME_WORKER_JOIN_TIMEOUT_MS)
        }
    }

    private fun volumeWorkerLoop() {
        while (!volumeWorkerStop) {
            val target = synchronized(volumeLock) {
                while (!volumeWorkerStop && !pendingHwVolume.isFinite()) {
                    try {
                        volumeLock.wait()
                    } catch (_: InterruptedException) {
                        return
                    }
                }
                if (volumeWorkerStop) return
                val next = pendingHwVolume
                pendingHwVolume = Float.NaN
                next
            }
            if (!active || !hardwareVolume) continue
            val fv = featureVolume ?: continue
            // Run blocking USB controlTransfer off the UI thread and outside stateLock.
            val ok = runCatching { fv.setNormalized(target) }.getOrDefault(false)
            if (!ok && active) {
                hardwareVolume = false
                softwareGainValue = UacFeatureVolume.perceptualLinearGain(listeningGain.coerceIn(0f, 1f))
                DebugLogBuffer.logAndRecord(TAG, "SET_CUR failed; falling back to software gain")
            }
        }
    }

    private fun applyVolumeLocked() {
        val listening = listeningGain.coerceIn(0f, 1f)
        val unchanged = lastAppliedListening.isFinite() && abs(listening - lastAppliedListening) < 1e-4f
        lastAppliedListening = listening
        if (hardwareVolume) {
            softwareGainValue = 1f
            if (!unchanged) {
                synchronized(volumeLock) {
                    pendingHwVolume = listening
                    volumeLock.notifyAll()
                }
            }
        } else {
            softwareGainValue = UacFeatureVolume.perceptualLinearGain(listening)
        }
    }

    private fun ensureVolumeObserverLocked() {
        if (volumeReceiverRegistered) return
        volumeReceiverRegistered = runCatching {
            ContextCompat.registerReceiver(
                appContext,
                volumeReceiver,
                IntentFilter(VOLUME_CHANGED_ACTION),
                ContextCompat.RECEIVER_EXPORTED,
            )
            true
        }.getOrDefault(false)
    }

    private fun unregisterVolumeObserverLocked() {
        if (!volumeReceiverRegistered) return
        runCatching { appContext.unregisterReceiver(volumeReceiver) }
        volumeReceiverRegistered = false
    }

    private fun readStreamMusicGain(explicitVol: Int? = null): Float? {
        val manager = audioManager ?: return null
        val max = if (cachedMaxVolume > 0) cachedMaxVolume else {
            runCatching { manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(0).also {
                if (it > 0) cachedMaxVolume = it
            }
        }
        if (max <= 0) return null
        // Query live STREAM_MUSIC when no extra is present so rapid volume presses never hit a stale cache.
        val vol = explicitVol ?: runCatching {
            manager.getStreamVolume(AudioManager.STREAM_MUSIC)
        }.getOrDefault(max)
        val gain = vol.coerceIn(0, max).toFloat() / max
        lastKnownStreamGain = gain
        lastStreamGainReadMs = SystemClock.elapsedRealtime()
        return gain
    }

    private fun rememberStreamGain(gain: Float) {
        if (gain in MIN_REMEMBERED_GAIN..ATTACH_MAX_PIN_GAIN) {
            lastNonMaxListeningGain = gain
            runCatching { volumePrefs.edit().putFloat(KEY_LAST_NON_MAX_GAIN, gain).apply() }
        }
    }

    private fun listeningGainForDac(): Float {
        val streamGain = readStreamMusicGain() ?: return listeningGain
        attachMaxPinFallbackGain(streamGain, lastNonMaxListeningGain)?.let { remembered ->
            ignoreStreamMusicMax = true
            Log.i(TAG, "STREAM_MUSIC pinned at max on attach; using remembered gain $remembered")
            return remembered
        }
        ignoreStreamMusicMax = false
        return streamGain
    }

    private fun waitForClockValid() {
        repeat(40) {
            if (usbAudio.readClockValid()) return
            runCatching { Thread.sleep(5) }
        }
    }

    private fun closeInternal() {
        active = false
        paused = false
        val running = stream
        // Stop native stream first so blocked URB writes return, then join writer, then drain/release.
        runCatching { running?.stop() }
        val writerStopped = stopWriterLocked()
        stopVolumeWorkerLocked()
        if (running != null && writerStopped) {
            runCatching { running.drainUrbs() }
            runCatching { running.release() }
        } else if (running != null) {
            // Leaking one stream is safe; freeing it under a live writer crashes the app.
            DebugLogBuffer.logAndRecord(TAG, "USB writer did not stop in time; native stream left open")
        }
        stream = null
        runCatching { usbAudio.closeDevice() }
        synchronized(stateLock) {
            featureVolume = null
            hardwareVolume = false
            clockMatched = false
            configuredRateHz = 0
            softwareGainValue = 1f
            lastAppliedListening = Float.NaN
            unregisterVolumeObserverLocked()
        }
        resampler = null
    }

    override fun close() {
        synchronized(configLock) {
            closeInternal()
        }
    }

    private class QueuedPcm(
        val floats: FloatArray?,
        val raw: ByteArray?,
        val encoding: Int,
        val frames: Int,
    )

    companion object {
        private const val TAG = "UsbDirectOutput"
        private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        private const val KEY_LAST_NON_MAX_GAIN = "last_non_max_stream_gain"
        private const val WIRE_CHANNELS = 2
        private const val MAX_SPARE_CHUNKS = 4
        private const val ATTACH_MAX_PIN_GAIN = 0.999f
        private const val MIN_REMEMBERED_GAIN = 0.01f
        // Longer than the native URB waits (200 ms + 300 ms) the writer can be blocked in.
        private const val WRITER_JOIN_TIMEOUT_MS = 2_000L
        private const val VOLUME_WORKER_JOIN_TIMEOUT_MS = 1_500L
        private val FLUSH_MARKER = QueuedPcm(null, null, -1, 0)
        private val IDLE_MARKER = QueuedPcm(null, null, -2, 0)

        fun isUsbAudio(device: UsbDevice): Boolean {
            if (device.deviceClass == UsbConstants.USB_CLASS_AUDIO) return true
            for (i in 0 until device.interfaceCount) {
                val iface = device.getInterface(i)
                if (iface.interfaceClass == UsbConstants.USB_CLASS_AUDIO && iface.interfaceSubclass == 2) {
                    return true
                }
            }
            return false
        }

        fun attachMaxPinFallbackGain(streamGain: Float, rememberedGain: Float): Float? {
            if (streamGain < ATTACH_MAX_PIN_GAIN) return null
            if (!rememberedGain.isFinite()) return null
            if (rememberedGain < MIN_REMEMBERED_GAIN || rememberedGain > ATTACH_MAX_PIN_GAIN) return null
            return rememberedGain
        }

        fun pickPlayableHardwareRate(sourceHz: Int, supportedHz: List<Int>): Int? {
            val supported = supportedHz.filter { it > 0 }.toSet()
            if (supported.isEmpty()) return null
            if (sourceHz in supported) return sourceHz
            if (sourceHz > 44100 && sourceHz % 44100 == 0) {
                val family48 = supported.filter { it % 48000 == 0 }
                if (family48.isNotEmpty()) {
                    return family48.filter { it >= sourceHz }.minOrNull() ?: family48.maxOrNull()
                }
            }
            supported.filter { it < sourceHz && sourceHz % it == 0 }.maxOrNull()?.let { return it }
            supported.filter { it > sourceHz && it % sourceHz == 0 }.minOrNull()?.let { return it }
            val is441 = sourceHz % 44100 == 0
            val is48 = sourceHz % 48000 == 0
            val sameFamily = supported.filter { (is441 && it % 44100 == 0) || (is48 && it % 48000 == 0) }
            sameFamily.minByOrNull { abs(it - sourceHz) }?.let { return it }
            supported.filter { it <= sourceHz }.maxOrNull()?.let { return it }
            return supported.minByOrNull { abs(it - sourceHz) }
        }

        private fun isoPacketBytes(raw: Int): Int {
            if (raw <= 0) return 0
            val extra = (raw shr 11) and 0x3
            val size = raw and 0x7FF
            return if (extra > 0) size * (1 + extra) else raw
        }

        private fun toRawEncoding(pcmEncoding: Int): Int? = when (pcmEncoding) {
            AudioFormat.ENCODING_PCM_16BIT -> ExclusivePcmGain.RAW_PCM16
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> ExclusivePcmGain.RAW_PCM24
            AudioFormat.ENCODING_PCM_32BIT -> ExclusivePcmGain.RAW_PCM32
            else -> null
        }
    }
}

