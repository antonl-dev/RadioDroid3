package io.github.antonldev.radiodroid3.alarm

/**
 * Calls [attempt] up to [attempts] times, with [pause] between tries, and returns the first
 * non-null result, or null when every try failed.
 */
internal suspend fun <T> firstNonNull(
    attempts: Int,
    pause: suspend () -> Unit,
    attempt: suspend () -> T?
): T? {
    for (i in 1..attempts) {
        attempt()?.let { return it }
        if (i < attempts) pause()
    }
    return null
}
