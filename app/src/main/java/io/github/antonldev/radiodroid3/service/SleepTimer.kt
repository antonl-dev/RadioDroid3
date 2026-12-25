package io.github.antonldev.radiodroid3.service

/**
 * Stops playback when its deadline passes. Ticks every second so listeners can show the
 * remaining time, and keeps a [WakeUpAlarm] set at the deadline so Doze cannot delay the stop.
 * Call it from one thread (the main thread in the player service).
 */
class SleepTimer(
    /** Elapsed realtime in milliseconds, including deep sleep. */
    private val clock: () -> Long,
    private val ticker: Ticker,
    private val alarm: WakeUpAlarm,
    /** Called when the remaining time changes: started, extended, ticked or cleared. */
    private val onChange: () -> Unit,
    private val onExpired: () -> Unit
) {

    interface Ticker {
        fun schedule(delayMs: Long, tick: Runnable)
        fun cancel(tick: Runnable)
    }

    interface WakeUpAlarm {
        fun set(atElapsedMs: Long)
        fun cancel()
    }

    @Volatile
    private var endElapsedMs = 0L

    private val tick = object : Runnable {
        override fun run() {
            if (endElapsedMs <= 0L) return
            val remaining = remainingSeconds()
            onChange()
            if (remaining <= 0L) {
                onExpired()
            } else {
                ticker.schedule(TICK_MS, this)
            }
        }
    }

    fun remainingSeconds(): Long = SleepTimerMath.computeRemainingSeconds(endElapsedMs, clock())

    /** Starts the timer, or extends it while it runs. */
    fun add(seconds: Int) {
        if (seconds <= 0) return
        ticker.cancel(tick)
        endElapsedMs = SleepTimerMath.computeNewEndElapsedMs(endElapsedMs, clock(), seconds)
        alarm.set(endElapsedMs)
        onChange()
        ticker.schedule(TICK_MS, tick)
    }

    fun clear() {
        ticker.cancel(tick)
        alarm.cancel()
        endElapsedMs = 0L
        onChange()
    }

    /** Handles the wake-up alarm; tolerates it firing up to a second early. */
    fun onAlarm() {
        val end = endElapsedMs
        if (end > 0L && clock() >= end - TICK_MS) {
            onExpired()
        }
    }

    private companion object {
        const val TICK_MS = 1_000L
    }
}
