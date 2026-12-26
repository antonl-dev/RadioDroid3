package io.github.antonldev.radiodroid3.alarm

/** Arithmetic for snoozed alarms, kept apart from AlarmManager so it can be tested. */
object AlarmSnooze {
    /** Alarm ids are small, positive numbers; snoozes use their own range of request codes. */
    private const val REQUEST_CODE_BASE = 100_000
    private const val MS_PER_MINUTE = 60_000L

    fun requestCode(alarmId: Int): Int = REQUEST_CODE_BASE + alarmId

    fun triggerAtMs(nowMs: Long, minutes: Int): Long = nowMs + minutes * MS_PER_MINUTE
}
