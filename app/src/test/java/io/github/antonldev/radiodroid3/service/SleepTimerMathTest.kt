package io.github.antonldev.radiodroid3.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SleepTimerMathTest {

    @Test
    fun computeRemainingSeconds_returnsZeroWhenUnsetOrExpired() {
        assertEquals(0L, SleepTimerMath.computeRemainingSeconds(0L, 10_000L))
        assertEquals(0L, SleepTimerMath.computeRemainingSeconds(10_000L, 10_000L))
        assertEquals(0L, SleepTimerMath.computeRemainingSeconds(9_500L, 10_000L))
    }

    @Test
    fun computeRemainingSeconds_roundsUpPartialSecond() {
        assertEquals(1L, SleepTimerMath.computeRemainingSeconds(10_001L, 10_000L))
        assertEquals(30L, SleepTimerMath.computeRemainingSeconds(40_000L, 10_000L))
    }

    @Test
    fun computeNewEndElapsedMs_startsFromNowWhenInactiveOrExpired() {
        assertEquals(70_000L, SleepTimerMath.computeNewEndElapsedMs(0L, 10_000L, 60))
        assertEquals(70_000L, SleepTimerMath.computeNewEndElapsedMs(5_000L, 10_000L, 60))
    }

    @Test
    fun computeNewEndElapsedMs_extendsActiveDeadline() {
        assertEquals(130_000L, SleepTimerMath.computeNewEndElapsedMs(70_000L, 10_000L, 60))
    }
}
