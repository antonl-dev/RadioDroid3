package io.github.antonldev.radiodroid3.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SleepTimerTest {

    private var now = 100_000L
    private var pendingTick: Runnable? = null
    private var pendingDelayMs = 0L
    private var alarmAt: Long? = null
    private var changes = 0
    private var expirations = 0

    private val ticker = object : SleepTimer.Ticker {
        override fun schedule(delayMs: Long, tick: Runnable) {
            pendingTick = tick
            pendingDelayMs = delayMs
        }

        override fun cancel(tick: Runnable) {
            if (pendingTick === tick) pendingTick = null
        }
    }

    private val alarm = object : SleepTimer.WakeUpAlarm {
        override fun set(atElapsedMs: Long) {
            alarmAt = atElapsedMs
        }

        override fun cancel() {
            alarmAt = null
        }
    }

    private val timer = SleepTimer(
        clock = { now },
        ticker = ticker,
        alarm = alarm,
        onChange = { changes++ },
        onExpired = { expirations++ }
    )

    /** Moves the clock one second ahead and runs the tick due then. */
    private fun tickOneSecond() {
        val tick = pendingTick ?: error("no tick scheduled")
        pendingTick = null
        now += pendingDelayMs
        tick.run()
    }

    @Test
    fun isInactiveUntilStarted() {
        assertEquals(0L, timer.remainingSeconds())
        assertNull(pendingTick)
        assertNull(alarmAt)
    }

    @Test
    fun add_startsCountingDownAndSetsTheWakeUpAlarm() {
        timer.add(60)

        assertEquals(60L, timer.remainingSeconds())
        assertEquals(160_000L, alarmAt)
        assertEquals(1, changes)
        assertEquals(1_000L, pendingDelayMs)
    }

    @Test
    fun add_whileRunning_extendsTheDeadline() {
        timer.add(60)
        now += 10_000L

        timer.add(60)

        assertEquals(110L, timer.remainingSeconds())
        assertEquals(220_000L, alarmAt)
    }

    @Test
    fun add_ignoresNonPositiveDurations() {
        timer.add(0)
        timer.add(-5)

        assertEquals(0L, timer.remainingSeconds())
        assertEquals(0, changes)
        assertNull(pendingTick)
    }

    @Test
    fun ticksEverySecondThenExpiresOnce() {
        timer.add(3)

        tickOneSecond()
        assertEquals(2L, timer.remainingSeconds())
        tickOneSecond()
        tickOneSecond()

        assertEquals(1 + 3, changes)
        assertEquals(1, expirations)
        assertNull(pendingTick)
    }

    @Test
    fun clear_stopsTheCountdownAndTheAlarm() {
        timer.add(60)

        timer.clear()

        assertEquals(0L, timer.remainingSeconds())
        assertNull(pendingTick)
        assertNull(alarmAt)
        assertEquals(2, changes)
    }

    @Test
    fun onAlarm_expiresOnlyWhenTheDeadlineIsWithinASecond() {
        timer.add(60)

        now += 58_000L
        timer.onAlarm()
        assertEquals(0, expirations)

        now += 1_000L
        timer.onAlarm()
        assertEquals(1, expirations)
    }

    @Test
    fun onAlarm_afterClear_doesNothing() {
        timer.add(60)
        timer.clear()
        now += 60_000L

        timer.onAlarm()

        assertEquals(0, expirations)
    }
}
