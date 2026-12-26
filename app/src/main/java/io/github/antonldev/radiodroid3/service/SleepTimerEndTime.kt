package io.github.antonldev.radiodroid3.service

import java.util.Calendar
import java.util.TimeZone

/** What the user picked in the sleep timer dialog. */
sealed class SleepTimerChoice {
    /** Seconds from [nowMs] until playback should stop. */
    abstract fun seconds(nowMs: Long, timeZone: TimeZone = TimeZone.getDefault()): Int

    data class Duration(val minutes: Int) : SleepTimerChoice() {
        override fun seconds(nowMs: Long, timeZone: TimeZone): Int = minutes * SECONDS_PER_MINUTE
    }

    data class EndTime(val hour: Int, val minute: Int) : SleepTimerChoice() {
        override fun seconds(nowMs: Long, timeZone: TimeZone): Int =
            SleepTimerEndTime.secondsUntil(nowMs, hour, minute, timeZone)
    }

    private companion object {
        const val SECONDS_PER_MINUTE = 60
    }
}

/** Wall-clock arithmetic for a sleep timer set to stop at a time of day. */
object SleepTimerEndTime {
    data class HourMinute(val hour: Int, val minute: Int)

    private const val MS_PER_SECOND = 1000L
    private const val ROUNDING_MINUTES = 5

    /**
     * Seconds from [nowMs] until the next [hour]:[minute] in [timeZone]. A time that has
     * already passed today, or is the current minute, means tomorrow. Daylight saving
     * changes are counted in real time.
     */
    fun secondsUntil(nowMs: Long, hour: Int, minute: Int, timeZone: TimeZone = TimeZone.getDefault()): Int {
        val target = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMinute = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (!target.after(nowMinute)) target.add(Calendar.DAY_OF_MONTH, 1)
        val ms = target.timeInMillis - nowMs
        return ((ms + MS_PER_SECOND - 1) / MS_PER_SECOND).toInt()
    }

    /** Wall-clock time at which a timer with [remainingSeconds] left stops. */
    fun endsAtMs(nowMs: Long, remainingSeconds: Long): Long = nowMs + remainingSeconds * MS_PER_SECOND

    /** [minutesAhead] from now, rounded up to the next multiple of five minutes. */
    fun suggestedEnd(nowMs: Long, minutesAhead: Int, timeZone: TimeZone = TimeZone.getDefault()): HourMinute {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            add(Calendar.MINUTE, minutesAhead)
            val hasSeconds = get(Calendar.SECOND) > 0 || get(Calendar.MILLISECOND) > 0
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (hasSeconds) add(Calendar.MINUTE, 1)
            val extra = (ROUNDING_MINUTES - get(Calendar.MINUTE) % ROUNDING_MINUTES) % ROUNDING_MINUTES
            add(Calendar.MINUTE, extra)
        }
        return HourMinute(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
    }
}
