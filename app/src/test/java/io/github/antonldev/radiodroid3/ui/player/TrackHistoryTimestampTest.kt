package io.github.antonldev.radiodroid3.ui.player

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TrackHistoryTimestampTest {

    @Test
    fun formatCompactTrackTimestamp_formatsRangesCompactly() {
        val now = 1_700_000_000_000L
        assertEquals("", formatCompactTrackTimestamp(0L, now))
        assertEquals("now", formatCompactTrackTimestamp(now - 30_000L, now))
        assertEquals("now", formatCompactTrackTimestamp(now + 5_000L, now))
        assertEquals("4m", formatCompactTrackTimestamp(now - 4 * 60_000L, now))
        assertEquals("6h", formatCompactTrackTimestamp(now - 6 * 3_600_000L, now))
        assertEquals("2d", formatCompactTrackTimestamp(now - 2 * 86_400_000L, now))
    }
}
