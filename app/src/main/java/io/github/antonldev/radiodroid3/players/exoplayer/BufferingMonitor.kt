package io.github.antonldev.radiodroid3.players.exoplayer

/**
 * Tracks mid-stream buffering stalls and audio underruns within a sliding time window
 * and signals once per playback session when a stream is starving too frequently.
 */
internal class BufferingMonitor(
    private val stallThreshold: Int = DEFAULT_STALL_THRESHOLD,
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val minStallGapMs: Long = DEFAULT_MIN_STALL_GAP_MS
) {
    private val stallTimestamps = ArrayDeque<Long>()
    private var hasStartedPlaying = false
    private var hasWarned = false
    private var lastRecordedStallMs = Long.MIN_VALUE

    fun reset() {
        stallTimestamps.clear()
        hasStartedPlaying = false
        hasWarned = false
        lastRecordedStallMs = Long.MIN_VALUE
    }

    fun onPlaybackReady() {
        hasStartedPlaying = true
    }

    /**
     * Records a buffering or audio-underrun stall at [nowMs].
     * Returns true once per session when mid-stream stalls reach [stallThreshold] within [windowMs].
     */
    fun onStall(nowMs: Long): Boolean {
        val withinMinGap = lastRecordedStallMs != Long.MIN_VALUE && nowMs - lastRecordedStallMs < minStallGapMs
        if (!hasStartedPlaying || hasWarned || withinMinGap) return false
        lastRecordedStallMs = nowMs

        while (stallTimestamps.isNotEmpty() && nowMs - stallTimestamps.first() > windowMs) {
            stallTimestamps.removeFirst()
        }
        stallTimestamps.addLast(nowMs)

        val shouldWarn = stallTimestamps.size >= stallThreshold
        if (shouldWarn) {
            hasWarned = true
        }
        return shouldWarn
    }

    companion object {
        const val DEFAULT_STALL_THRESHOLD = 3
        const val DEFAULT_WINDOW_MS = 60_000L
        const val DEFAULT_MIN_STALL_GAP_MS = 2_000L
    }
}
