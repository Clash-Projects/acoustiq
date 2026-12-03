package com.clashprojects.acoustiq.playback

import android.content.Context
import android.util.Log
import com.clashprojects.acoustiq.NativeAudioEngine
import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.LibraryRepository
import com.clashprojects.acoustiq.library.LibraryWatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Application-scoped playback coordinator bridging [LibraryRepository], [LibraryWatcher],
 * [UsbDacMonitor], [QueueManager], [QueuePreferences], [AudioFocusController], [NativeAudioEngine],
 * and [PlaybackService].
 */
class PlaybackController private constructor(context: Context) {

    companion object {
        private const val TAG = "PlaybackController"
        private const val POSITION_SAVE_INTERVAL_MS = 5000L

        @Volatile
        private var instance: PlaybackController? = null

        fun getInstance(context: Context): PlaybackController {
            return instance ?: synchronized(this) {
                instance ?: PlaybackController(context).also { instance = it }
            }
        }
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val libraryRepository = LibraryRepository.getInstance(appContext)
    val usbDacMonitor = UsbDacMonitor(appContext)
    val audioEngine = NativeAudioEngine(appContext, usbDacMonitor)
    val queueManager = QueueManager()
    private val queuePreferences = QueuePreferences(appContext)
    private val libraryWatcher = LibraryWatcher(appContext, libraryRepository)

    val activeOutput: StateFlow<ActiveAudioOutput> = usbDacMonitor.activeOutput
    val queueState: StateFlow<QueueState> = queueManager.state
    val snapshot: StateFlow<NativeAudioEngine.PlaybackSnapshot> = audioEngine.snapshotFlow
    val signalPath: StateFlow<SignalPathReport> = audioEngine.signalPathFlow
    val xRayMetrics: StateFlow<AudioXRayMetrics> = audioEngine.xRayMetricsFlow

    private val _currentTrack = MutableStateFlow<AudioTrack?>(null)
    val currentTrack: StateFlow<AudioTrack?> = _currentTrack.asStateFlow()

    private val _pendingRestorePositionMs = MutableStateFlow(0L)
    val pendingRestorePositionMs: StateFlow<Long> = _pendingRestorePositionMs.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val audioFocus = AudioFocusController(
        context = appContext,
        onResumeFromTransientLoss = { resumePlayback() },
        onPause = { permanent -> pausePlayback(fromUser = permanent) },
        onDuckGainChanged = { gain -> audioEngine.setOutputGain(gain) },
    )

    @Volatile
    private var hasAttemptedRestore = false
    private var periodicSaveJob: Job? = null

    init {
        audioEngine.startMonitoring()
        libraryWatcher.start()
        observeQueueRestore()
        observePlaybackPersistence()
    }

    private fun observeQueueRestore() {
        scope.launch {
            libraryRepository.tracks.collect { tracks ->
                if (hasAttemptedRestore || tracks.isEmpty()) return@collect
                hasAttemptedRestore = true
                restoreSavedQueue(tracks)
            }
        }
    }

    private fun observePlaybackPersistence() {
        scope.launch {
            snapshot.collect { snap ->
                if (snap.isPlaying && periodicSaveJob?.isActive != true) {
                    periodicSaveJob = launch {
                        while (isActive && audioEngine.getPlaybackSnapshot().isPlaying) {
                            delay(POSITION_SAVE_INTERVAL_MS)
                            persistQueueState()
                        }
                    }
                } else if (!snap.isPlaying) {
                    periodicSaveJob?.cancel()
                    periodicSaveJob = null
                }
            }
        }
    }

    private suspend fun restoreSavedQueue(libraryTracks: List<AudioTrack>) {
        val saved = runCatching { queuePreferences.load() }.getOrNull() ?: return
        val byId = libraryTracks.associateBy { it.id }
        val restoredItems = saved.trackIds.mapNotNull { byId[it] }
        if (restoredItems.isEmpty()) return

        val safeIndex = saved.currentIndex.coerceIn(0, restoredItems.lastIndex)
        val restoredTrack = queueManager.setQueue(
            tracks = restoredItems,
            startIndex = safeIndex,
            shuffle = saved.shuffleEnabled,
            repeatMode = saved.repeatMode,
        )
        _currentTrack.value = restoredTrack
        _pendingRestorePositionMs.value = saved.positionMs.coerceAtLeast(0L)
        Log.i(TAG, "Restored queue: ${restoredItems.size} tracks, index=$safeIndex, pos=${saved.positionMs}ms")
    }

    fun playAll(tracks: List<AudioTrack>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        val currentRepeat = queueManager.state.value.repeatMode
        val track = queueManager.setQueue(
            tracks = tracks,
            startIndex = startIndex,
            shuffle = shuffle,
            repeatMode = currentRepeat,
        ) ?: return
        _pendingRestorePositionMs.value = 0L
        startTrackInternal(track, initialPositionMs = 0L)
    }

    fun playSampleFromLibrary() {
        val current = queueManager.state.value.currentTrack
        if (current != null) {
            val pos = _pendingRestorePositionMs.value
            startTrackInternal(current, initialPositionMs = pos)
            return
        }
        scope.launch {
            val libraryTracks = libraryRepository.tracks.first()
            if (libraryTracks.isEmpty()) {
                _lastError.value = "No indexed audio tracks yet. Run Scan Library first."
                return@launch
            }
            playAll(libraryTracks, startIndex = 0)
        }
    }

    fun togglePlayPause() {
        val snap = audioEngine.getPlaybackSnapshot()
        when {
            snap.isPaused -> resumePlayback()
            snap.isPlaying -> pausePlayback(fromUser = true)
            else -> playSampleFromLibrary()
        }
    }

    fun pausePlayback(fromUser: Boolean = true) {
        if (fromUser) {
            audioFocus.clearTransientPauseFlag()
        }
        audioEngine.pausePlayback()
        persistQueueStateAsync()
        if (fromUser) {
            audioFocus.abandonFocus()
        }
    }

    fun resumePlayback() {
        if (!audioFocus.requestFocus()) {
            _lastError.value = "Audio focus denied by system"
            return
        }
        PlaybackService.startForegroundService(appContext)
        val snap = audioEngine.getPlaybackSnapshot()
        if (snap.isPaused) {
            audioEngine.resumePlayback()
        } else {
            val track = queueManager.state.value.currentTrack
            if (track != null) {
                startTrackInternal(track, initialPositionMs = _pendingRestorePositionMs.value)
            } else {
                playSampleFromLibrary()
            }
        }
    }

    fun skipNext(userSkipped: Boolean = true) {
        val nextTrack = queueManager.next(userSkipped = userSkipped)
        if (nextTrack == null) {
            audioEngine.stopPlayback()
            audioFocus.abandonFocus()
            _pendingRestorePositionMs.value = 0L
            persistQueueStateAsync(positionOverrideMs = 0L)
            return
        }
        _pendingRestorePositionMs.value = 0L
        startTrackInternal(nextTrack, initialPositionMs = 0L)
    }

    fun skipPrevious() {
        val pos = audioEngine.getPlaybackSnapshot().positionMs
            .takeIf { it > 0L } ?: _pendingRestorePositionMs.value
        val (prevTrack, rewindOnly) = queueManager.previous(positionMs = pos)
        if (rewindOnly && audioEngine.getPlaybackSnapshot().let { it.isPlaying || it.isPaused }) {
            seekTo(0L)
            return
        }
        if (prevTrack == null) return
        _pendingRestorePositionMs.value = 0L
        startTrackInternal(prevTrack, initialPositionMs = 0L)
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        val snap = audioEngine.getPlaybackSnapshot()
        if (snap.isPlaying || snap.isPaused) {
            audioEngine.seekTo(clamped)
        } else {
            _pendingRestorePositionMs.value = clamped
        }
        persistQueueStateAsync(positionOverrideMs = clamped)
    }

    fun toggleShuffle() {
        queueManager.toggleShuffle()
        scheduleGaplessNext()
        persistQueueStateAsync()
    }

    fun cycleRepeatMode(): RepeatMode {
        val mode = queueManager.cycleRepeatMode()
        scheduleGaplessNext()
        persistQueueStateAsync()
        return mode
    }

    fun enqueueNext(track: AudioTrack) {
        queueManager.enqueueNext(track)
        scheduleGaplessNext()
        persistQueueStateAsync()
    }

    fun enqueueEnd(track: AudioTrack) {
        queueManager.enqueueEnd(track)
        scheduleGaplessNext()
        persistQueueStateAsync()
    }

    fun stopPlayback() {
        val pos = audioEngine.getPlaybackSnapshot().positionMs
        _pendingRestorePositionMs.value = pos
        persistQueueStateAsync(positionOverrideMs = pos)
        audioEngine.setNextTrack(null, null)
        audioEngine.stopPlayback()
        audioFocus.abandonFocus()
    }

    fun clearSession() {
        stopPlayback()
        _pendingRestorePositionMs.value = 0L
        _currentTrack.value = null
    }

    private fun startTrackInternal(track: AudioTrack, initialPositionMs: Long) {
        _lastError.value = null
        _currentTrack.value = track
        if (!audioFocus.requestFocus()) {
            _lastError.value = "Audio focus denied by system"
            return
        }
        PlaybackService.startForegroundService(appContext)
        _pendingRestorePositionMs.value = 0L
        audioEngine.startPlayback(
            source = track.toTrackSource(),
            initialPositionMs = initialPositionMs,
            preferUsb = true,
            onStarted = { result ->
                result.onFailure { err ->
                    _lastError.value = err.message ?: "Playback failed"
                }
                scheduleGaplessNext()
                persistQueueStateAsync()
            },
            onCompleted = {
                scope.launch {
                    handleNaturalCompletion()
                }
            },
        )
    }

    private fun handleNaturalCompletion() {
        val next = queueManager.next(userSkipped = false)
        if (next != null) {
            startTrackInternal(next, initialPositionMs = 0L)
        } else {
            audioEngine.stopPlayback()
            audioFocus.abandonFocus()
            _pendingRestorePositionMs.value = 0L
            persistQueueStateAsync(positionOverrideMs = 0L)
        }
    }

    private fun scheduleGaplessNext() {
        val preview = queueManager.state.value.nextTrackPreview()
        audioEngine.setNextTrack(preview?.toTrackSource()) { _ ->
            scope.launch {
                val advanced = queueManager.next(userSkipped = false)
                if (advanced != null) {
                    _currentTrack.value = advanced
                    scheduleGaplessNext()
                    persistQueueStateAsync(positionOverrideMs = 0L)
                }
            }
        }
    }

    private fun persistQueueStateAsync(positionOverrideMs: Long? = null) {
        scope.launch {
            persistQueueState(positionOverrideMs)
        }
    }

    private suspend fun persistQueueState(positionOverrideMs: Long? = null) {
        val q = queueManager.state.value
        if (q.items.isEmpty()) return
        val snap = audioEngine.getPlaybackSnapshot()
        val pos = positionOverrideMs
            ?: if (snap.isPlaying || snap.isPaused) snap.positionMs else _pendingRestorePositionMs.value

        runCatching {
            queuePreferences.save(
                PersistedQueueSnapshot(
                    trackIds = q.items.map { it.id },
                    currentIndex = q.currentIndex.coerceIn(0, q.items.lastIndex),
                    positionMs = pos.coerceAtLeast(0L),
                    shuffleEnabled = q.shuffleEnabled,
                    repeatMode = q.repeatMode,
                )
            )
        }
    }

    private fun AudioTrack.toTrackSource(): NativeAudioEngine.TrackSource =
        NativeAudioEngine.TrackSource(
            uri = uri,
            filePath = filePath,
            formatLabel = format.label,
            isLossless = format in setOf(AudioFormat.FLAC, AudioFormat.ALAC, AudioFormat.WAV, AudioFormat.AIFF),
            isAuditUpscaledSuspect = false,
            trackId = id,
        )
}
