package com.clashprojects.acoustiq.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager

/**
 * Pure Kotlin audio focus state transitions (adopted from LastWave `AudioFocusPolicy`).
 *
 * Explicitly differentiates [PauseTransiently] (phone calls, assistant -> resume on gain)
 * from [PausePermanently] (user started another media app -> never steal focus back).
 */
enum class AudioFocusAction {
    Restore,
    PausePermanently,
    PauseTransiently,
    Duck,
    KeepPlaying,
}

object AudioFocusPolicy {
    const val DUCK_VOLUME = 0.25f
    const val UNITY_VOLUME = 1.0f

    fun actionFor(focusChange: Int): AudioFocusAction = when (focusChange) {
        AudioManager.AUDIOFOCUS_GAIN -> AudioFocusAction.Restore
        AudioManager.AUDIOFOCUS_LOSS -> AudioFocusAction.PausePermanently
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> AudioFocusAction.PauseTransiently
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> AudioFocusAction.Duck
        else -> AudioFocusAction.KeepPlaying
    }
}

/**
 * Android [AudioManager] focus coordinator wrapping [AudioFocusPolicy].
 */
class AudioFocusController(
    context: Context,
    private val onResumeFromTransientLoss: () -> Unit,
    private val onPause: (permanent: Boolean) -> Unit,
    private val onDuckGainChanged: (Float) -> Unit,
) {
    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    @Volatile
    private var hasFocus = false

    @Volatile
    private var pausedTransiently = false

    @Volatile
    private var ducked = false

    private val focusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (AudioFocusPolicy.actionFor(focusChange)) {
            AudioFocusAction.Restore -> {
                hasFocus = true
                if (ducked) {
                    ducked = false
                    onDuckGainChanged(AudioFocusPolicy.UNITY_VOLUME)
                }
                if (pausedTransiently) {
                    pausedTransiently = false
                    onResumeFromTransientLoss()
                }
            }

            AudioFocusAction.PausePermanently -> {
                hasFocus = false
                pausedTransiently = false
                if (ducked) {
                    ducked = false
                    onDuckGainChanged(AudioFocusPolicy.UNITY_VOLUME)
                }
                onPause(true)
            }

            AudioFocusAction.PauseTransiently -> {
                pausedTransiently = true
                onPause(false)
            }

            AudioFocusAction.Duck -> {
                ducked = true
                onDuckGainChanged(AudioFocusPolicy.DUCK_VOLUME)
            }

            AudioFocusAction.KeepPlaying -> Unit
        }
    }

    private val focusRequest: AudioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        )
        .setAcceptsDelayedFocusGain(true)
        .setWillPauseWhenDucked(false)
        .setOnAudioFocusChangeListener(focusListener)
        .build()

    fun requestFocus(): Boolean {
        val manager = audioManager ?: return true
        if (hasFocus) return true
        val res = manager.requestAudioFocus(focusRequest)
        hasFocus = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        pausedTransiently = false
        return hasFocus || res == AudioManager.AUDIOFOCUS_REQUEST_DELAYED
    }

    fun abandonFocus() {
        pausedTransiently = false
        if (ducked) {
            ducked = false
            onDuckGainChanged(AudioFocusPolicy.UNITY_VOLUME)
        }
        if (hasFocus) {
            hasFocus = false
            audioManager?.abandonAudioFocusRequest(focusRequest)
        }
    }

    fun clearTransientPauseFlag() {
        pausedTransiently = false
    }
}
