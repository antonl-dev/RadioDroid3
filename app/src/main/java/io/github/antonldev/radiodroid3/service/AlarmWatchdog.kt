package io.github.antonldev.radiodroid3.service

/**
 * Makes sure a radio alarm is heard. Once [arm]ed, the station must be playing within
 * [graceMs]; if it never starts, stops playing for longer than that, or fails outright,
 * [onFallback] runs once so a local alarm sound can take over.
 *
 * When the grace period ends, [isPlaying] (the player's actual state) has the last word,
 * so a missed "playing" event never rings the fallback over a station that plays.
 *
 * The watch ends without fallback when the user (or another app taking audio focus)
 * stops or pauses playback, or when the alarm's playing time is over ([disarm]).
 */
class AlarmWatchdog(
    private val graceMs: Long,
    private val scheduler: Scheduler,
    private val isPlaying: () -> Boolean = { false },
    private val onFallback: () -> Unit
) {
    interface Scheduler {
        fun schedule(delayMs: Long, task: Runnable)
        fun cancel(task: Runnable)
    }

    var isArmed: Boolean = false
        private set

    private var checkPending = false
    private val check = Runnable {
        checkPending = false
        if (isArmed && !isPlaying()) fire()
    }

    /** An alarm has just asked the player to start. */
    fun arm() {
        cancelCheck()
        isArmed = true
        scheduleCheck()
    }

    fun onPlaying() {
        cancelCheck()
    }

    /** The player is connecting or buffering: it must be playing again within the grace period. */
    fun onBuffering() {
        if (isArmed && !checkPending) scheduleCheck()
    }

    /** The player gave up (error, or stopped by itself). */
    fun onPlaybackFailed() {
        if (isArmed) fire()
    }

    fun onPaused(reason: PauseReason) {
        if (!isArmed) return
        when (reason) {
            // Headphones or speaker gone, or a metered-connection pause: the alarm went silent.
            PauseReason.BECAME_NOISY, PauseReason.METERED_CONNECTION -> fire()
            // A call or a short notification: playback comes back by itself.
            PauseReason.FOCUS_LOSS_TRANSIENT -> cancelCheck()
            PauseReason.USER, PauseReason.FOCUS_LOSS, PauseReason.NONE -> disarm()
        }
    }

    /** Ends the watch without ringing. */
    fun disarm() {
        isArmed = false
        cancelCheck()
    }

    private fun fire() {
        disarm()
        onFallback()
    }

    private fun scheduleCheck() {
        checkPending = true
        scheduler.schedule(graceMs, check)
    }

    private fun cancelCheck() {
        if (checkPending) {
            checkPending = false
            scheduler.cancel(check)
        }
    }
}
