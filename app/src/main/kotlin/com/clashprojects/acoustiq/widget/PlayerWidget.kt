package com.clashprojects.acoustiq.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.support.v4.media.session.PlaybackStateCompat
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.scale
import androidx.media.session.MediaButtonReceiver
import com.clashprojects.acoustiq.MainActivity
import com.clashprojects.acoustiq.R
import com.clashprojects.acoustiq.library.AudioTrack
import com.clashprojects.acoustiq.playback.PlaybackController
import com.clashprojects.acoustiq.playback.PlaybackNotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Home screen player: cover, title, and the three transport buttons. */
class PlayerWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val controller = PlaybackController.getInstance(context)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                // After a restart the queue is restored from the database first, which takes a moment.
                val track = withTimeoutOrNull(RESTORE_WAIT_MS) { controller.currentTrack.first { it != null } }
                val cover = PlaybackNotificationManager(context).loadArtwork(track)
                show(context, track, cover, controller.snapshot.value.isPlaying)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val RESTORE_WAIT_MS = 4_000L
        private const val COVER_PX = 256

        fun show(context: Context, track: AudioTrack?, cover: Bitmap?, isPlaying: Boolean) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val widget = ComponentName(context, PlayerWidget::class.java)
            if (manager.getAppWidgetIds(widget).isEmpty()) return

            val views = RemoteViews(context.packageName, R.layout.widget_player).apply {
                setTextViewText(R.id.widget_title, track?.title ?: "AcoustiQ")
                setTextViewText(R.id.widget_artist, track?.artist ?: "Nothing playing")
                if (cover != null) {
                    // Widgets have a small budget for bitmaps.
                    setImageViewBitmap(R.id.widget_cover, cover.scale(COVER_PX, COVER_PX * cover.height / cover.width))
                    setViewVisibility(R.id.widget_cover, View.VISIBLE)
                } else {
                    setViewVisibility(R.id.widget_cover, View.INVISIBLE)
                }
                setImageViewResource(R.id.widget_play, if (isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play)
                setContentDescription(R.id.widget_play, if (isPlaying) "Pause" else "Play")
                setOnClickPendingIntent(R.id.widget_play, button(context, PlaybackStateCompat.ACTION_PLAY_PAUSE))
                setOnClickPendingIntent(R.id.widget_previous, button(context, PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS))
                setOnClickPendingIntent(R.id.widget_next, button(context, PlaybackStateCompat.ACTION_SKIP_TO_NEXT))
                setOnClickPendingIntent(
                    R.id.widget_root,
                    PendingIntent.getActivity(
                        context,
                        104,
                        Intent(context, MainActivity::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
            }
            manager.updateAppWidget(widget, views)
        }

        private fun button(context: Context, action: Long): PendingIntent? =
            MediaButtonReceiver.buildMediaButtonPendingIntent(context, action)
    }
}
