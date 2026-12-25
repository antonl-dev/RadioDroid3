package io.github.antonldev.radiodroid3.service

/**
 * Pure elapsed-realtime math for the sleep timer, free of Android framework dependencies.
 */
object SleepTimerMath {
    private const val ROUND_UP_MS = 999L
    private const val MS_PER_SECOND = 1000L

    fun computeRemainingSeconds(endElapsedMs: Long, nowElapsedMs: Long): Long {
        if (endElapsedMs <= 0L) return 0L
        val remainingMs = endElapsedMs - nowElapsedMs
        return if (remainingMs <= 0L) 0L else (remainingMs + ROUND_UP_MS) / MS_PER_SECOND
    }

    fun computeNewEndElapsedMs(
        currentEndElapsedMs: Long,
        nowElapsedMs: Long,
        secondsAdd: Int
    ): Long {
        if (secondsAdd <= 0) return currentEndElapsedMs
        val baseMs = if (currentEndElapsedMs > nowElapsedMs) currentEndElapsedMs else nowElapsedMs
        return baseMs + secondsAdd * MS_PER_SECOND
    }
}
