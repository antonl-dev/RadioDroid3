package io.github.antonldev.radiodroid3.service

/**
 * Pure elapsed-realtime math for the sleep timer, free of Android framework dependencies.
 */
object SleepTimerMath {

    fun computeRemainingSeconds(endElapsedMs: Long, nowElapsedMs: Long): Long {
        if (endElapsedMs <= 0L) return 0L
        val remainingMs = endElapsedMs - nowElapsedMs
        return if (remainingMs <= 0L) 0L else (remainingMs + 999L) / 1000L
    }

    fun computeNewEndElapsedMs(
        currentEndElapsedMs: Long,
        nowElapsedMs: Long,
        secondsAdd: Int
    ): Long {
        if (secondsAdd <= 0) return currentEndElapsedMs
        val baseMs = if (currentEndElapsedMs > nowElapsedMs) currentEndElapsedMs else nowElapsedMs
        return baseMs + secondsAdd * 1000L
    }
}
