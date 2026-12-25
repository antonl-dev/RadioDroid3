package io.github.antonldev.radiodroid3.service

import android.media.AudioManager
import io.github.antonldev.radiodroid3.service.AudioFocusPolicy.Reaction
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AudioFocusPolicyTest {

    private fun react(change: Int, pausedFor: PauseReason = PauseReason.NONE, isPlaying: Boolean = true) =
        AudioFocusPolicy.react(change, pausedFor, isPlaying)

    @Test
    fun gain_afterTransientLoss_resumesAtFullVolume() {
        assertEquals(
            Reaction(resume = true, volume = AudioFocusPolicy.FULL_VOLUME),
            react(AudioManager.AUDIOFOCUS_GAIN, PauseReason.FOCUS_LOSS_TRANSIENT, isPlaying = false)
        )
    }

    @Test
    fun gain_afterOtherPauses_onlyRestoresVolume() {
        for (reason in listOf(PauseReason.NONE, PauseReason.USER, PauseReason.FOCUS_LOSS)) {
            assertEquals(
                Reaction(volume = AudioFocusPolicy.FULL_VOLUME),
                react(AudioManager.AUDIOFOCUS_GAIN, reason),
                "paused for $reason"
            )
        }
    }

    @Test
    fun loss_pausesWhilePlaying() {
        assertEquals(Reaction(pauseFor = PauseReason.FOCUS_LOSS), react(AudioManager.AUDIOFOCUS_LOSS))
        assertEquals(
            Reaction(pauseFor = PauseReason.FOCUS_LOSS_TRANSIENT),
            react(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        )
    }

    @Test
    fun loss_whenNotPlaying_doesNothing() {
        assertEquals(Reaction(), react(AudioManager.AUDIOFOCUS_LOSS, isPlaying = false))
        assertEquals(Reaction(), react(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, isPlaying = false))
    }

    @Test
    fun transientLossThatCanDuck_lowersTheVolume() {
        assertEquals(
            Reaction(volume = AudioFocusPolicy.DUCK_VOLUME),
            react(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        )
    }

    @Test
    fun otherChanges_doNothing() {
        assertEquals(Reaction(), react(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT))
    }
}
