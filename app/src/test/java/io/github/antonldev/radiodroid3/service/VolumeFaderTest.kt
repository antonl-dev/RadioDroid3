package io.github.antonldev.radiodroid3.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VolumeFaderTest {

    private class FakeFade(
        val from: Float,
        val to: Float,
        val durationMs: Long,
        val onUpdate: (Float) -> Unit,
        val onEnd: () -> Unit
    ) : VolumeFader.Fade {
        var canceled = false
        override fun cancel() {
            canceled = true
        }

        fun finish() {
            onUpdate(to)
            if (!canceled) onEnd()
        }
    }

    private val volumes = mutableListOf<Float>()
    private val fades = mutableListOf<FakeFade>()

    private val fader = VolumeFader(
        setVolume = { volumes.add(it) },
        startFade = { from, to, durationMs, onUpdate, onEnd ->
            FakeFade(from, to, durationMs, onUpdate, onEnd).also { fades.add(it) }
        }
    )

    @Test
    fun fadeDuration_prefersTheAlarmFadeForAlarms() {
        assertEquals(VolumeFader.ALARM_FADE_IN_MS, VolumeFader.fadeInDurationMs(true, true, false))
        assertEquals(VolumeFader.NORMAL_FADE_IN_MS, VolumeFader.fadeInDurationMs(true, false, true))
        assertEquals(VolumeFader.NORMAL_FADE_IN_MS, VolumeFader.fadeInDurationMs(false, true, true))
        assertNull(VolumeFader.fadeInDurationMs(false, true, false))
        assertNull(VolumeFader.fadeInDurationMs(true, false, false))
    }

    @Test
    fun fade_startsFromTheGivenVolume() {
        fader.fade(100f, 0f, 220L)

        assertEquals(listOf(100f), volumes)
        assertEquals(220L, fades.single().durationMs)
        fades.single().finish()
        assertEquals(listOf(100f, 0f), volumes)
    }

    @Test
    fun anewFade_cancelsTheRunningOne_andItsEndActionIsSkipped() {
        var ended = false
        fader.fade(100f, 0f, 220L) { ended = true }

        fader.fade(0f, 100f, 350L)

        assertTrue(fades[0].canceled)
        fades[0].finish()
        assertFalse(ended)
    }

    @Test
    fun cancelingAFadeThatEndsSynchronously_skipsItsEndAction() {
        // ValueAnimator.cancel() calls onAnimationEnd before returning.
        var ended = false
        val eager = VolumeFader(setVolume = {}) { _, _, _, _, onEnd -> VolumeFader.Fade { onEnd() } }
        eager.fade(100f, 0f, 220L) { ended = true }

        eager.cancel()

        assertFalse(ended)
    }

    @Test
    fun plannedFadeIn_runsOnceWhenPlaybackStarts() {
        fader.planFadeIn(15_000L)

        assertTrue(fader.fadeInIfPlanned(100f))
        assertFalse(fader.fadeInIfPlanned(100f))

        val fade = fades.single()
        assertEquals(0f, fade.from)
        assertEquals(100f, fade.to)
        assertEquals(15_000L, fade.durationMs)
    }

    @Test
    fun cancel_dropsThePlannedFadeIn() {
        fader.planFadeIn(350L)
        fader.fade(100f, 0f, 220L)

        fader.cancel()

        assertTrue(fades.single().canceled)
        assertFalse(fader.fadeInIfPlanned(100f))
    }
}
