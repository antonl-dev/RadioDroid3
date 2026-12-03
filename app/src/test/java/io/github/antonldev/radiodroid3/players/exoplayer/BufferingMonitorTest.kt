package io.github.antonldev.radiodroid3.players.exoplayer

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BufferingMonitorTest {

    @Test
    fun initialBufferingBeforeReady_doesNotCountAsStall() {
        val monitor = BufferingMonitor(stallThreshold = 3, windowMs = 60_000L)

        assertFalse(monitor.onStall(1_000L))
        assertFalse(monitor.onStall(5_000L))
        assertFalse(monitor.onStall(9_000L))
        assertFalse(monitor.onStall(13_000L))
    }

    @Test
    fun threeMidStreamStallsWithinWindow_warnsOnce() {
        val monitor = BufferingMonitor(stallThreshold = 3, windowMs = 60_000L)
        monitor.onPlaybackReady()

        assertFalse(monitor.onStall(10_000L))
        assertFalse(monitor.onStall(25_000L))
        assertTrue(monitor.onStall(40_000L))
        // Subsequent stalls in the same session do not spam warnings
        assertFalse(monitor.onStall(45_000L))
    }

    @Test
    fun burstStallsWithinMinGap_areDebouncedAsSingleStall() {
        val monitor = BufferingMonitor(stallThreshold = 3, windowMs = 60_000L, minStallGapMs = 2_000L)
        monitor.onPlaybackReady()

        assertFalse(monitor.onStall(10_000L))
        assertFalse(monitor.onStall(10_200L))
        assertFalse(monitor.onStall(10_500L))
        assertFalse(monitor.onStall(15_000L))
        assertTrue(monitor.onStall(20_000L))
    }

    @Test
    fun oldStallsOutsideWindow_arePruned() {
        val monitor = BufferingMonitor(stallThreshold = 3, windowMs = 60_000L)
        monitor.onPlaybackReady()

        assertFalse(monitor.onStall(1_000L))
        assertFalse(monitor.onStall(10_000L))
        // 80_000 is > 60_000 ms after 1_000 and 10_000, so both expire
        assertFalse(monitor.onStall(80_000L))
        assertFalse(monitor.onStall(90_000L))
        assertTrue(monitor.onStall(100_000L))
    }

    @Test
    fun reset_clearsHistoryAndAllowsWarningInNextSession() {
        val monitor = BufferingMonitor(stallThreshold = 3, windowMs = 60_000L)
        monitor.onPlaybackReady()
        assertFalse(monitor.onStall(1_000L))
        assertFalse(monitor.onStall(5_000L))
        assertTrue(monitor.onStall(9_000L))

        monitor.reset()
        // Before ready again, stalls are ignored
        assertFalse(monitor.onStall(12_000L))

        monitor.onPlaybackReady()
        assertFalse(monitor.onStall(15_000L))
        assertFalse(monitor.onStall(19_000L))
        assertTrue(monitor.onStall(23_000L))
    }
}
