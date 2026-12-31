package io.github.antonldev.radiodroid3.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AlarmWatchdogTest {

    private var pending: Runnable? = null
    private var pendingDelayMs = 0L
    private var fallbacks = 0
    private var playerReportsPlaying = false

    private val scheduler = object : AlarmWatchdog.Scheduler {
        override fun schedule(delayMs: Long, task: Runnable) {
            pending = task
            pendingDelayMs = delayMs
        }

        override fun cancel(task: Runnable) {
            if (pending === task) pending = null
        }
    }

    private val watchdog = AlarmWatchdog(GRACE_MS, scheduler, isPlaying = { playerReportsPlaying }) { fallbacks++ }

    private fun elapseGrace() {
        val task = pending ?: error("no check scheduled")
        pending = null
        task.run()
    }

    @Test
    fun arm_schedulesCheckAfterGracePeriod() {
        watchdog.arm()

        assertTrue(watchdog.isArmed)
        assertEquals(GRACE_MS, pendingDelayMs)
        assertEquals(0, fallbacks)
    }

    @Test
    fun stationThatNeverPlays_ringsFallbackOnce() {
        watchdog.arm()
        watchdog.onBuffering()

        elapseGrace()

        assertEquals(1, fallbacks)
        assertFalse(watchdog.isArmed)
        assertNull(pending)
    }

    @Test
    fun stationThatPlays_cancelsTheCheck() {
        watchdog.arm()
        watchdog.onPlaying()

        assertNull(pending)
        assertTrue(watchdog.isArmed)
        assertEquals(0, fallbacks)
    }

    @Test
    fun streamThatDropsAfterPlaying_ringsWhenItDoesNotRecover() {
        watchdog.arm()
        watchdog.onPlaying()
        watchdog.onBuffering()

        elapseGrace()

        assertEquals(1, fallbacks)
    }

    @Test
    fun streamThatRecoversWithinGrace_doesNotRing() {
        watchdog.arm()
        watchdog.onPlaying()
        watchdog.onBuffering()
        watchdog.onPlaying()

        assertNull(pending)
        assertEquals(0, fallbacks)
    }

    @Test
    fun repeatedBuffering_keepsTheFirstDeadline() {
        watchdog.arm()
        val first = pending
        watchdog.onBuffering()

        assertTrue(first === pending)
    }

    @Test
    fun checkWhileThePlayerReportsPlaying_doesNotRing() {
        // A missed "playing" event must not ring the fallback over a station that plays.
        watchdog.arm()
        playerReportsPlaying = true

        elapseGrace()

        assertEquals(0, fallbacks)
        assertTrue(watchdog.isArmed)
    }

    @Test
    fun afterAFalseAlarmCheck_aLaterDropIsStillCaught() {
        watchdog.arm()
        playerReportsPlaying = true
        elapseGrace()

        playerReportsPlaying = false
        watchdog.onBuffering()
        elapseGrace()

        assertEquals(1, fallbacks)
    }

    @Test
    fun playbackFailure_ringsImmediately() {
        watchdog.arm()

        watchdog.onPlaybackFailed()

        assertEquals(1, fallbacks)
        assertNull(pending)
        assertFalse(watchdog.isArmed)
    }

    @Test
    fun disarm_cancelsWithoutRinging() {
        watchdog.arm()

        watchdog.disarm()
        watchdog.onPlaybackFailed()

        assertNull(pending)
        assertEquals(0, fallbacks)
        assertFalse(watchdog.isArmed)
    }

    @Test
    fun eventsWhileNotArmed_areIgnored() {
        watchdog.onBuffering()
        watchdog.onPlaybackFailed()
        watchdog.onPaused(PauseReason.METERED_CONNECTION)

        assertNull(pending)
        assertEquals(0, fallbacks)
    }

    @Test
    fun pauseByUserOrOtherApp_endsWatchWithoutRinging() {
        for (reason in listOf(PauseReason.USER, PauseReason.FOCUS_LOSS)) {
            watchdog.arm()
            watchdog.onPaused(reason)
            assertFalse(watchdog.isArmed, "$reason")
            assertNull(pending, "$reason")
        }
        assertEquals(0, fallbacks)
    }

    @Test
    fun pauseThatSilencesTheAlarm_ringsImmediately() {
        for (reason in listOf(PauseReason.BECAME_NOISY, PauseReason.METERED_CONNECTION)) {
            watchdog.arm()
            watchdog.onPaused(reason)
        }
        assertEquals(2, fallbacks)
    }

    @Test
    fun transientFocusLoss_waitsWithoutRinging() {
        watchdog.arm()
        watchdog.onPlaying()

        watchdog.onPaused(PauseReason.FOCUS_LOSS_TRANSIENT)

        assertTrue(watchdog.isArmed)
        assertNull(pending)
        assertEquals(0, fallbacks)
    }

    private companion object {
        const val GRACE_MS = 30_000L
    }
}
