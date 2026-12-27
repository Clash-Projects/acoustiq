package com.clashprojects.acoustiq.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.os.Bundle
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
import com.clashprojects.acoustiq.ui.screens.PlayerFullBleedFade
import com.clashprojects.acoustiq.ui.screens.PlayerLayoutPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Responsive home screen player supporting 4x1, 4x2, tall full-art, and 2x2 sizes with synced fade. */
class PlayerWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        refreshAsync(context, ids)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        refreshAsync(context, intArrayOf(appWidgetId))
    }

    private fun refreshAsync(context: Context, targetIds: IntArray) {
        val controller = PlaybackController.getInstance(context)
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                // After a restart the queue is restored from the database first, which takes a moment.
                val track = controller.currentTrack.value
                    ?: withTimeoutOrNull(RESTORE_WAIT_MS) { controller.currentTrack.first { it != null } }
                val cover = PlaybackNotificationManager(context).loadArtwork(track)
                show(context, track, cover, controller.snapshot.value.isPlaying, targetIds)
            } finally {
                pending.finish()
            }
        }
    }

    private enum class WidgetSize { BAR, MEDIUM, TALL, SMALL }

    companion object {
        private const val RESTORE_WAIT_MS = 4_000L
        private const val THUMB_PX = 192
        private const val BACKDROP_PX = 360

        fun show(
            context: Context,
            track: AudioTrack?,
            cover: Bitmap?,
            isPlaying: Boolean,
            onlyIds: IntArray? = null,
        ) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val widget = ComponentName(context, PlayerWidget::class.java)
            val ids = onlyIds ?: manager.getAppWidgetIds(widget)
            if (ids.isEmpty()) return

            val layoutConfig = runCatching { PlayerLayoutPreferences.load(context) }.getOrNull()
            val fadeStyle = layoutConfig?.fullBleedFade ?: PlayerFullBleedFade.SOFT_DARK
            val fadeStrength = (layoutConfig?.fullBleedFadeStrength ?: 0.72f).coerceIn(0.25f, 1f)
            val seedColor = cover?.let(::sampleDarkSeedColor) ?: 0xFF1E222A.toInt()
            val thumbBitmap = cover?.let { safeScale(it, THUMB_PX) }

            for (id in ids) {
                val options = manager.getAppWidgetOptions(id)
                val size = resolveSize(options)
                val layoutRes = when (size) {
                    WidgetSize.BAR -> R.layout.widget_player
                    WidgetSize.MEDIUM -> R.layout.widget_player_medium
                    WidgetSize.TALL -> R.layout.widget_player_tall
                    WidgetSize.SMALL -> R.layout.widget_player_small
                }
                val views = RemoteViews(context.packageName, layoutRes).apply {
                    setTextViewText(R.id.widget_title, track?.title ?: "AcoustiQ")
                    if (size != WidgetSize.SMALL) {
                        setTextViewText(R.id.widget_artist, track?.artist ?: "Tap to open library")
                    }

                    if (size == WidgetSize.BAR) {
                        if (thumbBitmap != null) {
                            setImageViewBitmap(R.id.widget_cover, thumbBitmap)
                            setViewVisibility(R.id.widget_cover, View.VISIBLE)
                            setViewVisibility(R.id.widget_placeholder, View.GONE)
                        } else {
                            setViewVisibility(R.id.widget_cover, View.INVISIBLE)
                            setViewVisibility(R.id.widget_placeholder, View.VISIBLE)
                        }
                        if (cover != null) {
                            setImageViewBitmap(
                                R.id.widget_backdrop,
                                renderBarBackdrop(cover, seedColor, fadeStyle, fadeStrength),
                            )
                            setViewVisibility(R.id.widget_backdrop, View.VISIBLE)
                        } else {
                            setViewVisibility(R.id.widget_backdrop, View.GONE)
                        }
                    } else if (cover != null) {
                        val targetW = if (size == WidgetSize.MEDIUM) BACKDROP_PX else 320
                        val targetH = when (size) {
                            WidgetSize.MEDIUM -> 170
                            WidgetSize.TALL -> 320
                            else -> 240
                        }
                        setImageViewBitmap(
                            R.id.widget_backdrop,
                            renderFullArtBackdrop(cover, targetW, targetH, seedColor, fadeStyle, fadeStrength),
                        )
                        setViewVisibility(R.id.widget_backdrop, View.VISIBLE)
                    } else {
                        setViewVisibility(R.id.widget_backdrop, View.GONE)
                    }

                    setImageViewResource(
                        R.id.widget_play,
                        if (isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play,
                    )
                    setContentDescription(R.id.widget_play, if (isPlaying) "Pause" else "Play")
                    setOnClickPendingIntent(R.id.widget_play, button(context, PlaybackStateCompat.ACTION_PLAY_PAUSE))
                    if (size != WidgetSize.SMALL) {
                        setOnClickPendingIntent(R.id.widget_previous, button(context, PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS))
                        setOnClickPendingIntent(R.id.widget_next, button(context, PlaybackStateCompat.ACTION_SKIP_TO_NEXT))
                    }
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
                manager.updateAppWidget(id, views)
            }
        }

        private fun resolveSize(options: Bundle?): WidgetSize {
            if (options == null) return WidgetSize.BAR
            val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 68)
            return when {
                minW < 200 -> WidgetSize.SMALL
                minH >= 200 -> WidgetSize.TALL
                minH >= 115 -> WidgetSize.MEDIUM
                else -> WidgetSize.BAR
            }
        }

        private fun safeScale(src: Bitmap, maxWidth: Int): Bitmap {
            val w = src.width.coerceAtLeast(1)
            val h = src.height.coerceAtLeast(1)
            val outH = (maxWidth.toLong() * h / w).toInt().coerceAtLeast(1)
            return src.scale(maxWidth, outH)
        }

        private fun sampleDarkSeedColor(bitmap: Bitmap): Int {
            val tiny = bitmap.scale(12, 12)
            var r = 0L
            var g = 0L
            var b = 0L
            var count = 0L
            for (y in 0 until tiny.height) {
                for (x in 0 until tiny.width) {
                    val px = tiny.getPixel(x, y)
                    r += Color.red(px)
                    g += Color.green(px)
                    b += Color.blue(px)
                    count++
                }
            }
            if (tiny !== bitmap) tiny.recycle()
            if (count == 0L) return 0xFF1E222A.toInt()
            // Darken average so white widget text always keeps high contrast.
            val factor = 0.42f
            return Color.rgb(
                ((r / count) * factor).toInt().coerceIn(12, 110),
                ((g / count) * factor).toInt().coerceIn(12, 110),
                ((b / count) * factor).toInt().coerceIn(12, 110),
            )
        }

        private fun renderBarBackdrop(
            cover: Bitmap,
            seedColor: Int,
            fade: PlayerFullBleedFade,
            strength: Float,
        ): Bitmap {
            val w = BACKDROP_PX
            val h = 112
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            if (fade == PlayerFullBleedFade.NONE) {
                drawCenterCrop(canvas, cover, w, h)
                val scrim = Paint().apply { color = Color.argb(110, 0, 0, 0) }
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), scrim)
                return out
            }
            val baseDark = 0xFF131418.toInt()
            val startColor = when (fade) {
                PlayerFullBleedFade.COVER_TINT -> seedColor
                PlayerFullBleedFade.STRONG -> 0xFF0A0B0E.toInt()
                PlayerFullBleedFade.SOFT_DARK -> blendColor(baseDark, seedColor, 0.45f * strength)
                PlayerFullBleedFade.NONE -> seedColor
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(startColor, baseDark),
                    floatArrayOf(0f, 0.78f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            return out
        }

        private fun renderFullArtBackdrop(
            cover: Bitmap,
            w: Int,
            h: Int,
            seedColor: Int,
            fade: PlayerFullBleedFade,
            strength: Float,
        ): Bitmap {
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            drawCenterCrop(canvas, cover, w, h)

            val topAlpha = (if (fade == PlayerFullBleedFade.STRONG) 65 else 24)
            val midAlpha = when (fade) {
                PlayerFullBleedFade.STRONG -> (190 * strength).toInt().coerceIn(90, 225)
                PlayerFullBleedFade.COVER_TINT -> (165 * strength).toInt().coerceIn(80, 210)
                PlayerFullBleedFade.SOFT_DARK -> (135 * strength).toInt().coerceIn(60, 185)
                PlayerFullBleedFade.NONE -> 20
            }
            val botAlpha = when (fade) {
                PlayerFullBleedFade.STRONG -> 248
                PlayerFullBleedFade.COVER_TINT -> 242
                PlayerFullBleedFade.SOFT_DARK -> (230 * strength).toInt().coerceIn(170, 240)
                PlayerFullBleedFade.NONE -> 132
            }
            val tint = if (fade == PlayerFullBleedFade.COVER_TINT) seedColor else Color.BLACK
            val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    intArrayOf(
                        withAlpha(tint, topAlpha),
                        withAlpha(tint, midAlpha),
                        withAlpha(tint, botAlpha),
                    ),
                    floatArrayOf(0f, 0.56f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), scrimPaint)
            return out
        }

        private fun drawCenterCrop(canvas: Canvas, src: Bitmap, dstW: Int, dstH: Int) {
            val srcRatio = src.width.toFloat() / src.height.coerceAtLeast(1)
            val dstRatio = dstW.toFloat() / dstH.coerceAtLeast(1)
            val cropRect = if (srcRatio > dstRatio) {
                val newW = (src.height * dstRatio).toInt().coerceAtLeast(1)
                val left = ((src.width - newW) / 2).coerceAtLeast(0)
                Rect(left, 0, left + newW, src.height)
            } else {
                val newH = (src.width / dstRatio).toInt().coerceAtLeast(1)
                val top = ((src.height - newH) / 2).coerceAtLeast(0)
                Rect(0, top, src.width, top + newH)
            }
            canvas.drawBitmap(src, cropRect, Rect(0, 0, dstW, dstH), Paint(Paint.FILTER_BITMAP_FLAG))
        }

        private fun withAlpha(color: Int, alpha: Int): Int =
            Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

        private fun blendColor(a: Int, b: Int, fraction: Float): Int {
            val t = fraction.coerceIn(0f, 1f)
            return Color.rgb(
                (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
                (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
                (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
            )
        }

        private fun button(context: Context, action: Long): PendingIntent? =
            MediaButtonReceiver.buildMediaButtonPendingIntent(context, action)
    }
}
