package io.github.antonldev.radiodroid3.ui.components

import io.github.antonldev.radiodroid3.station.DataRadioStation
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StationCardTest {

    private fun station(uuid: String): DataRadioStation =
        DataRadioStation().apply { StationUuid = uuid }

    @Test
    fun isStationOrVariantCurrent_matchesPrimaryOrAnyVariant() {
        val primary = station("uuid-primary")
        val alt = station("uuid-alt")
        val other = station("uuid-other")

        assertFalse(isStationOrVariantCurrent(null, primary, listOf(primary, alt)))
        assertTrue(isStationOrVariantCurrent("uuid-primary", primary, listOf(primary, alt)))
        assertTrue(isStationOrVariantCurrent("uuid-alt", primary, listOf(primary, alt)))
        assertFalse(isStationOrVariantCurrent("uuid-other", primary, listOf(primary, alt)))
        assertFalse(isStationOrVariantCurrent(other.StationUuid, primary, emptyList()))
    }
}
