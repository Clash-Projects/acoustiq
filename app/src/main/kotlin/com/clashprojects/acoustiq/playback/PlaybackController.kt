package com.clashprojects.acoustiq.playback

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import com.clashprojects.acoustiq.NativeAudioEngine
import com.clashprojects.acoustiq.dsp.DspPreferences
import com.clashprojects.acoustiq.dsp.DspPreferencesState
import com.clashprojects.acoustiq.forensics.AuditRepository
import com.clashprojects.acoustiq.forensics.DuplicateRepository
import com.clashprojects.acoustiq.forensics.InspectRepository
import com.clashprojects.acoustiq.settings.AppSettingsPreferences
import com.clashprojects.acoustiq.updater.UpdateRepository
import com.clashprojects.acoustiq.library.AudioFormat
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.library.LibraryCatalog
import com.clashprojects.acoustiq.library.LibraryRepository
import com.clashprojects.acoustiq.library.LibraryWatcher
import com.clashprojects.acoustiq.network.NetworkEntry
import com.clashprojects.acoustiq.network.NetworkShareConfig
import com.clashprojects.acoustiq.network.NetworkShareManager
import com.clashprojects.acoustiq.network.NetworkSharePaths
import com.clashprojects.acoustiq.network.OfflineSaver
import com.clashprojects.acoustiq.online.OnlineMediaCoordinator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Application-scoped playback coordinator bridging [LibraryRepository], [LibraryWatcher],
 * [UsbDacMonitor], [QueueManager], [QueuePreferences], [AudioFocusController], [NativeAudioEngine],
 * and [PlaybackService].
 */
class PlaybackController private constructor(context: Context) {

    companion object {
        private const val TAG = "PlaybackController"
        private const val POSITION_SAVE_INTERVAL_MS = 5000L

        // Every write makes the whole library list reload, so it happens less often than the position save.
        private const val STATS_SAVE_INTERVAL_MS = 30_000L
        private const val COUNTED_PLAY_MS = 30_000L
        private const val SKIP_THRESHOLD_MS = 20_000L
        private const val MAX_CONSECUTIVE_FAILURES = 4
        private const val QUEUE_RESTORE_WAIT_MS = 3_000L
        const val SLEEP_FADE_WINDOW_MS = 4_000L

        internal fun computeSleepFadeGain(remainingMs: Long, fadeWindowMs: Long = SLEEP_FADE_WINDOW_MS): Float {
            if (fadeWindowMs <= 0L) return 1.0f
            return (remainingMs.toFloat() / fadeWindowMs.toFloat()).coerceIn(0.05f, 1.0f)
        }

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
    val inspectRepository = InspectRepository(appContext)
    val auditRepository = AuditRepository(appContext, inspectRepository)
    val duplicateRepository = DuplicateRepository()
    val appSettings = AppSettingsPreferences(appContext)
    val dspPreferences = DspPreferences(appContext)
    val dspState: StateFlow<DspPreferencesState> = dspPreferences.state
    val networkShares = NetworkShareManager(appContext)
    val updateRepository = UpdateRepository(appContext)
    val usbDacMonitor = UsbDacMonitor(appContext)
    val audioEngine = NativeAudioEngine(appContext, usbDacMonitor)
    val queueManager = QueueManager()
    private val queuePreferences = QueuePreferences(appContext)
    private val libraryWatcher = LibraryWatcher(appContext, libraryRepository)

    /** The library without excluded folders, grouped and ranked. Shared by the app and by media browsers. */
    val catalog: StateFlow<LibraryCatalog> = combine(
        libraryRepository.tracks,
        appSettings.state.map { it.excludedFolders }.distinctUntilChanged(),
    ) { tracks, excluded ->
        if (excluded.isEmpty()) tracks
        else tracks.filterNot { AppSettingsPreferences.isPathExcluded(it.filePath, excluded) }
    }
        .map { tracks -> LibraryCatalog.build(tracks, previous = latestCatalog()) }
        .flowOn(Dispatchers.Default)
        // Nothing to group while no screen or car is looking, such as during playback with the screen off.
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), LibraryCatalog.EMPTY)

    private fun latestCatalog(): LibraryCatalog = catalog.value

    val activeOutput: StateFlow<ActiveAudioOutput> = usbDacMonitor.activeOutput
    val availableOutputs: StateFlow<List<OutputDeviceOption>> = usbDacMonitor.availableOutputs
    val queueState: StateFlow<QueueState> = queueManager.state
    val snapshot: StateFlow<NativeAudioEngine.PlaybackSnapshot> = audioEngine.snapshotFlow
    val signalPath: StateFlow<SignalPathReport> = audioEngine.signalPathFlow
    val xRayMetrics: StateFlow<AudioXRayMetrics> = audioEngine.xRayMetricsFlow

    private val _lyricsOffsetMs = MutableStateFlow(0L)
    val lyricsOffsetMs: StateFlow<Long> = _lyricsOffsetMs.asStateFlow()

    private val _currentTrack = MutableStateFlow<AudioTrack?>(null)
    val currentTrack: StateFlow<AudioTrack?> = _currentTrack.asStateFlow()

    // Main thread only, like everything else that touches the listening stats.
    private val listenClock = ListenClock(SystemClock::elapsedRealtime)
    private var currentPlayCountIncremented = false
    private var consecutiveFailures = 0

    private val _pendingRestorePositionMs = MutableStateFlow(0L)
    val pendingRestorePositionMs: StateFlow<Long> = _pendingRestorePositionMs.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    data class SleepTimerState(
        val isActive: Boolean = false,
        val endOfTrack: Boolean = false,
        val remainingMs: Long = 0L,
        val durationMs: Long = 0L,
    )

    private val _sleepTimer = MutableStateFlow(SleepTimerState())
    val sleepTimer: StateFlow<SleepTimerState> = _sleepTimer.asStateFlow()
    private var sleepTimerJob: Job? = null

    private val audioFocus = AudioFocusController(
        context = appContext,
        onResumeFromTransientLoss = { resumePlayback() },
        onPause = { permanent -> pausePlayback(fromUser = permanent) },
        onDuckGainChanged = { gain -> audioEngine.setOutputGain(gain) },
    )

    @Volatile
    private var hasAttemptedRestore = false
    private val queueRestored = CompletableDeferred<Unit>()
    private var periodicSaveJob: Job? = null
    private val resolvedDurationCache = ConcurrentHashMap<Long, Long>()
    // Tracks active network origin labels (e.g. "Network (WebDAV)") by synthetic track id so Signal Path stays honest.
    private val networkOriginByTrackId = ConcurrentHashMap<Long, String>()
    private val networkDisplayNameByTrackId = ConcurrentHashMap<Long, String>()
    private val _savedFilesRevision = MutableStateFlow(0)
    val savedFilesRevision: StateFlow<Int> = _savedFilesRevision.asStateFlow()

    fun notifySavedFilesChanged() {
        _savedFilesRevision.value += 1
    }

    init {
        audioEngine.startMonitoring()
        scope.launch {
            appSettings.state.collect { s ->
                audioEngine.usbHardwareVolumeEnabled = s.hardwareVolumeKeysEnabled
                audioEngine.usbDirectEnabled = s.usbDirectEnabled
                audioEngine.pauseWhenUnplugged = s.pauseWhenUnplugged
                if (s.autoWatchFolders) libraryWatcher.start() else libraryWatcher.stop()
            }
        }
        observeDspSettings()
        observeQueueRestore()
        observePlaybackPersistence()
        observeOnlineAutoFetch()
    }

    private fun observeOnlineAutoFetch() {
        scope.launch {
            currentTrack
                .filterNotNull()
                .distinctUntilChangedBy { it.id }
                .collect { track ->
                    OnlineMediaCoordinator.autoFetchForTrackIfAllowed(
                        context = appContext,
                        track = track,
                        settings = appSettings.state.value,
                    )
                }
        }
    }

    private fun observeDspSettings() {
        scope.launch {
            dspPreferences.state.collect { state ->
                audioEngine.updateDspSettings(state)
            }
        }
    }

    private fun observeQueueRestore() {
        scope.launch {
            libraryRepository.tracks.collect { tracks ->
                if (queueManager.state.value.items.isNotEmpty()) {
                    queueManager.refreshTracks(tracks.associateBy { it.id })
                }
                val activeId = _currentTrack.value?.id
                if (activeId != null) {
                    val refreshed = tracks.firstOrNull { it.id == activeId }
                    if (refreshed != null) {
                        val withCachedDur = applyCachedDuration(refreshed)
                        if (withCachedDur != _currentTrack.value) {
                            _currentTrack.value = withCachedDur
                            if (withCachedDur.durationMs <= 0L) {
                                resolveDurationAsync(withCachedDur)
                            }
                        }
                    }
                }
                if (hasAttemptedRestore || tracks.isEmpty()) return@collect
                hasAttemptedRestore = true
                if (appSettings.state.value.restoreQueueOnOpen) restoreSavedQueue(tracks)
                queueRestored.complete(Unit)
            }
        }
    }

    private fun observePlaybackPersistence() {
        scope.launch {
            snapshot.collect { snap ->
                listenClock.setPlaying(snap.isPlaying)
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
        if (restoredTrack != null) {
            publishCurrentTrack(restoredTrack)
        } else {
            _currentTrack.value = null
        }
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

    /** Plays an audio file handed over by another app. */
    fun playExternal(uri: Uri) {
        scope.launch {
            val library = libraryRepository.tracks.first()
            val track = withContext(Dispatchers.IO) {
                val opened = inspectRepository.buildTrackFromUri(uri)
                findInLibrary(opened, inspectRepository.fileNameOf(uri), library) ?: opened.withTagsFrom(appContext, uri)
            }
            // Otherwise the restore would put the old queue over this track a moment later.
            if (library.isNotEmpty()) withTimeoutOrNull(QUEUE_RESTORE_WAIT_MS) { queueRestored.await() }
            playAll(listOf(track))
        }
    }

    /** Downloads a network track (or plays the saved library copy if already in Music/AcoustiQ). */
    suspend fun playNetworkTrack(
        config: NetworkShareConfig,
        entry: NetworkEntry,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
    ): Result<AudioTrack> {
        findSavedLibraryTrack(entry.displayName)?.let { saved ->
            playAll(listOf(saved))
            return Result.success(saved)
        }
        return fetchNetworkTrack(config, entry, onProgress).onSuccess { track ->
            networkOriginByTrackId[track.id] = config.type.signalOriginLabel
            networkDisplayNameByTrackId[track.id] = entry.displayName
            playAll(listOf(track))
        }
    }

    /** Caches (or reuses saved library copy of) a network track and adds it to the queue. */
    suspend fun enqueueNetworkTrack(
        config: NetworkShareConfig,
        entry: NetworkEntry,
        playNext: Boolean,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
    ): Result<AudioTrack> {
        val existing = findSavedLibraryTrack(entry.displayName)
        val result = if (existing != null) {
            Result.success(existing)
        } else {
            fetchNetworkTrack(config, entry, onProgress).onSuccess { track ->
                networkOriginByTrackId[track.id] = config.type.signalOriginLabel
                networkDisplayNameByTrackId[track.id] = entry.displayName
            }
        }
        return result.onSuccess { track ->
            if (playNext) enqueueNext(track) else enqueueEnd(track)
        }
    }

    /** Saves a network track permanently into Music/AcoustiQ and promotes any matching playing track. */
    suspend fun saveNetworkTrackOffline(
        config: NetworkShareConfig,
        entry: NetworkEntry,
        rescanAfter: Boolean = true,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
    ): Result<OfflineSaver.SaveResult> {
        val currentPath = _currentTrack.value?.filePath
        val cached = networkShares.downloadTrack(
            config = config,
            entry = entry,
            protectPath = currentPath,
            onProgress = onProgress,
        )
        return cached.fold(
            onSuccess = { file ->
                OfflineSaver.saveFile(
                    context = appContext,
                    sourceFile = file,
                    displayName = entry.displayName,
                    expectedSizeBytes = entry.sizeBytes,
                ).onSuccess { result ->
                    if (rescanAfter) {
                        libraryRepository.scanNow()
                        notifySavedFilesChanged()
                        promoteMatchingTempTrack(
                            expectedTempFilePath = file.absolutePath,
                            savedFileName = result.fileName,
                        )
                    }
                }
            },
            onFailure = { Result.failure(it) },
        )
    }

    /** Saves an already-cached playing network track straight to Music/AcoustiQ and unlocks library actions. */
    suspend fun saveCachedTrackOffline(track: AudioTrack): Result<OfflineSaver.SaveResult> {
        val localFile = java.io.File(track.filePath)
        val fallbackName = networkDisplayNameByTrackId[track.id]
            ?: "${track.title}.${NetworkSharePaths.extensionOf(track.filePath).ifEmpty { "audio" }}"
        return OfflineSaver.saveFile(
            context = appContext,
            sourceFile = localFile,
            displayName = fallbackName,
            expectedSizeBytes = track.fileSizeBytes,
        ).onSuccess { result ->
            libraryRepository.scanNow()
            notifySavedFilesChanged()
            promoteMatchingTempTrack(
                expectedTempFilePath = localFile.absolutePath,
                savedFileName = result.fileName,
                explicitOldId = track.id,
            )
        }
    }

    /** Looks up a real indexed track inside Music/AcoustiQ matching [rawDisplayName]. */
    suspend fun findSavedLibraryTrack(rawDisplayName: String): AudioTrack? {
        val safeName = OfflineSaver.sanitizeFileName(rawDisplayName).lowercase(java.util.Locale.ROOT)
        val suffix = "/${OfflineSaver.SUBFOLDER_NAME.lowercase(java.util.Locale.ROOT)}/$safeName"
        return libraryRepository.tracks.first().firstOrNull { track ->
            track.filePath.replace('\\', '/').lowercase(java.util.Locale.ROOT).endsWith(suffix)
        }
    }

    suspend fun promoteMatchingTempTrack(
        expectedTempFilePath: String? = null,
        savedFileName: String,
        explicitOldId: Long? = null,
    ) {
        val saved = findSavedLibraryTrack(savedFileName) ?: return
        val current = _currentTrack.value
        val oldId = explicitOldId
            ?: current?.takeIf {
                isTemporaryNetworkTrack(it) &&
                    (expectedTempFilePath == null || it.filePath == expectedTempFilePath)
            }?.id
            ?: queueManager.state.value.items.firstOrNull {
                isTemporaryNetworkTrack(it) &&
                    (expectedTempFilePath == null || it.filePath == expectedTempFilePath)
            }?.id
            ?: return
        networkOriginByTrackId.remove(oldId)
        networkDisplayNameByTrackId.remove(oldId)
        queueManager.replaceTrack(oldId, saved)
        if (current?.id == oldId) {
            _currentTrack.value = saved
            audioEngine.clearSourceOrigin()
        }
    }

    /** Downloads a network track into the bounded local cache and opens it in Inspect -> Track. */
    suspend fun cacheNetworkTrackForInspect(
        config: NetworkShareConfig,
        entry: NetworkEntry,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
    ): Result<AudioTrack> = fetchNetworkTrack(config, entry, onProgress)

    private suspend fun fetchNetworkTrack(
        config: NetworkShareConfig,
        entry: NetworkEntry,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)?,
    ): Result<AudioTrack> {
        val currentPath = _currentTrack.value?.filePath
        return networkShares.downloadTrack(
            config = config,
            entry = entry,
            protectPath = currentPath,
            onProgress = onProgress,
        ).map { cachedFile ->
            val fileUri = Uri.fromFile(cachedFile)
            withContext(Dispatchers.IO) {
                val base = inspectRepository.buildTrackFromUri(fileUri).withTagsFrom(appContext, fileUri)
                val syntheticId = -((cachedFile.absolutePath.hashCode().toLong() and 0x7FFF_FFFFL) + 1L)
                base.copy(
                    id = syntheticId,
                    filePath = cachedFile.absolutePath,
                    uri = fileUri.toString(),
                    title = base.title.ifBlank { NetworkSharePaths.displayTitleWithoutExtension(entry.displayName) },
                )
            }
        }
    }

    fun clearNetworkPlaybackCache(): Long {
        val activeFile = _currentTrack.value?.takeIf { networkOriginByTrackId.containsKey(it.id) }?.filePath
        return networkShares.clearCache(protectPath = activeFile)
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
            // A widget or headset can press play before the saved queue is back, and must not replace it.
            withTimeoutOrNull(QUEUE_RESTORE_WAIT_MS) { queueRestored.await() }
            val restored = queueManager.state.value.currentTrack
            if (restored != null) {
                startTrackInternal(restored, initialPositionMs = _pendingRestorePositionMs.value)
            } else {
                playAll(libraryTracks, startIndex = 0)
            }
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
        flushListenStats()
        audioEngine.pausePlayback()
        if (_sleepTimer.value.isActive && !_sleepTimer.value.endOfTrack) {
            // Restore unity gain so resuming after a manual pause is never stuck quiet
            audioEngine.setOutputGain(1.0f)
        }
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
        if (userSkipped) {
            val active = _currentTrack.value
            val pos = audioEngine.getPlaybackSnapshot().positionMs
            if (active != null && pos in 1L until SKIP_THRESHOLD_MS) {
                scope.launch { libraryRepository.recordTrackSkip(active.id) }
            }
        }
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

    fun jumpToQueueIndex(index: Int) {
        val track = queueManager.jumpToIndex(index) ?: return
        _pendingRestorePositionMs.value = 0L
        startTrackInternal(track, initialPositionMs = 0L)
    }

    fun moveQueueTrack(fromIndex: Int, toIndex: Int) {
        queueManager.moveTrack(fromIndex, toIndex)
        scheduleGaplessNext()
        persistQueueStateAsync()
    }

    fun removeQueueTrackAt(index: Int) {
        val prevCurrent = queueManager.state.value.currentIndex
        val nextTrack = queueManager.removeTrackAt(index)
        if (nextTrack == null) {
            clearSession()
            return
        }
        if (index == prevCurrent) {
            _pendingRestorePositionMs.value = 0L
            startTrackInternal(nextTrack, initialPositionMs = 0L)
        } else {
            scheduleGaplessNext()
            persistQueueStateAsync()
        }
    }

    fun setLyricsOffsetMs(offsetMs: Long) {
        _lyricsOffsetMs.value = offsetMs.coerceIn(-5000L, 5000L)
    }

    fun adjustLyricsOffsetMs(deltaMs: Long) {
        setLyricsOffsetMs(_lyricsOffsetMs.value + deltaMs)
    }

    fun refreshAudioOutputs() {
        usbDacMonitor.refresh()
    }

    /** Routes physical volume keys directly to USB DAC gain while USB Direct is active. */
    fun handleHardwareVolumeKey(direction: Int): Boolean {
        val enabled = appSettings.state.value.hardwareVolumeKeysEnabled
        audioEngine.usbHardwareVolumeEnabled = enabled
        if (!enabled) return false
        return audioEngine.adjustUsbVolumeByStep(direction)
    }

    fun startSleepTimer(durationMs: Long) {
        if (durationMs <= 0L) {
            cancelSleepTimer()
            return
        }
        sleepTimerJob?.cancel()
        audioEngine.setOutputGain(1.0f)
        val deadlineMs = SystemClock.elapsedRealtime() + durationMs
        _sleepTimer.value = SleepTimerState(
            isActive = true,
            endOfTrack = false,
            remainingMs = durationMs,
            durationMs = durationMs,
        )
        scheduleGaplessNext()
        sleepTimerJob = scope.launch {
            while (isActive) {
                val remaining = (deadlineMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                _sleepTimer.value = SleepTimerState(
                    isActive = true,
                    endOfTrack = false,
                    remainingMs = remaining,
                    durationMs = durationMs,
                )
                if (remaining <= 0L) {
                    pausePlayback(fromUser = true)
                    audioEngine.setOutputGain(1.0f)
                    _sleepTimer.value = SleepTimerState()
                    break
                }
                if (remaining <= SLEEP_FADE_WINDOW_MS && audioEngine.getPlaybackSnapshot().isPlaying) {
                    audioEngine.setOutputGain(computeSleepFadeGain(remaining))
                    delay(120L)
                } else {
                    delay(250L)
                }
            }
        }
    }

    fun startSleepAfterTrack() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        audioEngine.setOutputGain(1.0f)
        _sleepTimer.value = SleepTimerState(isActive = true, endOfTrack = true)
        // Clear gapless pre-queue so playback stops cleanly when the active track finishes
        audioEngine.setNextTrack(null, null)
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        audioEngine.setOutputGain(1.0f)
        _sleepTimer.value = SleepTimerState()
        scheduleGaplessNext()
    }

    fun isTemporaryNetworkTrack(track: AudioTrack): Boolean =
        NetworkSharePaths.isTemporaryTrackId(track.id) || networkOriginByTrackId.containsKey(track.id)

    fun toggleLikeTrack(track: AudioTrack) {
        if (isTemporaryNetworkTrack(track)) {
            _lastError.value = "Network tracks are not saved in your library yet"
            return
        }
        val targetLiked = !track.isLiked
        queueManager.updateTrackLiked(track.id, targetLiked)
        if (_currentTrack.value?.id == track.id) {
            _currentTrack.value = track.copy(isLiked = targetLiked)
        }
        scope.launch {
            libraryRepository.setTrackLiked(track.id, targetLiked)
        }
    }

    fun toggleLikeCurrentTrack() {
        val track = _currentTrack.value ?: return
        toggleLikeTrack(track)
    }

    fun deleteTrack(track: AudioTrack, onResult: (Boolean) -> Unit = {}) {
        scope.launch {
            onResult(deleteTrackAsync(track))
        }
    }

    suspend fun deleteTrackAsync(track: AudioTrack): Boolean {
        if (isTemporaryNetworkTrack(track)) {
            _lastError.value = "Clear temporary copies in Settings > Storage"
            return false
        }
        val q = queueManager.state.value
        val idxInQueue = q.items.indexOfFirst { it.id == track.id }
        if (idxInQueue >= 0) {
            removeQueueTrackAt(idxInQueue)
        }
        return libraryRepository.deleteTrackFromLibrary(track)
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

    private fun flushListenStats(forcePlayCount: Boolean = false, atLeastMs: Long = 0L) {
        val track = _currentTrack.value ?: return
        if (track.id < 0L || networkOriginByTrackId.containsKey(track.id)) return
        val delta = listenClock.takeUnreported(atLeastMs)
        val shouldCount = !currentPlayCountIncremented &&
            (forcePlayCount || listenClock.trackTotalMs >= COUNTED_PLAY_MS)
        if (shouldCount) currentPlayCountIncremented = true
        if (delta > 0L || shouldCount) {
            scope.launch {
                libraryRepository.recordListenStats(
                    trackId = track.id,
                    deltaMs = delta,
                    incrementPlayCount = shouldCount,
                )
            }
        }
    }

    /** Closes the stats of the track that was playing and starts counting for the next one. */
    private fun beginListenStats() {
        flushListenStats()
        listenClock.startTrack()
        currentPlayCountIncremented = false
    }

    private fun startTrackInternal(track: AudioTrack, initialPositionMs: Long) {
        beginListenStats()
        if (consecutiveFailures == 0) _lastError.value = null
        publishCurrentTrack(track)
        if (!audioFocus.requestFocus()) {
            _lastError.value = "Audio focus denied by system"
            return
        }
        PlaybackService.startForegroundService(appContext)
        _pendingRestorePositionMs.value = 0L
        audioEngine.startPlayback(
            source = track.toTrackSource(),
            initialPositionMs = initialPositionMs,
            onStarted = { result ->
                result.onSuccess {
                    consecutiveFailures = 0
                    scheduleGaplessNext()
                    persistQueueStateAsync()
                }.onFailure(::handlePlaybackFailure)
            },
            onCompleted = {
                scope.launch {
                    handleNaturalCompletion()
                }
            },
        )
    }

    /** Reports a track that would not play and moves on, but stops when several fail in a row. */
    private fun handlePlaybackFailure(error: Throwable) {
        val title = _currentTrack.value?.title
        Log.w(TAG, "Playback failed", error)
        _lastError.value = if (title != null) "Could not play $title" else "Playback failed"
        consecutiveFailures++
        val next = if (consecutiveFailures < MAX_CONSECUTIVE_FAILURES) queueManager.next(userSkipped = true) else null
        if (next != null) {
            startTrackInternal(next, initialPositionMs = 0L)
        } else {
            consecutiveFailures = 0
            stopPlayback()
        }
    }

    fun clearLastError() {
        _lastError.value = null
    }

    private fun handleNaturalCompletion() {
        flushListenStats(forcePlayCount = true)
        if (_sleepTimer.value.endOfTrack) {
            _sleepTimer.value = SleepTimerState()
            audioEngine.setOutputGain(1.0f)
            audioEngine.stopPlayback()
            audioFocus.abandonFocus()
            _pendingRestorePositionMs.value = 0L
            persistQueueStateAsync(positionOverrideMs = 0L)
            return
        }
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
        if (_sleepTimer.value.endOfTrack) {
            audioEngine.setNextTrack(null, null)
            return
        }
        val preview = queueManager.state.value.nextTrackPreview()
        audioEngine.setNextTrack(preview?.toTrackSource()) { _ ->
            scope.launch {
                flushListenStats(forcePlayCount = true)
                val advanced = queueManager.next(userSkipped = false)
                if (advanced != null) {
                    beginListenStats()
                    publishCurrentTrack(advanced)
                    scheduleGaplessNext()
                    persistQueueStateAsync(positionOverrideMs = 0L)
                }
            }
        }
    }

    private fun applyCachedDuration(track: AudioTrack): AudioTrack {
        if (track.durationMs > 0L) return track
        val cached = resolvedDurationCache[track.id] ?: 0L
        return if (cached > 0L) track.copy(durationMs = cached) else track
    }

    private fun publishCurrentTrack(track: AudioTrack) {
        val enriched = applyCachedDuration(track)
        _currentTrack.value = enriched
        if (enriched.durationMs <= 0L) {
            resolveDurationAsync(enriched)
        }
    }

    private fun resolveDurationAsync(track: AudioTrack) {
        scope.launch {
            val resolved = withContext(Dispatchers.IO) {
                MediaDurationResolver.resolveDurationMs(
                    context = appContext,
                    filePath = track.filePath,
                    contentUri = track.uri,
                )
            }
            if (resolved > 0L) {
                resolvedDurationCache[track.id] = resolved
                val current = _currentTrack.value
                if (current?.id == track.id && current.durationMs <= 0L) {
                    _currentTrack.value = current.copy(durationMs = resolved)
                }
                libraryRepository.updateTrackDurationIfMissing(track.id, resolved)
            }
        }
    }

    private suspend fun persistQueueState(positionOverrideMs: Long? = null) {
        val q = queueManager.state.value
        if (q.items.isEmpty()) return
        val snap = audioEngine.getPlaybackSnapshot()
        if (snap.isPlaying) flushListenStats(atLeastMs = STATS_SAVE_INTERVAL_MS)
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

    private fun persistQueueStateAsync(positionOverrideMs: Long? = null) {
        scope.launch {
            persistQueueState(positionOverrideMs)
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
            sourceOriginLabel = networkOriginByTrackId[id],
        )
}
