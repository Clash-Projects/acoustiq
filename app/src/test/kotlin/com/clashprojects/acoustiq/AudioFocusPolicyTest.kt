package com.clashprojects.acoustiq

import android.media.AudioManager
import com.clashprojects.acoustiq.playback.AudioFocusAction
import com.clashprojects.acoustiq.playback.AudioFocusPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class AudioFocusPolicyTest {

    @Test
    fun gainRestoresPlayback() {
        assertEquals(AudioFocusAction.Restore, AudioFocusPolicy.actionFor(AudioManager.AUDIOFOCUS_GAIN))
    }

    @Test
    fun lossPausesPermanently() {
        assertEquals(AudioFocusAction.PausePermanently, AudioFocusPolicy.actionFor(AudioManager.AUDIOFOCUS_LOSS))
    }

    @Test
    fun lossTransientPausesTransiently() {
        assertEquals(
            AudioFocusAction.PauseTransiently,
            AudioFocusPolicy.actionFor(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT),
        )
    }

    @Test
    fun canDuckReturnsDuckAction() {
        assertEquals(
            AudioFocusAction.Duck,
            AudioFocusPolicy.actionFor(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK),
        )
    }
}
