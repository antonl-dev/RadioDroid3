package io.github.antonldev.radiodroid3.service

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MeteredWarningBypassTest {

    private var now = 1_000_000L
    private val bypass = MeteredWarningBypass(clock = { now })

    @Test
    fun resumingSoonAfterTheWarning_skipsTheNextWarning() {
        bypass.onWarned()
        now += 5_000L

        assertTrue(bypass.consume())
    }

    @Test
    fun theBypassIsUsedOnlyOnce() {
        bypass.onWarned()
        now += 5_000L
        bypass.consume()

        assertFalse(bypass.consume())
    }

    @Test
    fun resumingAfterTheCooldown_warnsAgain() {
        bypass.onWarned()
        now += 20_000L

        assertFalse(bypass.consume())
    }

    @Test
    fun withoutAWarning_orAfterReset_warnsAgain() {
        assertFalse(bypass.consume())

        bypass.onWarned()
        bypass.reset()
        now += 5_000L
        assertFalse(bypass.consume())
    }
}
