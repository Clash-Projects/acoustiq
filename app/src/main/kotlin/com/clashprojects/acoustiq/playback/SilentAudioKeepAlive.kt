package com.clashprojects.acoustiq.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Sub-audible (`-136.3 dBFS`, zero-DC `±1` LSB, gain `0.005f`) `MODE_STREAM` heartbeat
 * pinned strictly to [AudioDeviceInfo.TYPE_BUILTIN_SPEAKER] while exclusive `usbdevfs` DAC
 * playback is active.
 *
 * Adopted from PlayDepth: prevents aggressive OEM process managers (ColorOS/Realme/MIUI/HarmonyOS)
 * from killing backgrounded USB playback when AudioFlinger reports `isMusicActive == false`.
 */
class SilentAudioKeepAlive(context: Context) {

    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val running = AtomicBoolean(false)
    private var silentTrack: AudioTrack? = null
    private var writerThread: Thread? = null

    @Synchronized
    fun setActive(active: Boolean) {
        if (!active) {
            release()
            return
        }
        val existing = silentTrack
        if (existing != null && running.get() && existing.playState == AudioTrack.PLAYSTATE_PLAYING) {
            return
        }

        val speaker = audioManager
            ?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            ?.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            ?: return

        release()
        runCatching {
            val chunkFrames = SAMPLE_RATE_HZ / 10 // 100 ms chunks
            val chunkBytes = chunkFrames * 2
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(chunkBytes)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE_HZ)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minBuf * 2, chunkBytes * 2))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                return
            }

            track.preferredDevice = speaker
            track.setVolume(SUB_AUDIBLE_GAIN)
            track.play()

            val pattern = ByteArray(chunkBytes).apply {
                // Zero-DC alternating +1 / -1 LSB PCM16
                var i = 0
                while (i + 3 < size) {
                    this[i] = 0x01; this[i + 1] = 0x00
                    this[i + 2] = 0xFF.toByte(); this[i + 3] = 0xFF.toByte()
                    i += 4
                }
            }

            running.set(true)
            silentTrack = track
            writerThread = thread(name = "AcoustiQKeepAlive", isDaemon = true) {
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
                while (running.get()) {
                    val written = runCatching {
                        track.write(pattern, 0, pattern.size, AudioTrack.WRITE_BLOCKING)
                    }.getOrDefault(-1)
                    if (written < 0) break
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "KeepAlive start skipped: ${err.message}")
            release()
        }
    }

    @Synchronized
    fun release() {
        running.set(false)
        val t = silentTrack
        silentTrack = null
        val threadRef = writerThread
        writerThread = null

        runCatching { t?.pause() }
        runCatching { t?.flush() }
        threadRef?.interrupt()
        runCatching { threadRef?.join(JOIN_TIMEOUT_MS) }
        runCatching { t?.stop() }
        runCatching { t?.release() }
    }

    companion object {
        private const val TAG = "SilentAudioKeepAlive"
        private const val SAMPLE_RATE_HZ = 48_000
        private const val SUB_AUDIBLE_GAIN = 0.005f
        private const val JOIN_TIMEOUT_MS = 350L
    }
}
