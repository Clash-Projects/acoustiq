package com.clashprojects.acoustiq.playback

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaDescriptionCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media.MediaBrowserServiceCompat
import androidx.media.session.MediaButtonReceiver
import com.clashprojects.acoustiq.MainActivity
import com.clashprojects.acoustiq.NativeAudioEngine
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.online.MediaOverrideStore
import com.clashprojects.acoustiq.widget.PlayerWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Foreground MediaSession service hosting lockscreen/notification playback controls,
 * Bluetooth AVRCP media key handling, Becoming-Noisy auto-pause, and partial WakeLock.
 * Cars, watches, and other media browsers read the library from it through [MediaBrowseTree].
 */
class PlaybackService : MediaBrowserServiceCompat() {

    companion object {
        private const val TAG = "PlaybackService"
        private const val ACTION_START_FOREGROUND = "com.clashprojects.acoustiq.action.START_FOREGROUND"
        private const val WAKELOCK_TAG = "AcoustiQ::PlaybackWakeLock"
        private const val CONTENT_STYLE_BROWSABLE = "android.media.browse.CONTENT_STYLE_BROWSABLE_HINT"
        private const val CONTENT_STYLE_GRID = 2
        private const val WAKELOCK_TIMEOUT_MS = 10 * 60 * 1000L

        private const val SUPPORTED_ACTIONS =
            PlaybackStateCompat.ACTION_PLAY or
                PlaybackStateCompat.ACTION_PAUSE or
                PlaybackStateCompat.ACTION_PLAY_PAUSE or
                PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                PlaybackStateCompat.ACTION_SEEK_TO or
                PlaybackStateCompat.ACTION_PLAY_FROM_MEDIA_ID or
                PlaybackStateCompat.ACTION_PLAY_FROM_SEARCH or
                PlaybackStateCompat.ACTION_STOP

        fun startForegroundService(context: Context) {
            val intent = Intent(context.applicationContext, PlaybackService::class.java).apply {
                action = ACTION_START_FOREGROUND
            }
            runCatching {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            }.onFailure { err ->
                Log.w(TAG, "Unable to start foreground service: ${err.message}")
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var controller: PlaybackController
    private lateinit var notificationManager: PlaybackNotificationManager
    private lateinit var mediaSession: MediaSessionCompat

    private data class NotificationKey(
        val trackId: Long?,
        val title: String?,
        val artist: String?,
        val album: String?,
        val isLiked: Boolean,
        val isPlaying: Boolean,
        val isPaused: Boolean,
        val signalBadge: String,
        val repeatMode: RepeatMode,
        val hasArtwork: Boolean,
    )

    private data class MediaSessionKey(
        val stateCode: Int,
        val isLiked: Boolean,
        val repeatMode: RepeatMode,
        val seekGeneration: Long,
        val speed: Float,
    )

    private var wakeLock: PowerManager.WakeLock? = null
    private var noisyRegistered = false
    private var inForeground = false
    private var lastMetadataTrackId: Long = Long.MIN_VALUE
    private var lastMetadataCoverRev: Int = -1
    private var lastMetadataText: Triple<String, String, String>? = null
    private var currentArtwork: Bitmap? = null
    private var lastNotificationKey: NotificationKey? = null
    private var lastMediaSessionKey: MediaSessionKey? = null

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY &&
                controller.appSettings.state.value.pauseWhenUnplugged
            ) {
                Log.i(TAG, "Audio becoming noisy (headphone/BT disconnect) — pausing playback")
                controller.pausePlayback(fromUser = true)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        controller = PlaybackController.getInstance(applicationContext)
        notificationManager = PlaybackNotificationManager(applicationContext)

        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        wakeLock = powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKELOCK_TAG)?.apply {
            setReferenceCounted(false)
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            101,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        mediaSession = MediaSessionCompat(this, "AcoustiQMediaSession").apply {
            setSessionActivity(sessionActivity)
            setCallback(sessionCallback)
            setPlaybackState(
                PlaybackStateCompat.Builder()
                    .setActions(SUPPORTED_ACTIONS)
                    .setState(PlaybackStateCompat.STATE_NONE, 0L, 0f)
                    .build()
            )
        }

        sessionToken = mediaSession.sessionToken

        observePlaybackState()
        observeWidget()
        serviceScope.launch {
            controller.libraryRepository.tracks.map { it.size }.distinctUntilChanged().drop(1).collect {
                notifyChildrenChanged(MediaBrowseTree.ROOT)
            }
        }
    }

    private fun observeWidget() {
        serviceScope.launch {
            combine(
                controller.currentTrack,
                controller.snapshot,
                MediaOverrideStore.coverRevisions,
            ) { track, snap, revs ->
                Triple(track, snap.isPlaying, track?.let { revs[it.id] ?: 0 } ?: 0)
            }
                .distinctUntilChangedBy { (track, playing, rev) ->
                    listOf(track?.id, track?.title, track?.artist, track?.album, playing, rev)
                }
                .collect { (track, playing, _) ->
                    PlayerWidget.show(this@PlaybackService, track, notificationManager.loadArtwork(track), playing)
                }
        }
        serviceScope.launch {
            MediaOverrideStore.coverRevisions.drop(1).collect { revs ->
                val active = controller.currentTrack.value ?: return@collect
                val rev = revs[active.id] ?: 0
                if (active.id == lastMetadataTrackId && rev != lastMetadataCoverRev) {
                    lastMetadataCoverRev = rev
                    val loaded = notificationManager.loadArtwork(active)
                    if (controller.currentTrack.value?.id == active.id) {
                        currentArtwork = loaded
                        val latestSnap = controller.snapshot.value
                        publishMetadata(active, loaded, latestSnap.durationMs)
                        val badge = formatSignalBadge(controller.signalPath.value)
                        val rep = controller.queueState.value.repeatMode
                        val notification = notificationManager.buildNotification(
                            sessionToken = mediaSession.sessionToken,
                            track = active,
                            artwork = loaded,
                            isPlaying = latestSnap.isPlaying,
                            signalBadge = badge,
                            repeatMode = rep,
                        )
                        if (latestSnap.isPlaying) promoteToForeground(notification)
                        else if (latestSnap.isPaused) notificationManager.updateNotification(notification)
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            PlaybackNotificationManager.ACTION_TOGGLE_LIKE -> {
                controller.toggleLikeCurrentTrack()
            }
            PlaybackNotificationManager.ACTION_CYCLE_REPEAT -> {
                controller.cycleRepeatMode()
            }
            else -> MediaButtonReceiver.handleIntent(mediaSession, intent)
        }

        // Immediately fulfill Android's startForeground contract before any async engine transition
        if (!inForeground) {
            val track = controller.currentTrack.value
            val snap = controller.snapshot.value
            val initialNotification = notificationManager.buildNotification(
                sessionToken = mediaSession.sessionToken,
                track = track,
                artwork = currentArtwork,
                isPlaying = snap.isPlaying,
                signalBadge = formatSignalBadge(controller.signalPath.value),
                repeatMode = controller.queueState.value.repeatMode,
            )
            promoteToForeground(initialNotification)
        }
        return START_NOT_STICKY
    }

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?): BrowserRoot? {
        if (!isTrustedMediaClient(clientPackageName, clientUid)) return null
        if (rootHints?.getBoolean(BrowserRoot.EXTRA_RECENT) != true) return BrowserRoot(MediaBrowseTree.ROOT, null)
        return BrowserRoot(MediaBrowseTree.RECENT, Bundle().apply { putBoolean(BrowserRoot.EXTRA_RECENT, true) })
    }

    override fun onLoadChildren(parentId: String, result: Result<List<MediaBrowserCompat.MediaItem>>) {
        result.detach()
        serviceScope.launch {
            val nodes = runCatching { browseTree().children(parentId) }
                .onFailure { Log.w(TAG, "Could not list $parentId", it) }
                .getOrDefault(emptyList())
            result.sendResult(nodes.map(::mediaItem))
        }
    }

    private suspend fun browseTree(): MediaBrowseTree {
        val library = controller.libraryRepository
        return MediaBrowseTree(
            catalog = controller.catalog.first { it.isLoaded },
            playlists = library.playlists.first(),
            playlistTracks = { id -> library.observePlaylistTracks(id).first() },
        )
    }

    private fun mediaItem(node: BrowseNode): MediaBrowserCompat.MediaItem {
        val description = MediaDescriptionCompat.Builder()
            .setMediaId(node.id)
            .setTitle(node.title)
            .setSubtitle(node.subtitle)
            .setIconUri(node.coverTrackId?.let { ArtworkProvider.uriFor(this, it) })
        if (node.showAsGrid) {
            description.setExtras(Bundle().apply { putInt(CONTENT_STYLE_BROWSABLE, CONTENT_STYLE_GRID) })
        }
        return MediaBrowserCompat.MediaItem(
            description.build(),
            if (node.playable) MediaBrowserCompat.MediaItem.FLAG_PLAYABLE else MediaBrowserCompat.MediaItem.FLAG_BROWSABLE,
        )
    }

    private fun play(select: suspend (MediaBrowseTree) -> BrowseSelection?) {
        serviceScope.launch {
            val chosen = select(browseTree()) ?: return@launch
            controller.playAll(chosen.tracks, startIndex = chosen.startIndex, shuffle = chosen.startIndex < 0)
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val snap = controller.snapshot.value
        val keepPlaying = controller.appSettings.state.value.keepPlayingWhenClosed
        if (!keepPlaying || !snap.isPlaying) {
            if (!keepPlaying && snap.isPlaying) {
                controller.stopPlayback()
            }
            stopForegroundCompat(removeNotification = true)
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        PlayerWidget.show(this, controller.currentTrack.value, currentArtwork, isPlaying = false)
        unregisterNoisyReceiver()
        releaseWakeLock()
        stopForegroundCompat(removeNotification = true)
        mediaSession.isActive = false
        mediaSession.release()
        serviceScope.cancel()
        super.onDestroy()
    }

    private data class ServicePlaybackTuple(
        val track: AudioTrack?,
        val snap: NativeAudioEngine.PlaybackSnapshot,
        val signal: SignalPathReport,
        val repeatMode: RepeatMode,
    )

    private fun observePlaybackState() {
        serviceScope.launch {
            combine(
                controller.currentTrack,
                controller.snapshot,
                controller.signalPath,
                controller.queueState,
            ) { track, snap, signal, queue ->
                ServicePlaybackTuple(track, snap, signal, queue.repeatMode)
            }.collect { (track, snap, signal, repeatMode) ->
                syncMediaSession(track, snap, repeatMode)
                syncNotificationAndSystemGuards(track, snap, signal, repeatMode)
            }
        }
    }

    private fun syncMediaSession(
        track: AudioTrack?,
        snap: NativeAudioEngine.PlaybackSnapshot,
        repeatMode: RepeatMode,
    ) {
        val stateCode = when {
            snap.isPaused -> PlaybackStateCompat.STATE_PAUSED
            snap.isPlaying -> PlaybackStateCompat.STATE_PLAYING
            snap.completed -> PlaybackStateCompat.STATE_STOPPED
            else -> PlaybackStateCompat.STATE_NONE
        }
        val speed = if (snap.isPlaying && !snap.isPaused) 1.0f else 0.0f
        val isLiked = track?.isLiked == true
        val sessionKey = MediaSessionKey(
            stateCode = stateCode,
            isLiked = isLiked,
            repeatMode = repeatMode,
            seekGeneration = snap.seekGeneration,
            speed = speed,
        )
        // Android interpolates playback position from speed; only push state on real changes or seeks.
        if (sessionKey != lastMediaSessionKey) {
            lastMediaSessionKey = sessionKey
            val stateBuilder = PlaybackStateCompat.Builder()
                .setActions(SUPPORTED_ACTIONS)
                .setState(stateCode, snap.positionMs.coerceAtLeast(0L), speed)
                .addCustomAction(
                    PlaybackNotificationManager.ACTION_TOGGLE_LIKE,
                    if (isLiked) "Unlike" else "Like",
                    if (isLiked) com.clashprojects.acoustiq.R.drawable.ic_media_heart_filled
                    else com.clashprojects.acoustiq.R.drawable.ic_media_heart_outline,
                )
                .addCustomAction(
                    PlaybackNotificationManager.ACTION_CYCLE_REPEAT,
                    when (repeatMode) {
                        RepeatMode.OFF -> "Repeat Off"
                        RepeatMode.ALL -> "Repeat All"
                        RepeatMode.ONE -> "Repeat One"
                    },
                    when (repeatMode) {
                        RepeatMode.OFF -> com.clashprojects.acoustiq.R.drawable.ic_media_repeat_off
                        RepeatMode.ALL -> com.clashprojects.acoustiq.R.drawable.ic_media_repeat
                        RepeatMode.ONE -> com.clashprojects.acoustiq.R.drawable.ic_media_repeat_one
                    },
                )
            mediaSession.setPlaybackState(stateBuilder.build())
        }
        mediaSession.isActive = snap.isPlaying || snap.isPaused

        val textKey = track?.let { Triple(it.title, it.artist, it.album) }
        val coverRev = track?.let { MediaOverrideStore.coverRevision(it.id) } ?: -1
        if (track != null && (track.id != lastMetadataTrackId || coverRev != lastMetadataCoverRev)) {
            lastMetadataTrackId = track.id
            lastMetadataCoverRev = coverRev
            lastMetadataText = textKey
            currentArtwork = null
            publishMetadata(track, null, snap.durationMs)
            serviceScope.launch {
                val loaded = notificationManager.loadArtwork(track)
                val latest = controller.currentTrack.value
                if (latest?.id == track.id) {
                    currentArtwork = loaded
                    val latestSnap = controller.snapshot.value
                    publishMetadata(latest, loaded, latestSnap.durationMs)
                    val badge = formatSignalBadge(controller.signalPath.value)
                    val rep = controller.queueState.value.repeatMode
                    lastNotificationKey = NotificationKey(
                        trackId = latest.id,
                        title = latest.title,
                        artist = latest.artist,
                        album = latest.album,
                        isLiked = latest.isLiked,
                        isPlaying = latestSnap.isPlaying,
                        isPaused = latestSnap.isPaused,
                        signalBadge = badge,
                        repeatMode = rep,
                        hasArtwork = loaded != null,
                    )
                    val notification = notificationManager.buildNotification(
                        sessionToken = mediaSession.sessionToken,
                        track = latest,
                        artwork = loaded,
                        isPlaying = latestSnap.isPlaying,
                        signalBadge = badge,
                        repeatMode = rep,
                    )
                    if (latestSnap.isPlaying) {
                        promoteToForeground(notification)
                    } else if (latestSnap.isPaused) {
                        notificationManager.updateNotification(notification)
                    }
                }
            }
        } else if (track != null && textKey != lastMetadataText) {
            // Re-publish text metadata in place without discarding or reloading existing artwork.
            lastMetadataText = textKey
            publishMetadata(track, currentArtwork, snap.durationMs)
        } else if (track == null && lastMetadataTrackId != Long.MIN_VALUE) {
            lastMetadataTrackId = Long.MIN_VALUE
            lastMetadataText = null
            currentArtwork = null
            mediaSession.setMetadata(null)
        }
    }

    private fun publishMetadata(
        track: AudioTrack,
        artwork: Bitmap?,
        engineDurationMs: Long,
    ) {
        val duration = if (engineDurationMs > 0L) engineDurationMs else track.durationMs
        val builder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, track.title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, track.artist)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, track.album)
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, duration.coerceAtLeast(0L))
        if (artwork != null) {
            val artUri = ArtworkProvider.versionedUriFor(this, track.id, MediaOverrideStore.coverRevision(track.id)).toString()
            builder.putString(MediaMetadataCompat.METADATA_KEY_ALBUM_ART_URI, artUri)
            builder.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON_URI, artUri)
            builder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, artwork)
        }
        mediaSession.setMetadata(builder.build())
    }

    private fun syncNotificationAndSystemGuards(
        track: AudioTrack?,
        snap: NativeAudioEngine.PlaybackSnapshot,
        signal: SignalPathReport,
        repeatMode: RepeatMode,
    ) {
        val badge = formatSignalBadge(signal)
        val notifKey = NotificationKey(
            trackId = track?.id,
            title = track?.title,
            artist = track?.artist,
            album = track?.album,
            isLiked = track?.isLiked == true,
            isPlaying = snap.isPlaying,
            isPaused = snap.isPaused,
            signalBadge = badge,
            repeatMode = repeatMode,
            hasArtwork = currentArtwork != null,
        )
        when {
            snap.isPaused && track != null -> {
                unregisterNoisyReceiver()
                releaseWakeLock()
                stopForegroundCompat(removeNotification = false)
                if (notifKey != lastNotificationKey) {
                    lastNotificationKey = notifKey
                    val notification = notificationManager.buildNotification(
                        sessionToken = mediaSession.sessionToken,
                        track = track,
                        artwork = currentArtwork,
                        isPlaying = false,
                        signalBadge = badge,
                        repeatMode = repeatMode,
                    )
                    notificationManager.updateNotification(notification)
                }
            }

            snap.isPlaying -> {
                registerNoisyReceiver()
                acquireWakeLock()
                // Skip redundant startForeground/notify calls on every 180ms position tick.
                if (notifKey != lastNotificationKey || !inForeground) {
                    lastNotificationKey = notifKey
                    val notification = notificationManager.buildNotification(
                        sessionToken = mediaSession.sessionToken,
                        track = track,
                        artwork = currentArtwork,
                        isPlaying = true,
                        signalBadge = badge,
                        repeatMode = repeatMode,
                    )
                    promoteToForeground(notification)
                }
            }

            else -> {
                unregisterNoisyReceiver()
                releaseWakeLock()
                lastNotificationKey = null
                lastMediaSessionKey = null
                if (inForeground) {
                    stopForegroundCompat(removeNotification = true)
                    stopSelf()
                }
            }
        }
    }

    private fun formatSignalBadge(signal: SignalPathReport): String {
        val verdictText = when (signal.verdict) {
            SignalPathVerdict.BIT_PERFECT -> "Bit-Perfect"
            SignalPathVerdict.DIRECT_TO_HAL -> "Direct to HAL"
            SignalPathVerdict.MIXED_OR_LOSSY -> "System Mixer"
        }
        return "${signal.driverLabel} · $verdictText"
    }

    private fun promoteToForeground(notification: android.app.Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(
                this,
                PlaybackNotificationManager.NOTIFICATION_ID,
                notification,
                type,
            )
            inForeground = true
        }.onFailure { err ->
            Log.e(TAG, "startForeground failed: ${err.message}", err)
        }
    }

    private fun stopForegroundCompat(removeNotification: Boolean) {
        if (!inForeground) {
            if (removeNotification) notificationManager.cancelNotification()
            return
        }
        val mode = if (removeNotification) {
            ServiceCompat.STOP_FOREGROUND_REMOVE
        } else {
            ServiceCompat.STOP_FOREGROUND_DETACH
        }
        ServiceCompat.stopForeground(this, mode)
        inForeground = false
        if (removeNotification) {
            notificationManager.cancelNotification()
        }
    }

    private fun registerNoisyReceiver() {
        if (noisyRegistered) return
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(becomingNoisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(becomingNoisyReceiver, filter)
        }
        noisyRegistered = true
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyRegistered) return
        runCatching { unregisterReceiver(becomingNoisyReceiver) }
        noisyRegistered = false
    }

    private fun acquireWakeLock() {
        val wl = wakeLock ?: return
        if (!wl.isHeld) {
            runCatching { wl.acquire(WAKELOCK_TIMEOUT_MS) }
        }
    }

    private fun releaseWakeLock() {
        val wl = wakeLock ?: return
        if (wl.isHeld) {
            runCatching { wl.release() }
        }
    }

    private val sessionCallback = object : MediaSessionCompat.Callback() {
        override fun onPlay() {
            // Cars and watches resend play while audio is running; toggling would pause it.
            if (!controller.snapshot.value.isPlaying) controller.resumePlayback()
        }

        override fun onPause() {
            controller.pausePlayback(fromUser = true)
        }

        override fun onSkipToNext() {
            controller.skipNext(userSkipped = true)
        }

        override fun onSkipToPrevious() {
            controller.skipPrevious()
        }

        override fun onSeekTo(pos: Long) {
            controller.seekTo(pos)
        }

        override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
            if (mediaId != null) play { it.select(mediaId) }
        }

        override fun onPlayFromSearch(query: String?, extras: Bundle?) {
            play { it.search(query.orEmpty()) }
        }

        override fun onCustomAction(action: String?, extras: Bundle?) {
            when (action) {
                PlaybackNotificationManager.ACTION_TOGGLE_LIKE -> controller.toggleLikeCurrentTrack()
                PlaybackNotificationManager.ACTION_CYCLE_REPEAT -> controller.cycleRepeatMode()
            }
        }

        override fun onStop() {
            controller.stopPlayback()
            stopForegroundCompat(removeNotification = true)
            stopSelf()
        }
    }
}
