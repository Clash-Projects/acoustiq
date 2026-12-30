package com.clashprojects.acoustiq

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.clashprojects.acoustiq.dsp.DspPreferencesState
import com.clashprojects.acoustiq.dsp.DspRouteKey
import com.clashprojects.acoustiq.dsp.NativeDspEngine
import com.clashprojects.acoustiq.dsp.ReplayGainInfo
import com.clashprojects.acoustiq.dsp.ReplayGainMode
import com.clashprojects.acoustiq.dsp.ReplayGainReader
import com.clashprojects.acoustiq.playback.AudioSinks
import com.clashprojects.acoustiq.playback.AudioXRayAnalyzer
import com.clashprojects.acoustiq.playback.AudioXRayMetrics
import com.clashprojects.acoustiq.playback.OutputRoute
import com.clashprojects.acoustiq.playback.PcmChunk
import com.clashprojects.acoustiq.playback.PcmSource
import com.clashprojects.acoustiq.playback.PlaybackPositionTracker
import com.clashprojects.acoustiq.playback.SignalPathEvaluator
import com.clashprojects.acoustiq.playback.SignalPathInput
import com.clashprojects.acoustiq.playback.SignalPathReport
import com.clashprojects.acoustiq.playback.SilentAudioKeepAlive
import com.clashprojects.acoustiq.playback.UsbDacMonitor
import com.clashprojects.acoustiq.playback.bytesPerSample
import com.clashprojects.acoustiq.playback.openPcmSource
import com.clashprojects.acoustiq.playback.readSystemMusicVolume
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * AcoustiQ Native Audio Engine
 *
 * Implements:
 * 1. Scoped-storage (`content://` URI) and filesystem MediaCodec decoding (16/24/32-bit, Float32).
 * 2. Direct USB Audio Class 1/2/3 output (`UsbDirectOutput` + `UacFeatureVolume`) with
 *    `SilentAudioKeepAlive` so OEM battery managers never kill screen-off USB playback.
 * 3. Low-latency native output via Oboe 1.11.2 Exclusive MMAP (`InternalDirectStream`) with AudioTrack fallback.
 * 4. Seamless hardware-stream reuse for gapless track transitions when stream parameters match.
 * 5. Reactive [snapshotFlow], [signalPathFlow], and encoding-gated live [xRayMetricsFlow].
 */
class NativeAudioEngine(
    private val context: Context,
    private val dacMonitor: UsbDacMonitor = UsbDacMonitor(context),
) {

    data class TrackSource(
        val uri: String? = null,
        val filePath: String,
        val formatLabel: String = "FLAC",
        val isLossless: Boolean = true,
        val isAuditUpscaledSuspect: Boolean = false,
        val trackId: Long = -1L,
        val sourceOriginLabel: String? = null,
    )

    data class EngineStatus(
        val hasUsbDac: Boolean,
        val usbDacName: String,
        val defaultDriver: String,
        val activeDriver: String,
        val endpoint: String,
        val isBitPerfect: Boolean,
        val sampleRate: Int,
        val bitDepth: Int,
    )

    data class PlaybackStartInfo(
        val durationMs: Long,
        val sampleRate: Int,
        val bitDepth: Int,
        val channels: Int,
        val driver: String,
        val endpoint: String,
        val bitPerfect: Boolean,
    )

    data class PlaybackSnapshot(
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        val isPlaying: Boolean = false,
        val isPaused: Boolean = false,
        val completed: Boolean = false,
        val driver: String = "AAudio",
        val endpoint: String = "Device Speaker",
        val bitPerfect: Boolean = false,
        val sampleRate: Int = 48000,
        val bitDepth: Int = 16,
        val channels: Int = 2,
        val sampledAtNanos: Long = 0L,
        val seekGeneration: Long = 0L,
    )

    companion object {
        private const val TAG = "NativeAudioEngine"
        private const val SNAPSHOT_EMIT_INTERVAL_MS = 180L
        private const val SESSION_HANDOVER_TIMEOUT_MS = 5_000L
        private const val PAUSE_POLL_MS = 20L
        private const val NO_SEEK = -1L
        private const val USB_FAILURES_BEFORE_MIXER = 3
        private const val MAX_QUICK_FAILURES = 5

        /**
         * 0 = trusted AOSP/Google reference decoder (`c2.android.*`, `OMX.google.*`),
         * 1 = generic software/hardware decoder,
         * 2 = vendor decoder known to misreport 24-bit PCM formats on some OEMs.
         */
        fun audioDecoderPriority(name: String): Int {
            val lower = name.lowercase()
            return when {
                lower.startsWith("c2.android.") || lower.startsWith("omx.google.") -> 0
                lower.contains("sec.") ||
                    lower.contains("exynos") ||
                    lower.contains("mtk") ||
                    lower.contains("mediatek") ||
                    lower.contains("coloros") -> 2
                else -> 1
            }
        }

        fun sortDecodersByReliability(candidates: List<String>): List<String> =
            candidates.sortedBy { audioDecoderPriority(it) }
    }

    private val appContext = context.applicationContext
    private val usbPermissionAction = "${appContext.packageName}.USB_PERMISSION"
    private val sessionCounter = AtomicLong(0L)
    private val seekGenerationCounter = AtomicLong(0L)
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val keepAlive = SilentAudioKeepAlive(appContext)
    private val xRayAnalyzer = AudioXRayAnalyzer()
    private val dspEngine = NativeDspEngine()

    @Volatile private var dspPrefsState = DspPreferencesState()
    @Volatile private var currentReplayGain = ReplayGainInfo()
    @Volatile private var currentReplayGainDb = 0.0f
    @Volatile private var dspBypassedByBitPerfect = false

    fun updateDspSettings(state: DspPreferencesState) {
        dspPrefsState = state
        syncDspState()
        updateSignalPath()
    }

    fun isDspBypassedByBitPerfect(): Boolean = dspBypassedByBitPerfect

    @Volatile private var directOutput: InternalDirectStream? = null
    @Volatile private var audioTrackFallback: AudioTrack? = null
    @Volatile private var usbOutput: UsbDirectOutput? = null
    private var playbackThread: Thread? = null
    private var receiverRegistered = false

    private val nextTrackSlot = AtomicReference<TrackSource?>(null)
    private val nextTrackCallback = AtomicReference<((TrackSource) -> Unit)?>(null)
    private val completionCallback = AtomicReference<(() -> Unit)?>(null)

    @Volatile private var usbPermissionPending = false
    @Volatile private var isSessionActive = false
    @Volatile private var isPaused = false
    @Volatile private var playbackCompleted = false
    private val seekRequest = AtomicLong(NO_SEEK)
    @Volatile private var outputReopenRequested = false
    @Volatile private var outputGain = 1.0f
    @Volatile var usbHardwareVolumeEnabled = true
    @Volatile var pauseWhenUnplugged = true

    /** Exclusive DAC access. Changing it moves the playing track to the other output at once. */
    @Volatile var usbDirectEnabled = true
        set(value) {
            if (field == value) return
            field = value
            outputReopenRequested = isSessionActive
        }
    @Volatile private var currentPositionMs = 0L
    @Volatile private var totalDurationMs = 0L
    @Volatile private var currentSource: TrackSource? = null
    @Volatile private var activeDriverName = "AAudio"
    @Volatile private var activeEndpointName = "Device Speaker"
    @Volatile private var currentSampleRate = 48000
    @Volatile private var currentBitDepth = 16
    @Volatile private var currentChannels = 2
    @Volatile private var sourceSampleRate = 0
    @Volatile private var sourceBitDepth = 0
    @Volatile private var currentDecoderName = ""
    @Volatile private var currentOutEncodingLabel = ""
    @Volatile private var currentRoute = OutputRoute.SPEAKER
    @Volatile private var isBitPerfect = false
    @Volatile private var lastSnapshotEmitMs = 0L

    private val _snapshotFlow = MutableStateFlow(PlaybackSnapshot())
    val snapshotFlow: StateFlow<PlaybackSnapshot> = _snapshotFlow.asStateFlow()

    private val _signalPathFlow = MutableStateFlow(SignalPathReport.idle())
    val signalPathFlow: StateFlow<SignalPathReport> = _signalPathFlow.asStateFlow()

    val xRayMetricsFlow: StateFlow<AudioXRayMetrics> = xRayAnalyzer.metrics

    private val mainHandler = Handler(Looper.getMainLooper())

    private val usbPermissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == usbPermissionAction) {
                usbPermissionPending = false
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                Log.i(TAG, "USB DAC permission result: granted=$granted")
                dacMonitor.refresh()
                // Move the current track over now instead of waiting for the next one.
                if (granted && isSessionActive && usbDirectEnabled) outputReopenRequested = true
            }
        }
    }

    private fun ensureUsbReceiverRegistered() {
        if (receiverRegistered) return
        try {
            val filter = IntentFilter(usbPermissionAction)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(usbPermissionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                appContext.registerReceiver(usbPermissionReceiver, filter)
            }
            receiverRegistered = true
        } catch (e: Exception) {
            Log.w(TAG, "Could not register USB receiver: ${e.message}")
        }
    }

    fun startMonitoring() {
        dacMonitor.start()
    }

    fun stopMonitoring() {
        dacMonitor.stop()
        keepAlive.release()
    }

    fun getPlaybackSnapshot(): PlaybackSnapshot {
        val active = isSessionActive
        val paused = active && isPaused
        return PlaybackSnapshot(
            positionMs = currentPositionMs,
            durationMs = totalDurationMs,
            isPlaying = active && !paused,
            isPaused = paused,
            completed = playbackCompleted,
            driver = activeDriverName,
            endpoint = activeEndpointName,
            bitPerfect = isBitPerfect,
            sampleRate = currentSampleRate,
            bitDepth = currentBitDepth,
            channels = currentChannels,
            sampledAtNanos = System.nanoTime(),
            seekGeneration = seekGenerationCounter.get(),
        )
    }

    fun setOutputGain(gain: Float) {
        outputGain = if (gain.isFinite()) gain.coerceIn(0f, 1f) else 1.0f
        updateSignalPath()
    }

    /** Steps active USB DAC hardware/perceptual volume directly on hardware volume key presses. */
    fun adjustUsbVolumeByStep(direction: Int): Boolean {
        val usb = usbOutput ?: return false
        return usb.stepListeningGain(direction) != null
    }

    fun setNextTrack(source: TrackSource?, onGaplessTransition: ((TrackSource) -> Unit)? = null) {
        nextTrackSlot.set(source)
        nextTrackCallback.set(onGaplessTransition)
    }

    fun seekTo(positionMs: Long) {
        seekGenerationCounter.incrementAndGet()
        seekRequest.set(positionMs.coerceAtLeast(0L))
    }

    fun getEngineStatus(): EngineStatus {
        val output = dacMonitor.refresh()
        val hasUsbDac = output.route == OutputRoute.USB_DIRECT
        return EngineStatus(
            hasUsbDac = hasUsbDac,
            usbDacName = if (hasUsbDac) output.label else "No USB DAC detected",
            defaultDriver = if (hasUsbDac) "USB Direct (UAC)" else "AAudio",
            activeDriver = activeDriverName,
            endpoint = activeEndpointName,
            isBitPerfect = isBitPerfect,
            sampleRate = currentSampleRate,
            bitDepth = currentBitDepth,
        )
    }

    @Synchronized
    fun startPlayback(
        source: TrackSource,
        initialPositionMs: Long = 0L,
        onStarted: (Result<PlaybackStartInfo>) -> Unit = {},
        onCompleted: () -> Unit = {},
    ) {
        val previousThread = stopInternal(emitStopSnapshot = false)
        val mySession = sessionCounter.incrementAndGet()
        seekGenerationCounter.incrementAndGet()

        currentSource = source
        currentPositionMs = initialPositionMs.coerceAtLeast(0L)
        totalDurationMs = 0L
        playbackCompleted = false
        isSessionActive = true
        isPaused = false
        seekRequest.set(NO_SEEK)
        completionCallback.set(onCompleted)
        xRayAnalyzer.reset()
        emitSnapshot(force = true)

        playbackThread = thread(name = "AcoustiQAudioThread") {
            runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO) }
            if (previousThread != null && previousThread !== Thread.currentThread()) {
                // Two sessions must never hold the same DAC, so wait out the whole USB teardown.
                previousThread.joinUninterruptibly(SESSION_HANDOVER_TIMEOUT_MS)
            }
            if (sessionCounter.get() != mySession || !isSessionActive) {
                return@thread
            }
            try {
                runPlaybackSession(mySession, source, initialPositionMs, onStarted)
            } catch (_: InterruptedException) {
                // Interrupted only by a newer session or a stop, both of which already reset the state.
            } catch (e: Exception) {
                DebugLogBuffer.logAndRecord(TAG, "Playback error: ${e.message}", e)
                if (sessionCounter.get() == mySession) {
                    isSessionActive = false
                    isPaused = false
                    isBitPerfect = false
                    keepAlive.setActive(false)
                    emitSnapshot(force = true)
                    updateSignalPath()
                }
                mainHandler.post {
                    if (sessionCounter.get() == mySession) {
                        runCatching { onStarted(Result.failure(e)) }
                    }
                }
            }
        }
    }

    private fun runPlaybackSession(
        mySession: Long,
        initialSource: TrackSource,
        initialPositionMs: Long,
        onStarted: (Result<PlaybackStartInfo>) -> Unit,
    ) {
        val sinks = AudioSinks()
        var startPosMs = initialPositionMs.coerceAtLeast(0L)
        var next: TrackSource? = initialSource
        try {
            while (next != null && isCurrent(mySession)) {
                currentSource = next
                xRayAnalyzer.reset()
                next = playTrack(mySession, next, startPosMs, sinks, onStarted)
                startPosMs = 0L
                val gapless = next ?: break
                seekGenerationCounter.incrementAndGet()
                val advanceQueue = nextTrackCallback.get()
                mainHandler.post {
                    if (sessionCounter.get() == mySession) {
                        runCatching { advanceQueue?.invoke(gapless) }
                    }
                }
            }
        } finally {
            sinks.closeAll()
            keepAlive.setActive(false)
            if (sessionCounter.get() == mySession) {
                forgetOutputs()
                isSessionActive = false
                isPaused = false
                emitSnapshot(force = true)
                updateSignalPath()
            }
        }
    }

    private fun isCurrent(mySession: Long): Boolean = isSessionActive && sessionCounter.get() == mySession

    /**
     * Decodes [track] into [sinks]. Returns the queued next track when this one played to its end,
     * leaving the output open so a matching format continues without a gap. Throws on failure.
     */
    private fun playTrack(
        mySession: Long,
        track: TrackSource,
        startPositionMs: Long,
        sinks: AudioSinks,
        onStarted: (Result<PlaybackStartInfo>) -> Unit,
    ): TrackSource? {
        currentReplayGain = ReplayGainReader.read(track.filePath)
        val dac = dacMonitor.activeOutput.value
        val dacSupports176k = usbDirectEnabled && dac.usbDevice != null && dac.sampleRatesHz.any { it >= 176_400 }
        openPcmSource(appContext, track, dacSupports176k).use { source ->
            totalDurationMs = source.durationMs
            prepareOutput(source, sinks, mySession)
            var tracker = PlaybackPositionTracker(source.sampleRateHz, source.channels)
            if (startPositionMs > 0L) tracker.reset(source.seekTo(startPositionMs))
            currentPositionMs = tracker.currentPositionMs()
            reportStarted(mySession, onStarted)

            val keepWriting = { isCurrent(mySession) && seekRequest.get() == NO_SEEK }
            var holding = false
            while (isCurrent(mySession)) {
                if (isPaused && seekRequest.get() == NO_SEEK) {
                    if (!holding) {
                        holding = true
                        keepAlive.setActive(false)
                        sinks.pause()
                        emitSnapshot(force = true)
                    }
                    Thread.sleep(PAUSE_POLL_MS)
                    continue
                }
                if (holding && !isPaused) {
                    holding = false
                    keepAlive.setActive(sinks.usb != null)
                    sinks.resume()
                    emitSnapshot(force = true)
                }

                val seekTarget = seekRequest.getAndSet(NO_SEEK)
                if (seekTarget != NO_SEEK) {
                    sinks.flush()
                    dspEngine.reset()
                    tracker.reset(source.seekTo(seekTarget))
                    currentPositionMs = tracker.currentPositionMs()
                    seekGenerationCounter.incrementAndGet()
                    emitSnapshot(force = true)
                    continue
                }

                if (outputReopenRequested) reopenOutput(sinks, failed = false)
                if (!sinks.matches(source)) {
                    prepareOutput(source, sinks, mySession)
                    tracker = PlaybackPositionTracker(source.sampleRateHz, source.channels)
                        .apply { reset(currentPositionMs) }
                    continue
                }

                val chunk = source.read()
                if (chunk == null) {
                    nextTrackSlot.getAndSet(null)?.let { return it }
                    sinks.drain(keepWriting, { isPaused }) {
                        currentPositionMs = tracker.heardPositionMs(sinks.bufferedMs())
                        emitSnapshot(force = false)
                    }
                    // Seeking back while the last second plays out keeps the track going.
                    if (seekRequest.get() != NO_SEEK) continue
                    nextTrackSlot.getAndSet(null)?.let { return it }
                    if (isCurrent(mySession)) finishQueue(mySession)
                    return null
                }
                if (chunk === PcmChunk.PENDING) {
                    publishDecodedFormat(source, sinks)
                    continue
                }

                tracker.advance(chunk.byteSize, bytesPerSample(chunk.encoding))
                if (streamChunk(chunk, source, sinks, keepWriting)) {
                    currentPositionMs = tracker.heardPositionMs(sinks.bufferedMs())
                    emitSnapshot(force = false)
                } else {
                    reopenOutput(sinks, failed = true)
                }
            }
        }
        return null
    }

    /** Analyses, processes, and writes one block. Returns false when the output died. */
    private fun streamChunk(
        chunk: PcmChunk,
        source: PcmSource,
        sinks: AudioSinks,
        keepWriting: () -> Boolean,
    ): Boolean {
        val gain = outputGain
        val ducking = gain < 0.999f
        val dspEngaged = dspEngine.isEngaged()
        val raw = chunk.raw
        val highPrecision =
            if (raw == null) source.bitDepth >= 24 else chunk.encoding != AudioFormat.ENCODING_PCM_16BIT
        val floats = if (raw == null || highPrecision || ducking || dspEngaged || sinks.needsFloats) {
            chunk.toFloats()
        } else {
            null
        }

        val previousXRay = xRayAnalyzer.metrics.value
        if (floats != null) {
            xRayAnalyzer.feed(samples = floats, decoderHas24BitPrecision = highPrecision)
        } else if (raw != null) {
            xRayAnalyzer.feedPcm16(raw, raw.position(), chunk.byteSize)
        }
        if (xRayAnalyzer.metrics.value !== previousXRay) updateSignalPath()

        if (floats != null) {
            if (dspEngaged) dspEngine.processFloat(floats, floats.size / source.channels, source.channels)
            if (ducking) ExclusivePcmGain.apply(floats, gain)
        }
        return sinks.write(
            raw = raw.takeUnless { dspEngaged || ducking },
            encoding = chunk.encoding,
            byteSize = chunk.byteSize,
            floats = floats,
            keepGoing = keepWriting,
        )
    }

    private fun prepareOutput(source: PcmSource, sinks: AudioSinks, mySession: Long) {
        sourceSampleRate = source.sampleRateHz
        sourceBitDepth = source.bitDepth
        currentChannels = source.channels
        currentDecoderName = source.decoderName
        if (sinks.matches(source) && sinks.isAlive()) {
            Log.i(TAG, "Gapless stream reuse: rate=${source.sampleRateHz} depth=${source.bitDepth} ch=${source.channels}")
        } else {
            sinks.drain({ isCurrent(mySession) && seekRequest.get() == NO_SEEK }, { isPaused }) {}
            sinks.closeAll()
            forgetOutputs()
            check(openBestHardwareSink(sinks, source)) { "Could not open an audio output" }
        }
        publishDecodedFormat(source, sinks)
        keepAlive.setActive(sinks.usb != null)
        dspEngine.configure(source.sampleRateHz.toDouble(), source.channels)
        dspEngine.reset()
        syncDspState()
        updateSignalPath()
    }

    private fun publishDecodedFormat(source: PcmSource, sinks: AudioSinks) {
        if (currentOutEncodingLabel == source.encodingLabel) return
        currentOutEncodingLabel = source.encodingLabel
        if (sinks.usb == null) currentBitDepth = source.decodedBitDepth
        updateSignalPath()
    }

    /**
     * Closes the output so the playback loop opens the best one again and carries on from what was
     * last heard. Pauses first when the headphones or DAC are gone, so the speaker never takes over.
     */
    private fun reopenOutput(sinks: AudioSinks, failed: Boolean) {
        outputReopenRequested = false
        val hadExternalOutput = currentRoute != OutputRoute.SPEAKER
        sinks.closeAll()
        forgetOutputs()
        seekRequest.compareAndSet(NO_SEEK, currentPositionMs)
        if (!failed) return

        sinks.noteFailure()
        DebugLogBuffer.logAndRecord(TAG, "Output on $activeEndpointName stopped (${sinks.quickFailures} in a row)")
        check(sinks.quickFailures <= MAX_QUICK_FAILURES) { "The audio output keeps disconnecting" }
        if (pauseWhenUnplugged && hadExternalOutput && dacMonitor.refresh().route == OutputRoute.SPEAKER) {
            isPaused = true
            keepAlive.setActive(false)
            emitSnapshot(force = true)
        }
    }

    private fun forgetOutputs() {
        usbOutput = null
        directOutput = null
        audioTrackFallback = null
    }

    private fun reportStarted(mySession: Long, onStarted: (Result<PlaybackStartInfo>) -> Unit) {
        val info = PlaybackStartInfo(
            durationMs = totalDurationMs,
            sampleRate = currentSampleRate,
            bitDepth = currentBitDepth,
            channels = currentChannels,
            driver = activeDriverName,
            endpoint = activeEndpointName,
            bitPerfect = isBitPerfect,
        )
        mainHandler.post {
            if (sessionCounter.get() == mySession) onStarted(Result.success(info))
        }
    }

    private fun finishQueue(mySession: Long) {
        playbackCompleted = true
        isSessionActive = false
        emitSnapshot(force = true)
        val onDone = completionCallback.get()
        mainHandler.post {
            if (sessionCounter.get() == mySession) runCatching { onDone?.invoke() }
        }
    }

    private fun openBestHardwareSink(
        sinks: AudioSinks,
        source: PcmSource,
    ): Boolean {
        val sampleRate = source.sampleRateHz
        val bitDepth = source.bitDepth
        val channels = source.channels
        // A DAC that keeps dropping out is left to the system mixer for the rest of the session.
        val preferUsb = usbDirectEnabled && channels <= 2 && sinks.quickFailures < USB_FAILURES_BEFORE_MIXER
        val outputInfo = dacMonitor.refresh()
        currentRoute = outputInfo.route
        val usbManager = appContext.getSystemService(Context.USB_SERVICE) as? UsbManager
        val usbDevice = if (preferUsb) outputInfo.usbDevice ?: findUsbAudioDevice(usbManager) else null

        if (preferUsb && usbManager != null && usbDevice != null) {
            if (!usbManager.hasPermission(usbDevice)) {
                requestUsbPermissionIfNeeded(usbManager, usbDevice)
            } else if (UsbDirectOutput.isUsbAudio(usbDevice)) {
                try {
                    val candidate = UsbDirectOutput(appContext)
                    if (candidate.openAndStart(
                            usbDevice = usbDevice,
                            sourceRateHz = sampleRate,
                            sourceBitDepth = bitDepth,
                            channels = channels,
                            allowHardwareVolume = usbHardwareVolumeEnabled,
                        )) {
                        sinks.attachUsb(candidate, source)
                        usbOutput = candidate
                        val volTag = if (candidate.hardwareVolume) "HW Vol" else "SW Gain"
                        activeDriverName = "USB Direct (${candidate.uacClassLabel} · $volTag)"
                        activeEndpointName = "${usbDevice.productName ?: outputInfo.label} · ${candidate.endpointDescription}"
                        currentRoute = OutputRoute.USB_DIRECT
                        currentSampleRate = candidate.configuredRateHz
                        currentBitDepth = candidate.activeWireBits.takeIf { it > 0 } ?: bitDepth
                        isBitPerfect = candidate.clockMatched && !candidate.isResampled
                        return true
                    } else {
                        candidate.close()
                    }
                } catch (e: Exception) {
                    DebugLogBuffer.logAndRecord(TAG, "USB DAC direct open failed: ${e.message}", e)
                }
            }
        }

        val directEnc = when (bitDepth) {
            24 -> InternalDirectStream.ENC_I24
            32 -> InternalDirectStream.ENC_I32
            else -> InternalDirectStream.ENC_I16
        }
        val directCandidate = InternalDirectStream()
        if (directCandidate.isAvailable) {
            val probe = InternalDirectStream.probe(channels)
            val tryRates = buildList {
                add(sampleRate)
                if (48000 !in this) add(48000)
                if (probe != null && probe.sampleRateHz > 0 && probe.sampleRateHz !in this) {
                    add(probe.sampleRateHz)
                }
            }
            var openedRate = 0
            for (rate in tryRates) {
                val rc = directCandidate.open(rate, channels, directEnc)
                if (rc == InternalDirectStream.OPEN_OK) {
                    openedRate = rate
                    break
                }
            }
            if (openedRate > 0 && directCandidate.start()) {
                sinks.attachDirect(directCandidate, source, openedRate)
                directOutput = directCandidate
                val info = directCandidate.info()
                val isMmap = info?.mmap ?: false
                activeDriverName = if (isMmap) "AAudio Exclusive (MMAP)" else "AAudio Exclusive"
                activeEndpointName = outputInfo.label
                currentSampleRate = openedRate
                currentBitDepth = bitDepth
                isBitPerfect = false
                Log.i(TAG, "Opened Oboe DirectOutputStream: rate=$openedRate ch=$channels mmap=$isMmap")
                return true
            } else {
                directCandidate.close()
            }
        } else {
            directCandidate.close()
        }

        val channelMask = AudioSinks.channelMaskFor(channels)
        val minBuf = AudioTrack.getMinBufferSize(sampleRate, channelMask, AudioFormat.ENCODING_PCM_FLOAT)
            .coerceAtLeast(4096)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setChannelMask(channelMask)
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            return false
        }
        track.play()
        sinks.attachTrack(track, source)
        audioTrackFallback = track
        activeDriverName = "AudioTrack Float"
        activeEndpointName = outputInfo.label
        currentRoute = if (outputInfo.route == OutputRoute.USB_DIRECT) OutputRoute.AUDIOTRACK_MIXER else outputInfo.route
        currentSampleRate = sampleRate
        currentBitDepth = bitDepth
        isBitPerfect = false
        Log.i(TAG, "Opened AudioTrack Float shared fallback: rate=$sampleRate ch=$channels")
        return true
    }

    @Synchronized
    fun pausePlayback() {
        isPaused = true
        keepAlive.setActive(false)
        usbOutput?.setPaused(true)
        directOutput?.pause()
        runCatching { audioTrackFallback?.pause() }
        emitSnapshot(force = true)
    }

    @Synchronized
    fun resumePlayback() {
        isPaused = false
        keepAlive.setActive(usbOutput != null)
        usbOutput?.setPaused(false)
        directOutput?.start()
        runCatching { audioTrackFallback?.play() }
        emitSnapshot(force = true)
    }

    @Synchronized
    fun stopPlayback() {
        stopInternal(emitStopSnapshot = true)
    }

    private fun stopInternal(emitStopSnapshot: Boolean): Thread? {
        sessionCounter.incrementAndGet()
        nextTrackSlot.set(null)
        nextTrackCallback.set(null)
        completionCallback.set(null)
        isSessionActive = false
        isPaused = false
        playbackCompleted = false
        keepAlive.setActive(false)
        // Signal the running session to exit without blocking the UI thread or double-closing sinks.
        usbOutput?.setPaused(true)
        usbOutput = null
        directOutput = null
        audioTrackFallback = null
        val oldThread = playbackThread
        oldThread?.interrupt()
        playbackThread = null
        if (emitStopSnapshot) {
            emitSnapshot(force = true)
            updateSignalPath()
        }
        return oldThread
    }

    private fun emitSnapshot(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastSnapshotEmitMs) < SNAPSHOT_EMIT_INTERVAL_MS) return
        lastSnapshotEmitMs = now
        _snapshotFlow.value = getPlaybackSnapshot()
    }

    /** Clears a temporary network origin label after promotion to a saved library track. */
    fun clearSourceOrigin() {
        val src = currentSource ?: return
        if (src.sourceOriginLabel == null) return
        currentSource = src.copy(sourceOriginLabel = null)
        updateSignalPath()
    }

    private fun updateSignalPath() {
        val src = currentSource
        val usb = usbOutput
        val direct = directOutput
        val (sysVol, sysMax, sysFixed) = audioManager?.readSystemMusicVolume() ?: Triple(-1, -1, false)
        val input = SignalPathInput(
            sourceFormatLabel = src?.formatLabel,
            sourceOriginLabel = src?.sourceOriginLabel,
            sourceRateHz = sourceSampleRate,
            sourceBitDepth = sourceBitDepth,
            channelCount = currentChannels,
            isLosslessSource = src?.isLossless == true,
            isAuditUpscaledSuspect = src?.isAuditUpscaledSuspect == true,
            decoderName = currentDecoderName,
            decodedEncodingLabel = currentOutEncodingLabel,
            outputRateHz = currentSampleRate,
            outputBitDepth = currentBitDepth,
            route = if (usb != null) OutputRoute.USB_DIRECT else currentRoute,
            driverLabel = activeDriverName,
            endpointLabel = activeEndpointName,
            isUsbDirectActive = usb != null && usb.isAlive(),
            isUsbClockMatched = usb?.clockMatched == true,
            isUsbHardwareVolume = usb?.hardwareVolume == true,
            isOboeMmapActive = direct != null && (direct.info()?.mmap == true),
            isResampled = usb?.isResampled == true || (sourceSampleRate > 0 && currentSampleRate != sourceSampleRate),
            dspActive = dspEngine.isEngaged(),
            dspSummary = buildDspSummary(),
            appGain = outputGain,
            systemVolume = sysVol,
            systemVolumeMax = sysMax,
            systemVolumeFixed = sysFixed,
            xRayMetrics = xRayAnalyzer.metrics.value,
        )
        val report = SignalPathEvaluator.evaluate(input)
        isBitPerfect = report.isBitPerfect
        _signalPathFlow.value = report
    }

    private fun findUsbAudioDevice(usbManager: UsbManager?): UsbDevice? {
        if (usbManager == null) return null
        val devices = usbManager.deviceList.values
        devices.firstOrNull(UsbDirectOutput::isUsbAudio)?.let { return it }
        for (device in devices) {
            for (i in 0 until device.interfaceCount) {
                if (device.getInterface(i).interfaceClass == UsbConstants.USB_CLASS_AUDIO) {
                    return device
                }
            }
        }
        return null
    }

    private fun requestUsbPermissionIfNeeded(usbManager: UsbManager, device: UsbDevice) {
        if (usbPermissionPending || usbManager.hasPermission(device)) return
        ensureUsbReceiverRegistered()
        usbPermissionPending = true
        try {
            val intent = Intent(usbPermissionAction).setPackage(appContext.packageName)
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(appContext, 0, intent, flags)
            usbManager.requestPermission(device, pendingIntent)
        } catch (e: Exception) {
            usbPermissionPending = false
            Log.w(TAG, "USB permission request failed: ${e.message}")
        }
    }

    private fun syncDspState() {
        val state = dspPrefsState
        val isUsbDirect = usbOutput != null && usbOutput?.isAlive() == true
        val effectiveRoute = if (isUsbDirect) OutputRoute.USB_DIRECT else currentRoute
        val routeKey = DspRouteKey.fromOutputRoute(effectiveRoute)
        val profile = state.profileFor(routeKey)
        val rgDb = currentReplayGain.resolveGainDb(state.replayGainMode, state.replayGainPreampDb.toDouble()).toFloat()
        currentReplayGainDb = rgDb

        val bypassForBitPerfect = isUsbDirect && !state.allowDspOnBitPerfect
        dspBypassedByBitPerfect = bypassForBitPerfect
        dspEngine.setBitPerfectBypass(bypassForBitPerfect)
        dspEngine.applyConfig(profile)
        dspEngine.setExtraGainDb(if (state.replayGainMode == ReplayGainMode.OFF) 0f else rgDb)
    }

    private fun buildDspSummary(): String {
        if (dspBypassedByBitPerfect) return "Bypassed (Bit-Perfect)"
        val routeKey = DspRouteKey.fromOutputRoute(if (usbOutput != null) OutputRoute.USB_DIRECT else currentRoute)
        val base = dspPrefsState.profileFor(routeKey).summaryLabel()
        val rg = currentReplayGainDb
        val hasRg = dspPrefsState.replayGainMode != ReplayGainMode.OFF && abs(rg) >= 0.05f
        return when {
            hasRg && base != "Bypassed" -> "$base · RG ${String.format(java.util.Locale.US, "%+.1f", rg)} dB"
            hasRg -> "RG ${String.format(java.util.Locale.US, "%+.1f", rg)} dB"
            else -> base
        }
    }
}
