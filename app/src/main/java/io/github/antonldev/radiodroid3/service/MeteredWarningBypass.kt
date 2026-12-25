package io.github.antonldev.radiodroid3.service

/**
 * After playback pauses to warn about a metered connection, resuming within [cooldownMs]
 * means the listener chose to go on: that resume skips the warning.
 */
class MeteredWarningBypass(
    private val clock: () -> Long = System::currentTimeMillis,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS
) {
    private var warnedAtMs = 0L

    fun onWarned() {
        warnedAtMs = clock()
    }

    /** True when the warning was shown within the cooldown; the bypass is used up either way. */
    fun consume(): Boolean {
        val warnedAt = warnedAtMs
        warnedAtMs = 0L
        return warnedAt > 0L && clock() - warnedAt in 1 until cooldownMs
    }

    fun reset() {
        warnedAtMs = 0L
    }

    private companion object {
        const val DEFAULT_COOLDOWN_MS = 20_000L
    }
}
