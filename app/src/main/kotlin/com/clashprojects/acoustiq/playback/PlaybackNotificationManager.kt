package com.clashprojects.acoustiq.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import androidx.media.session.MediaButtonReceiver
import com.clashprojects.acoustiq.MainActivity
import com.clashprojects.acoustiq.R
import com.clashprojects.acoustiq.forensics.FlacParser
import com.clashprojects.acoustiq.library.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Builds MediaStyle playback notifications backed by [MediaSessionCompat] tokens
 * and safely downsampled album artwork (<= 512 px to stay well under Binder limits).
 */
class PlaybackNotificationManager(context: Context) {

    companion object {
        const val CHANNEL_ID = "acoustiq_playback"
        const val NOTIFICATION_ID = 4102
        const val ACTION_TOGGLE_LIKE = "com.clashprojects.acoustiq.action.TOGGLE_LIKE"
        const val ACTION_CYCLE_REPEAT = "com.clashprojects.acoustiq.action.CYCLE_REPEAT"
        private const val MAX_ARTWORK_DIM_PX = 512
    }

    private val appContext = context.applicationContext
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    @Volatile
    private var cachedTrackId: Long = Long.MIN_VALUE

    @Volatile
    private var cachedArtwork: Bitmap? = null

    init {
        ensureChannel()
    }

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = notificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "Playback",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Active audio playback and lockscreen controls"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun buildNotification(
        sessionToken: MediaSessionCompat.Token,
        track: AudioTrack?,
        artwork: Bitmap?,
        isPlaying: Boolean,
        signalBadge: String = "",
        repeatMode: RepeatMode = RepeatMode.OFF,
    ): Notification {
        ensureChannel()

        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            appContext,
            100,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val prevPending = MediaButtonReceiver.buildMediaButtonPendingIntent(
            appContext,
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS,
        )
        val playPausePending = MediaButtonReceiver.buildMediaButtonPendingIntent(
            appContext,
            PlaybackStateCompat.ACTION_PLAY_PAUSE,
        )
        val nextPending = MediaButtonReceiver.buildMediaButtonPendingIntent(
            appContext,
            PlaybackStateCompat.ACTION_SKIP_TO_NEXT,
        )
        val stopPending = MediaButtonReceiver.buildMediaButtonPendingIntent(
            appContext,
            PlaybackStateCompat.ACTION_STOP,
        )

        val likeIntent = Intent(appContext, PlaybackService::class.java).setAction(ACTION_TOGGLE_LIKE)
        val likePending = PendingIntent.getService(
            appContext,
            102,
            likeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val repeatIntent = Intent(appContext, PlaybackService::class.java).setAction(ACTION_CYCLE_REPEAT)
        val repeatPending = PendingIntent.getService(
            appContext,
            103,
            repeatIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val isLiked = track?.isLiked == true
        val title = track?.title?.ifBlank { "AcoustiQ" } ?: "AcoustiQ"
        val artist = track?.artist?.ifBlank { "Unknown Artist" } ?: "Ready"
        val subText = signalBadge.ifBlank { track?.album.orEmpty() }

        return NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_acoustiq)
            .setContentTitle(title)
            .setContentText(artist)
            .apply {
                if (subText.isNotBlank()) setSubText(subText)
                if (artwork != null) setLargeIcon(artwork)
            }
            .setContentIntent(contentIntent)
            .setDeleteIntent(stopPending)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(isPlaying)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(
                NotificationCompat.Action(
                    R.drawable.ic_media_prev,
                    "Previous",
                    prevPending,
                )
            )
            .addAction(
                NotificationCompat.Action(
                    if (isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play,
                    if (isPlaying) "Pause" else "Play",
                    playPausePending,
                )
            )
            .addAction(
                NotificationCompat.Action(
                    R.drawable.ic_media_next,
                    "Next",
                    nextPending,
                )
            )
            .addAction(
                NotificationCompat.Action(
                    if (isLiked) R.drawable.ic_media_heart_filled else R.drawable.ic_media_heart_outline,
                    if (isLiked) "Unlike" else "Like",
                    likePending,
                )
            )
            .addAction(
                NotificationCompat.Action(
                    when (repeatMode) {
                        RepeatMode.OFF -> R.drawable.ic_media_repeat_off
                        RepeatMode.ALL -> R.drawable.ic_media_repeat
                        RepeatMode.ONE -> R.drawable.ic_media_repeat_one
                    },
                    when (repeatMode) {
                        RepeatMode.OFF -> "Repeat Off"
                        RepeatMode.ALL -> "Repeat All"
                        RepeatMode.ONE -> "Repeat One"
                    },
                    repeatPending,
                )
            )
            .setStyle(
                MediaStyle()
                    .setMediaSession(sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
                    .setShowCancelButton(true)
                    .setCancelButtonIntent(stopPending)
            )
            .build()
    }

    fun updateNotification(notification: Notification) {
        runCatching {
            notificationManager?.notify(NOTIFICATION_ID, notification)
        }
    }

    fun cancelNotification() {
        runCatching {
            notificationManager?.cancel(NOTIFICATION_ID)
        }
    }

    suspend fun loadArtwork(track: AudioTrack?): Bitmap? {
        if (track == null) return null
        if (track.id == cachedTrackId) return cachedArtwork

        val loaded = withContext(Dispatchers.IO) {
            decodeFromEmbeddedFlac(track.filePath)
                ?: decodeWithMediaMetadataRetriever(track)
        }
        cachedTrackId = track.id
        cachedArtwork = loaded
        return loaded
    }

    private fun decodeWithMediaMetadataRetriever(track: AudioTrack): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            val hasContentUri = track.uri.startsWith("content://")
            if (hasContentUri) {
                retriever.setDataSource(appContext, Uri.parse(track.uri))
            } else if (track.filePath.isNotBlank() && File(track.filePath).exists()) {
                retriever.setDataSource(track.filePath)
            } else {
                return null
            }
            val embedded = retriever.embeddedPicture ?: return null
            decodeSampledBitmap(embedded)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeSampledBitmap(bytes: ByteArray): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_ARTWORK_DIM_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }.getOrNull()

    private fun decodeFromContentUri(uriString: String?): Bitmap? {
        if (uriString.isNullOrBlank()) return null
        return runCatching {
            val uri = Uri.parse(uriString)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_ARTWORK_DIM_PX)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }.getOrNull()
    }

    private suspend fun decodeFromEmbeddedFlac(filePath: String): Bitmap? {
        if (filePath.isBlank() || filePath.startsWith("content://")) return null
        val file = File(filePath)
        if (!file.exists()) return null
        val bytes = FlacParser.extractCoverBytes(filePath) ?: return null
        return decodeSampledBitmap(bytes)
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        if (width <= 0 || height <= 0) return 1
        var sample = 1
        while ((width / sample) > maxDim || (height / sample) > maxDim) {
            sample *= 2
        }
        return sample
    }
}
