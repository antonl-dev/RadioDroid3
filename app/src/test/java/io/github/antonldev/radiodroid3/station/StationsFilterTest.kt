package io.github.antonldev.radiodroid3.station

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StationsFilterTest {

    @Test
    fun shouldReuseRemoteResults_whenPrefixMatchesAndUnderLimit() {
        assertTrue(
            StationFilterHelpers.shouldReuseRemoteResults(
                lastRemoteQuery = "rad",
                newQuery = "radio",
                lastSearchSucceeded = true,
                sameSearchStyle = true,
                lastResultCount = 120,
                resultLimit = 500
            )
        )
    }

    @Test
    fun shouldNotReuseRemoteResults_whenServerResponseWasTruncatedAtLimit() {
        assertFalse(
            StationFilterHelpers.shouldReuseRemoteResults(
                lastRemoteQuery = "rad",
                newQuery = "radio",
                lastSearchSucceeded = true,
                sameSearchStyle = true,
                lastResultCount = 500,
                resultLimit = 500
            )
        )
    }

    @Test
    fun shouldNotReuseRemoteResults_whenSearchStyleChanged() {
        assertFalse(
            StationFilterHelpers.shouldReuseRemoteResults(
                lastRemoteQuery = "jazz",
                newQuery = "jazz",
                lastSearchSucceeded = true,
                sameSearchStyle = false,
                lastResultCount = 25,
                resultLimit = 500
            )
        )
    }

    @Test
    fun shouldNotReuseRemoteResults_whenPreviousSearchErrored() {
        assertFalse(
            StationFilterHelpers.shouldReuseRemoteResults(
                lastRemoteQuery = "rad",
                newQuery = "radio",
                lastSearchSucceeded = false,
                sameSearchStyle = true,
                lastResultCount = 0,
                resultLimit = 500
            )
        )
    }
}
