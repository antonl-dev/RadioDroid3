package io.github.antonldev.radiodroid3.service

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator

/**
 * Fades the player volume: out before switching station, in once the next stream plays
 * (longer when an alarm starts it). One fade runs at a time; a new fade cancels the running
 * one and skips its end action.
 */
class VolumeFader(
    private val setVolume: (Float) -> Unit,
    private val startFade: FadeStarter
) {

    fun interface Fade {
        fun cancel()
    }

    fun interface FadeStarter {
        fun start(from: Float, to: Float, durationMs: Long, onUpdate: (Float) -> Unit, onEnd: () -> Unit): Fade
    }

    private var running: Fade? = null
    private var plannedFadeInMs: Long? = null

    fun fade(from: Float, to: Float, durationMs: Long, onEnd: (() -> Unit)? = null) {
        cancelRunning()
        setVolume(from)
        var self: Fade? = null
        self = startFade.start(from, to, durationMs, setVolume) {
            if (running === self) {
                running = null
                onEnd?.invoke()
            }
        }
        running = self
    }

    /** Makes the next [fadeInIfPlanned] fade in over [durationMs]. */
    fun planFadeIn(durationMs: Long) {
        plannedFadeInMs = durationMs
    }

    /** Starts the planned fade-in up to [volume]; returns false when none was planned. */
    fun fadeInIfPlanned(volume: Float): Boolean {
        val durationMs = plannedFadeInMs ?: return false
        plannedFadeInMs = null
        fade(0f, volume, durationMs)
        return true
    }

    /** Stops the running fade and drops the planned fade-in. */
    fun cancel() {
        cancelRunning()
        plannedFadeInMs = null
    }

    // Cleared before canceling: ValueAnimator.cancel() calls onAnimationEnd synchronously.
    private fun cancelRunning() {
        val fade = running
        running = null
        fade?.cancel()
    }

    companion object {
        const val NORMAL_FADE_IN_MS = 350L
        const val ALARM_FADE_IN_MS = 15_000L

        /** How long the next stream fades in, or null to start it at full volume. */
        fun fadeInDurationMs(isAlarm: Boolean, alarmFadeEnabled: Boolean, smoothFadeEnabled: Boolean): Long? =
            when {
                isAlarm && alarmFadeEnabled -> ALARM_FADE_IN_MS
                smoothFadeEnabled -> NORMAL_FADE_IN_MS
                else -> null
            }

        /** A fader driven by [ValueAnimator], on the calling thread's looper. */
        fun animating(setVolume: (Float) -> Unit) = VolumeFader(setVolume) { from, to, durationMs, onUpdate, onEnd ->
            val animator = ValueAnimator.ofFloat(from, to).apply {
                duration = durationMs
                addUpdateListener { onUpdate(it.animatedValue as Float) }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) = onEnd()
                })
                start()
            }
            Fade { animator.cancel() }
        }
    }
}
