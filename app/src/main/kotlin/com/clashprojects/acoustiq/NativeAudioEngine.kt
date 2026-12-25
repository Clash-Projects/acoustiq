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
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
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
import com.clashprojects.acoustiq.playback.AudioXRayAnalyzer
import com.clashprojects.acoustiq.playback.AudioXRayMetrics
import com.clashprojects.acoustiq.playback.ExtraFormatSource
import com.clashprojects.acoustiq.playback.FragmentedMp4DataSourceFactory
import com.clashprojects.acoustiq.playback.MediaDurationResolver
import com.clashprojects.acoustiq.playback.OutputRoute
import com.clashprojects.acoustiq.playback.SignalPathEvaluator
import com.clashprojects.acoustiq.playback.SignalPathInput
import com.clashprojects.acoustiq.playback.SignalPathReport
import com.clashprojects.acoustiq.playback.SilentAudioKeepAlive
import com.clashprojects.acoustiq.playback.UsbDacMonitor
import com.clashprojects.acoustiq.playback.readSystemMusicVolume
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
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

    private class ActiveSinks(
        var openedUsb: UsbDirectOutput? = null,
        var openedDirect: InternalDirectStream? = null,
        var openedTrack: AudioTrack? = null,
        var resampler: Resampler? = null,
        var hardwareRateHz: Int = 0,
        var hardwareBitDepth: Int = 0,
        var hardwareChannels: Int = 0,
    ) {
        fun closeAll() {
            runCatching { openedUsb?.close() }
            runCatching { openedDirect?.close() }
            runCatching { openedTrack?.stop() }
            runCatching { openedTrack?.release() }
            openedUsb = null
            openedDirect = null
            openedTrack = null
            resampler = null
            hardwareRateHz = 0
            hardwareBitDepth = 0
            hardwareChannels = 0
        }
    }

    companion object {
        private const val TAG = "NativeAudioEngine"
        private const val SNAPSHOT_EMIT_INTERVAL_MS = 180L
        private const val SESSION_HANDOVER_TIMEOUT_MS = 5_000L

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

    private var directOutput: InternalDirectStream? = null
    private var audioTrackFallback: AudioTrack? = null
    private var usbOutput: UsbDirectOutput? = null
    private var playbackThread: Thread? = null
    private var receiverRegistered = false

    private val nextTrackSlot = AtomicReference<TrackSource?>(null)
    private val nextTrackCallback = AtomicReference<((TrackSource) -> Unit)?>(null)
    private val completionCallback = AtomicReference<(() -> Unit)?>(null)

    @Volatile private var usbPermissionPending = false
    @Volatile private var isSessionActive = false
    @Volatile private var isPaused = false
    @Volatile private var playbackCompleted = false
    @Volatile private var seekRequestedMs = -1L
    @Volatile private var outputGain = 1.0f
    @Volatile var usbHardwareVolumeEnabled = true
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
        seekRequestedMs = positionMs.coerceAtLeast(0L)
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
        filePath: String,
        preferUsb: Boolean = true,
        onStarted: (Result<PlaybackStartInfo>) -> Unit = {},
    ) {
        startPlayback(
            source = TrackSource(filePath = filePath),
            preferUsb = preferUsb,
            onStarted = onStarted,
        )
    }

    @Synchronized
    fun startPlayback(
        source: TrackSource,
        initialPositionMs: Long = 0L,
        preferUsb: Boolean = true,
        onStarted: (Result<PlaybackStartInfo>) -> Unit = {},
        onCompleted: () -> Unit = {},
    ) {
        val hasUri = !source.uri.isNullOrBlank() && source.uri.startsWith("content://")
        if (!hasUri && !File(source.filePath).exists()) {
            mainHandler.post {
                onStarted(Result.failure(IllegalArgumentException("File not found: ${source.filePath}")))
            }
            return
        }

        val previousThread = stopInternal(emitStopSnapshot = false)
        val mySession = sessionCounter.incrementAndGet()
        seekGenerationCounter.incrementAndGet()

        currentSource = source
        currentPositionMs = initialPositionMs.coerceAtLeast(0L)
        totalDurationMs = 0L
        playbackCompleted = false
        isSessionActive = true
        isPaused = false
        seekRequestedMs = -1L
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
                runPlaybackSession(mySession, source, initialPositionMs, preferUsb, onStarted)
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
        preferUsb: Boolean,
        onInitialStarted: (Result<PlaybackStartInfo>) -> Unit,
    ) {
        val sinks = ActiveSinks()
        var trackToPlay: TrackSource? = initialSource
        var startPosMs = initialPositionMs.coerceAtLeast(0L)
        var firstCallbackPending = true

        try {
            while (trackToPlay != null && isSessionActive && sessionCounter.get() == mySession) {
                val activeTrack = trackToPlay
                currentSource = activeTrack
                xRayAnalyzer.reset()

                val callback: (Result<PlaybackStartInfo>) -> Unit = if (firstCallbackPending) {
                    firstCallbackPending = false
                    onInitialStarted
                } else {
                    { }
                }

                val nextGapless = decodeAndStreamTrack(
                    mySession = mySession,
                    source = activeTrack,
                    initialPositionMs = startPosMs,
                    preferUsb = preferUsb,
                    sinks = sinks,
                    onStarted = callback,
                )

                if (nextGapless != null && isSessionActive && sessionCounter.get() == mySession) {
                    trackToPlay = nextGapless
                    startPosMs = 0L
                    seekGenerationCounter.incrementAndGet()
                    val cb = nextTrackCallback.get()
                    mainHandler.post {
                        if (sessionCounter.get() == mySession) {
                            runCatching { cb?.invoke(nextGapless) }
                        }
                    }
                } else {
                    trackToPlay = null
                }
            }
        } finally {
            sinks.closeAll()
            keepAlive.setActive(false)
            if (sessionCounter.get() == mySession) {
                usbOutput = null
                directOutput = null
                audioTrackFallback = null
                isSessionActive = false
                isPaused = false
                emitSnapshot(force = true)
                updateSignalPath()
            }
        }
    }

    /**
     * Decodes [source] and streams PCM to [sinks]. If a queued next track exists on EOS and the
     * user didn't interrupt, returns that next [TrackSource] while keeping [sinks] alive for
     * potential gapless reuse.
     */
    private fun decodeAndStreamTrack(
        mySession: Long,
        source: TrackSource,
        initialPositionMs: Long,
        preferUsb: Boolean,
        sinks: ActiveSinks,
        onStarted: (Result<PlaybackStartInfo>) -> Unit,
    ): TrackSource? {
        currentReplayGain = ReplayGainReader.read(source.filePath)
        val dacOut = dacMonitor.activeOutput.value
        val extraSource = ExtraFormatSource.openIfNeeded(
            filePath = source.filePath,
            dacSupports176k = preferUsb && dacOut.usbDevice != null &&
                dacOut.sampleRatesHz.any { it >= 176400 },
        )
        if (extraSource != null) {
            return streamExtraFormatTrack(
                mySession = mySession,
                extraSource = extraSource,
                initialPositionMs = initialPositionMs,
                preferUsb = preferUsb,
                sinks = sinks,
                onStarted = onStarted,
            )
        }

        var virtualDataSource = FragmentedMp4DataSourceFactory.openIfFragmented(
            context = appContext,
            filePath = source.filePath,
            contentUri = source.uri,
        )
        var extractor = MediaExtractor()
        try {
            if (virtualDataSource != null) {
                try {
                    extractor.setDataSource(virtualDataSource)
                } catch (e: Exception) {
                    Log.w(TAG, "Virtual sidx fallback to standard extractor: ${e.message}")
                    runCatching { extractor.release() }
                    runCatching { virtualDataSource.close() }
                    virtualDataSource = null
                    extractor = MediaExtractor()
                    setStandardExtractorSource(extractor, source)
                }
            } else {
                setStandardExtractorSource(extractor, source)
            }
        } catch (e: Exception) {
            runCatching { extractor.release() }
            runCatching { virtualDataSource?.close() }
            mainHandler.post { onStarted(Result.failure(e)) }
            return null
        }

        var trackIndex = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
            if (mime.startsWith("audio/")) {
                trackIndex = i
                format = f
                break
            }
        }

        if (trackIndex == -1 || format == null) {
            runCatching { extractor.release() }
            runCatching { virtualDataSource?.close() }
            mainHandler.post {
                onStarted(Result.failure(IllegalStateException("No audio track in source")))
            }
            return null
        }

        extractor.selectTrack(trackIndex)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
        val sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
        val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
        val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
        val bitDepth = resolveSourceBitDepth(format)

        sourceSampleRate = sampleRate
        sourceBitDepth = bitDepth
        currentChannels = channels
        totalDurationMs = virtualDataSource?.durationMs?.takeIf { it > 0L }
            ?: (durationUs / 1000L).takeIf { it > 0L }
            ?: MediaDurationResolver.resolveDurationMs(appContext, source.filePath, source.uri)

        // Reuse already-open hardware sink only when stream geometry matches (gapless transition)
        val canReuseSink = (sinks.openedUsb != null || sinks.openedDirect != null || sinks.openedTrack != null) &&
            sinks.hardwareRateHz == sampleRate &&
            sinks.hardwareBitDepth == bitDepth &&
            sinks.hardwareChannels == channels

        if (!canReuseSink) {
            sinks.closeAll()
            usbOutput = null
            directOutput = null
            audioTrackFallback = null

            val openedOk = openBestHardwareSink(
                sinks = sinks,
                sampleRate = sampleRate,
                bitDepth = bitDepth,
                channels = channels,
                preferUsb = preferUsb,
            )
            if (!openedOk) {
                runCatching { extractor.release() }
                runCatching { virtualDataSource?.close() }
                if (sessionCounter.get() == mySession) {
                    isSessionActive = false
                    isBitPerfect = false
                }
                mainHandler.post {
                    if (sessionCounter.get() == mySession) {
                        onStarted(Result.failure(IllegalStateException("Could not open native audio output")))
                    }
                }
                return null
            }
        } else {
            Log.i(TAG, "Gapless stream reuse: rate=$sampleRate depth=$bitDepth ch=$channels")
        }

        keepAlive.setActive(sinks.openedUsb != null)

        val (codec, codecName) = createPreferredDecoder(mime)
        currentDecoderName = codecName
        codec.configure(format, null, null, 0)
        val initialOutFmt = runCatching { codec.outputFormat }.getOrNull()
        var outEncoding = when {
            initialOutFmt?.containsKey(MediaFormat.KEY_PCM_ENCODING) == true ->
                initialOutFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
            mime == MediaFormat.MIMETYPE_AUDIO_RAW && format.containsKey(MediaFormat.KEY_PCM_ENCODING) ->
                format.getInteger(MediaFormat.KEY_PCM_ENCODING)
            else -> AudioFormat.ENCODING_PCM_16BIT
        }
        currentOutEncodingLabel = pcmEncodingLabel(outEncoding)
        if (sinks.openedUsb == null) {
            currentBitDepth = resolveEffectiveBitDepth(outEncoding, bitDepth)
        }

        var resampleScratch = FloatArray(0)
        var directScratch = ByteBuffer.allocateDirect(0)
        var sawInputEOS = false
        var sawOutputEOS = false

        val reportedDriver = activeDriverName
        val reportedEndpoint = activeEndpointName
        val reportedBitPerfect = isBitPerfect
        dspEngine.configure(sampleRate.toDouble(), channels)
        dspEngine.reset()
        syncDspState()

        mainHandler.post {
            if (sessionCounter.get() == mySession) {
                onStarted(
                    Result.success(
                        PlaybackStartInfo(
                            durationMs = totalDurationMs,
                            sampleRate = currentSampleRate,
                            bitDepth = currentBitDepth,
                            channels = currentChannels,
                            driver = reportedDriver,
                            endpoint = reportedEndpoint,
                            bitPerfect = reportedBitPerfect,
                        )
                    )
                )
            }
        }
        updateSignalPath()

        try {
            codec.start()
            val positionTracker = com.clashprojects.acoustiq.playback.PlaybackPositionTracker(
                sampleRateHz = sampleRate,
                channelCount = channels,
            )

            if (initialPositionMs > 0L) {
                extractor.seekTo(initialPositionMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                positionTracker.reset(initialPositionMs)
                currentPositionMs = initialPositionMs
            }

            val info = MediaCodec.BufferInfo()
            val timeoutUs = 10000L

            while (isSessionActive && !sawOutputEOS && sessionCounter.get() == mySession) {
                if (isPaused) {
                    keepAlive.setActive(false)
                    sinks.openedDirect?.pause()
                    runCatching { sinks.openedTrack?.pause() }
                    sinks.openedUsb?.setPaused(true)
                    emitSnapshot(force = true)

                    while (isPaused && isSessionActive && sessionCounter.get() == mySession) {
                        val pausedSeek = seekRequestedMs
                        if (pausedSeek >= 0) {
                            seekRequestedMs = -1L
                            runCatching { codec.flush() }
                            sinks.openedDirect?.flush()
                            runCatching { sinks.openedTrack?.flush() }
                            sinks.openedUsb?.flush()
                            sinks.resampler?.reset()
                            dspEngine.reset()
                            extractor.seekTo(pausedSeek * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                            positionTracker.reset(pausedSeek)
                            currentPositionMs = pausedSeek
                            seekGenerationCounter.incrementAndGet()
                            sawInputEOS = false
                            sawOutputEOS = false
                            emitSnapshot(force = true)
                        }
                        try {
                            Thread.sleep(20)
                        } catch (_: InterruptedException) {
                            break
                        }
                    }

                    if (isSessionActive && sessionCounter.get() == mySession) {
                        keepAlive.setActive(sinks.openedUsb != null)
                        sinks.openedDirect?.start()
                        runCatching { sinks.openedTrack?.play() }
                        sinks.openedUsb?.setPaused(false)
                        emitSnapshot(force = true)
                    }
                }

                val seekTarget = seekRequestedMs
                if (seekTarget >= 0) {
                    seekRequestedMs = -1L
                    codec.flush()
                    sinks.openedDirect?.flush()
                    runCatching { sinks.openedTrack?.flush() }
                    sinks.openedUsb?.flush()
                    sinks.resampler?.reset()
                    dspEngine.reset()
                    extractor.seekTo(seekTarget * 1000, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    positionTracker.reset(seekTarget)
                    currentPositionMs = seekTarget
                    seekGenerationCounter.incrementAndGet()
                    sawInputEOS = false
                    sawOutputEOS = false
                    emitSnapshot(force = true)
                }

                if (!sawInputEOS) {
                    val inputIndex = codec.dequeueInputBuffer(timeoutUs)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                        if (inputBuffer != null) {
                            val sampleSize = extractor.readSampleData(inputBuffer, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEOS = true
                            } else {
                                codec.queueInputBuffer(inputIndex, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outputIndex = codec.dequeueOutputBuffer(info, timeoutUs)
                if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val outFmt = codec.outputFormat
                    if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        outEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        currentOutEncodingLabel = pcmEncodingLabel(outEncoding)
                        if (sinks.openedUsb == null) {
                            currentBitDepth = resolveEffectiveBitDepth(outEncoding, bitDepth)
                        }
                        updateSignalPath()
                    }
                } else if (outputIndex >= 0) {
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        sawOutputEOS = true
                    }

                    val outputBuffer = codec.getOutputBuffer(outputIndex)
                    if (outputBuffer != null && info.size > 0 && isSessionActive && sessionCounter.get() == mySession) {
                        val bytesPerSample = when (outEncoding) {
                            AudioFormat.ENCODING_PCM_FLOAT, AudioFormat.ENCODING_PCM_32BIT -> 4
                            AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
                            else -> 2
                        }
                        // Count decoded PCM frames so broken FLAC PTS resets never snap the seekbar to 0:00.
                        currentPositionMs = positionTracker.advance(info.size, bytesPerSample)
                        emitSnapshot(force = false)

                        outputBuffer.position(info.offset)
                        outputBuffer.limit(info.offset + info.size)
                        outputBuffer.order(ByteOrder.LITTLE_ENDIAN)

                        val is24OrHigher = outEncoding == AudioFormat.ENCODING_PCM_24BIT_PACKED ||
                            outEncoding == AudioFormat.ENCODING_PCM_32BIT ||
                            outEncoding == AudioFormat.ENCODING_PCM_FLOAT
                        val gain = outputGain
                        val duckingActive = gain < 0.999f
                        val dspEngaged = dspEngine.isEngaged()

                        // Inspect decoded samples cleanly for X-Ray before applying DSP or ducking gain
                        val inspectPos = outputBuffer.position()
                        val floatForInspect = if (is24OrHigher || duckingActive || dspEngaged || sinks.openedTrack != null || sinks.resampler != null) {
                            decodeBufferToFloats(outputBuffer, outEncoding, info.size).also {
                                outputBuffer.position(inspectPos)
                            }
                        } else {
                            null
                        }

                        val prevXRay = xRayAnalyzer.metrics.value
                        if (floatForInspect != null) {
                            xRayAnalyzer.feed(
                                samples = floatForInspect,
                                decoderHas24BitPrecision = is24OrHigher,
                            )
                        } else if (outEncoding == AudioFormat.ENCODING_PCM_16BIT) {
                            xRayAnalyzer.feedPcm16(outputBuffer, inspectPos, info.size)
                        }
                        if (xRayAnalyzer.metrics.value !== prevXRay) {
                            updateSignalPath()
                        }

                        if (dspEngaged && floatForInspect != null) {
                            dspEngine.processFloat(floatForInspect, floatForInspect.size / channels, channels)
                        }

                        try {
                            val activeUsb = sinks.openedUsb
                            val activeDirect = sinks.openedDirect
                            val activeTrack = sinks.openedTrack

                            if (activeUsb != null) {
                                if ((duckingActive || dspEngaged) && floatForInspect != null) {
                                    if (duckingActive) ExclusivePcmGain.apply(floatForInspect, gain)
                                    val duckByteLen = floatForInspect.size * 4
                                    if (directScratch.capacity() < duckByteLen) {
                                        directScratch = ByteBuffer.allocateDirect(duckByteLen).order(ByteOrder.LITTLE_ENDIAN)
                                    }
                                    directScratch.clear()
                                    directScratch.asFloatBuffer().put(floatForInspect)
                                    directScratch.limit(duckByteLen)
                                    activeUsb.writePcm(
                                        buffer = directScratch,
                                        pcmEncoding = AudioFormat.ENCODING_PCM_FLOAT,
                                        byteSize = duckByteLen,
                                        shouldContinue = { isSessionActive && !isPaused && seekRequestedMs < 0 && sessionCounter.get() == mySession },
                                        floatDecoder = ::decodeBufferToFloats,
                                    )
                                } else {
                                    activeUsb.writePcm(
                                        buffer = outputBuffer,
                                        pcmEncoding = outEncoding,
                                        byteSize = info.size,
                                        shouldContinue = { isSessionActive && !isPaused && seekRequestedMs < 0 && sessionCounter.get() == mySession },
                                        floatDecoder = ::decodeBufferToFloats,
                                    )
                                }
                            } else if (activeDirect != null) {
                                val r = sinks.resampler
                                val directInputEnc: Int
                                val directBuf: ByteBuffer
                                if (r != null) {
                                    val floats = floatForInspect ?: decodeBufferToFloats(outputBuffer, outEncoding, info.size)
                                    if (duckingActive) ExclusivePcmGain.apply(floats, gain)
                                    val maxOut = r.maxOutFrames(floats.size / channels) * channels
                                    if (resampleScratch.size < maxOut) resampleScratch = FloatArray(maxOut)
                                    val written = r.process(floats, floats.size, resampleScratch)
                                    val byteLen = written * 4
                                    if (directScratch.capacity() < byteLen) {
                                        directScratch = ByteBuffer.allocateDirect(byteLen).order(ByteOrder.LITTLE_ENDIAN)
                                    }
                                    directScratch.clear()
                                    directScratch.asFloatBuffer().put(resampleScratch, 0, written)
                                    directScratch.limit(byteLen)
                                    directBuf = directScratch
                                    directInputEnc = InternalDirectStream.ENC_FLOAT
                                } else if ((duckingActive || dspEngaged) && floatForInspect != null) {
                                    if (duckingActive) ExclusivePcmGain.apply(floatForInspect, gain)
                                    val byteLen = floatForInspect.size * 4
                                    if (directScratch.capacity() < byteLen) {
                                        directScratch = ByteBuffer.allocateDirect(byteLen).order(ByteOrder.LITTLE_ENDIAN)
                                    }
                                    directScratch.clear()
                                    directScratch.asFloatBuffer().put(floatForInspect)
                                    directScratch.limit(byteLen)
                                    directBuf = directScratch
                                    directInputEnc = InternalDirectStream.ENC_FLOAT
                                } else {
                                    directInputEnc = when (outEncoding) {
                                        AudioFormat.ENCODING_PCM_FLOAT -> InternalDirectStream.ENC_FLOAT
                                        AudioFormat.ENCODING_PCM_32BIT -> InternalDirectStream.ENC_I32
                                        AudioFormat.ENCODING_PCM_24BIT_PACKED -> InternalDirectStream.ENC_I24
                                        else -> InternalDirectStream.ENC_I16
                                    }
                                    if (outputBuffer.isDirect) {
                                        directBuf = outputBuffer
                                    } else {
                                        if (directScratch.capacity() < info.size) {
                                            directScratch = ByteBuffer.allocateDirect(info.size).order(ByteOrder.LITTLE_ENDIAN)
                                        }
                                        directScratch.clear()
                                        directScratch.put(outputBuffer)
                                        directScratch.flip()
                                        directBuf = directScratch
                                    }
                                }
                                while (directBuf.hasRemaining() && isSessionActive && !isPaused &&
                                    seekRequestedMs < 0 && sessionCounter.get() == mySession) {
                                    val accepted = activeDirect.write(directBuf, directInputEnc, channels)
                                    if (accepted <= 0) {
                                        Thread.sleep(2)
                                    }
                                }
                            } else if (activeTrack != null) {
                                val floats = floatForInspect ?: decodeBufferToFloats(outputBuffer, outEncoding, info.size)
                                if (duckingActive) ExclusivePcmGain.apply(floats, gain)
                                activeTrack.write(floats, 0, floats.size, AudioTrack.WRITE_BLOCKING)
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Native write error: ${e.message}")
                            break
                        }
                    }
                    codec.releaseOutputBuffer(outputIndex, false)
                }
            }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { extractor.release() }
            runCatching { virtualDataSource?.close() }
        }

        if (sawOutputEOS && isSessionActive && sessionCounter.get() == mySession) {
            val nextGapless = nextTrackSlot.getAndSet(null)
            if (nextGapless != null) {
                return nextGapless
            }
            playbackCompleted = true
            isSessionActive = false
            emitSnapshot(force = true)
            val doneCb = completionCallback.get()
            mainHandler.post {
                if (sessionCounter.get() == mySession) {
                    runCatching { doneCb?.invoke() }
                }
            }
        }
        return null
    }

    private fun setStandardExtractorSource(extractor: MediaExtractor, source: TrackSource) {
        if (!source.uri.isNullOrBlank() && source.uri.startsWith("content://")) {
            extractor.setDataSource(appContext, Uri.parse(source.uri), null)
        } else {
            extractor.setDataSource(source.filePath)
        }
    }

    private fun openBestHardwareSink(
        sinks: ActiveSinks,
        sampleRate: Int,
        bitDepth: Int,
        channels: Int,
        preferUsb: Boolean,
    ): Boolean {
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
                        sinks.openedUsb = candidate
                        sinks.hardwareRateHz = sampleRate
                        sinks.hardwareBitDepth = bitDepth
                        sinks.hardwareChannels = channels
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
                sinks.openedDirect = directCandidate
                sinks.hardwareRateHz = sampleRate
                sinks.hardwareBitDepth = bitDepth
                sinks.hardwareChannels = channels
                directOutput = directCandidate
                if (openedRate != sampleRate) {
                    sinks.resampler = Resampler(sampleRate, openedRate, channels)
                }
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

        val channelMask = if (channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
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
        sinks.openedTrack = track
        sinks.hardwareRateHz = sampleRate
        sinks.hardwareBitDepth = bitDepth
        sinks.hardwareChannels = channels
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

    /**
     * Selects the trusted reference AOSP software decoder (`c2.android.*` / `OMX.google.*`)
     * over proprietary vendor decoders (`sec.`, `exynos`, `mtk`, `mediatek`, `coloros`) to prevent
     * 24-bit hi-res FLAC pitch shifts and buffer-packing noise distortion.
     */
    private fun createPreferredDecoder(mime: String): Pair<MediaCodec, String> {
        val candidates = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .filter { info ->
                    !info.isEncoder &&
                        info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
                }
                .map { it.name }
        }.getOrDefault(emptyList())

        val ordered = sortDecodersByReliability(candidates)
        for (name in ordered) {
            val created = runCatching { MediaCodec.createByCodecName(name) }.getOrNull()
            if (created != null) {
                Log.i(TAG, "Selected decoder for $mime: $name (from ${ordered.joinToString()})")
                return created to name
            }
        }
        return MediaCodec.createDecoderByType(mime) to "MediaCodec ($mime)"
    }

    private fun resolveEffectiveBitDepth(outEncoding: Int, containerBitDepth: Int): Int = when (outEncoding) {
        AudioFormat.ENCODING_PCM_FLOAT -> containerBitDepth.coerceIn(24, 32)
        AudioFormat.ENCODING_PCM_32BIT -> 32
        AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
        else -> 16
    }

    private fun emitSnapshot(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastSnapshotEmitMs) < SNAPSHOT_EMIT_INTERVAL_MS) return
        lastSnapshotEmitMs = now
        _snapshotFlow.value = getPlaybackSnapshot()
    }

    private fun updateSignalPath() {
        val src = currentSource
        val usb = usbOutput
        val direct = directOutput
        val (sysVol, sysMax, sysFixed) = audioManager?.readSystemMusicVolume() ?: Triple(-1, -1, false)
        val input = SignalPathInput(
            sourceFormatLabel = src?.formatLabel,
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

    private fun resolveSourceBitDepth(format: MediaFormat): Int {
        if (format.containsKey("bits-per-sample")) {
            return format.getInteger("bits-per-sample").coerceIn(8, 32)
        }
        if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
            return when (format.getInteger(MediaFormat.KEY_PCM_ENCODING)) {
                AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
                AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 32
                else -> 16
            }
        }
        return 16
    }

    private fun pcmEncodingLabel(encoding: Int): String = when (encoding) {
        AudioFormat.ENCODING_PCM_FLOAT -> "32-bit Float PCM"
        AudioFormat.ENCODING_PCM_32BIT -> "32-bit Int PCM"
        AudioFormat.ENCODING_PCM_24BIT_PACKED -> "24-bit Packed PCM"
        else -> "16-bit Int PCM"
    }

    private fun decodeBufferToFloats(buf: ByteBuffer, encoding: Int, byteSize: Int): FloatArray {
        return when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val count = byteSize / 4
                FloatArray(count) {
                    val f = buf.float
                    if (!f.isFinite() || abs(f) > 8.0f) 0f else f
                }
            }
            AudioFormat.ENCODING_PCM_32BIT -> {
                val count = byteSize / 4
                FloatArray(count) { buf.int / 2147483648.0f }
            }
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                val count = byteSize / 3
                FloatArray(count) {
                    val b0 = buf.get().toInt() and 0xFF
                    val b1 = buf.get().toInt() and 0xFF
                    val b2 = buf.get().toInt()
                    val v = (b2 shl 16) or (b1 shl 8) or b0
                    v / 8388608.0f
                }
            }
            else -> {
                val count = byteSize / 2
                FloatArray(count) { buf.short / 32768.0f }
            }
        }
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

    private fun streamExtraFormatTrack(
        mySession: Long,
        extraSource: ExtraFormatSource,
        initialPositionMs: Long,
        preferUsb: Boolean,
        sinks: ActiveSinks,
        onStarted: (Result<PlaybackStartInfo>) -> Unit,
    ): TrackSource? {
        val info = extraSource.info
        val sampleRate = info.sampleRateHz
        val channels = info.channels
        val bitDepth = info.bitDepth

        sourceSampleRate = sampleRate
        sourceBitDepth = bitDepth
        currentChannels = channels
        totalDurationMs = info.durationMs
        currentDecoderName = extraSource.decoderName
        currentOutEncodingLabel = if (info.isFloat) "32-bit Float PCM" else "$bitDepth-bit PCM"

        val canReuse = (sinks.openedUsb != null || sinks.openedDirect != null || sinks.openedTrack != null) &&
            sinks.hardwareRateHz == sampleRate &&
            sinks.hardwareBitDepth == bitDepth &&
            sinks.hardwareChannels == channels

        if (!canReuse) {
            sinks.closeAll()
            usbOutput = null
            directOutput = null
            audioTrackFallback = null
            val ok = openBestHardwareSink(sinks, sampleRate, bitDepth, channels, preferUsb)
            if (!ok) {
                extraSource.close()
                mainHandler.post {
                    if (sessionCounter.get() == mySession) {
                        onStarted(Result.failure(IllegalStateException("Could not open audio output for ${info.formatLabel}")))
                    }
                }
                return null
            }
        }

        keepAlive.setActive(sinks.openedUsb != null)
        dspEngine.configure(sampleRate.toDouble(), channels)
        dspEngine.reset()
        syncDspState()
        if (initialPositionMs > 0L) extraSource.seekToMs(initialPositionMs)

        mainHandler.post {
            if (sessionCounter.get() == mySession) {
                onStarted(
                    Result.success(
                        PlaybackStartInfo(
                            durationMs = totalDurationMs,
                            sampleRate = currentSampleRate,
                            bitDepth = currentBitDepth,
                            channels = currentChannels,
                            driver = activeDriverName,
                            endpoint = activeEndpointName,
                            bitPerfect = isBitPerfect,
                        )
                    )
                )
            }
        }
        updateSignalPath()

        val chunkFrames = 1024
        val floatBuf = FloatArray(chunkFrames * channels)
        var resampleScratch = FloatArray(0)
        var directScratch = ByteBuffer.allocateDirect(chunkFrames * channels * 4).order(ByteOrder.LITTLE_ENDIAN)
        var sawEos = false

        try {
            while (isSessionActive && !sawEos && sessionCounter.get() == mySession) {
                if (isPaused) {
                    keepAlive.setActive(false)
                    sinks.openedDirect?.pause()
                    runCatching { sinks.openedTrack?.pause() }
                    sinks.openedUsb?.setPaused(true)
                    emitSnapshot(force = true)
                    while (isPaused && isSessionActive && sessionCounter.get() == mySession) {
                        val pausedSeek = seekRequestedMs
                        if (pausedSeek >= 0L) {
                            seekRequestedMs = -1L
                            extraSource.seekToMs(pausedSeek)
                            dspEngine.reset()
                            sinks.openedDirect?.flush()
                            runCatching { sinks.openedTrack?.flush() }
                            sinks.openedUsb?.flush()
                            sinks.resampler?.reset()
                            currentPositionMs = pausedSeek
                            seekGenerationCounter.incrementAndGet()
                            emitSnapshot(force = true)
                        }
                        Thread.sleep(20)
                    }
                    if (isSessionActive && sessionCounter.get() == mySession) {
                        keepAlive.setActive(sinks.openedUsb != null)
                        sinks.openedDirect?.start()
                        runCatching { sinks.openedTrack?.play() }
                        sinks.openedUsb?.setPaused(false)
                        emitSnapshot(force = true)
                    }
                    continue
                }

                val seekTarget = seekRequestedMs
                if (seekTarget >= 0L) {
                    seekRequestedMs = -1L
                    extraSource.seekToMs(seekTarget)
                    dspEngine.reset()
                    sinks.openedDirect?.flush()
                    runCatching { sinks.openedTrack?.flush() }
                    sinks.openedUsb?.flush()
                    sinks.resampler?.reset()
                    currentPositionMs = seekTarget
                    seekGenerationCounter.incrementAndGet()
                    emitSnapshot(force = true)
                    continue
                }

                val framesRead = extraSource.readFloatFrames(floatBuf, chunkFrames)
                if (framesRead <= 0) {
                    sawEos = true
                    break
                }

                currentPositionMs = extraSource.positionMs
                emitSnapshot(force = false)

                val sampleCount = framesRead * channels
                val activeSamples = if (sampleCount == floatBuf.size) floatBuf else floatBuf.copyOf(sampleCount)
                xRayAnalyzer.feed(activeSamples, decoderHas24BitPrecision = bitDepth >= 24)
                if (dspEngine.isEngaged()) {
                    dspEngine.processFloat(activeSamples, framesRead, channels)
                }
                val gain = outputGain
                if (gain < 0.999f) ExclusivePcmGain.apply(activeSamples, gain)

                val activeUsb = sinks.openedUsb
                val activeDirect = sinks.openedDirect
                val activeTrack = sinks.openedTrack
                if (activeUsb != null) {
                    val byteLen = sampleCount * 4
                    if (directScratch.capacity() < byteLen) {
                        directScratch = ByteBuffer.allocateDirect(byteLen).order(ByteOrder.LITTLE_ENDIAN)
                    }
                    directScratch.clear()
                    directScratch.asFloatBuffer().put(activeSamples, 0, sampleCount)
                    directScratch.limit(byteLen)
                    activeUsb.writePcm(
                        buffer = directScratch,
                        pcmEncoding = AudioFormat.ENCODING_PCM_FLOAT,
                        byteSize = byteLen,
                        shouldContinue = { isSessionActive && !isPaused && seekRequestedMs < 0 && sessionCounter.get() == mySession },
                        floatDecoder = ::decodeBufferToFloats,
                    )
                } else if (activeDirect != null) {
                    val r = sinks.resampler
                    val outFloats: FloatArray
                    val outCount: Int
                    if (r != null) {
                        val maxOut = r.maxOutFrames(framesRead) * channels
                        if (resampleScratch.size < maxOut) resampleScratch = FloatArray(maxOut)
                        outCount = r.process(activeSamples, sampleCount, resampleScratch)
                        outFloats = resampleScratch
                    } else {
                        outFloats = activeSamples
                        outCount = sampleCount
                    }
                    val byteLen = outCount * 4
                    if (directScratch.capacity() < byteLen) {
                        directScratch = ByteBuffer.allocateDirect(byteLen).order(ByteOrder.LITTLE_ENDIAN)
                    }
                    directScratch.clear()
                    directScratch.asFloatBuffer().put(outFloats, 0, outCount)
                    directScratch.limit(byteLen)
                    while (directScratch.hasRemaining() && isSessionActive && !isPaused &&
                        seekRequestedMs < 0 && sessionCounter.get() == mySession) {
                        if (activeDirect.write(directScratch, InternalDirectStream.ENC_FLOAT, channels) <= 0) {
                            Thread.sleep(2)
                        }
                    }
                } else if (activeTrack != null) {
                    activeTrack.write(activeSamples, 0, sampleCount, AudioTrack.WRITE_BLOCKING)
                }
            }
        } finally {
            extraSource.close()
        }

        if (sawEos && isSessionActive && sessionCounter.get() == mySession) {
            nextTrackSlot.getAndSet(null)?.let { return it }
            playbackCompleted = true
            isSessionActive = false
            emitSnapshot(force = true)
            val doneCb = completionCallback.get()
            mainHandler.post {
                if (sessionCounter.get() == mySession) runCatching { doneCb?.invoke() }
            }
        }
        return null
    }
}
