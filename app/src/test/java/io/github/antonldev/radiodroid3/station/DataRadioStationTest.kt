package io.github.antonldev.radiodroid3.station

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DataRadioStationTest {

    @Test
    fun formatShortcutLabel_truncatesLongNamesWithEllipsis() {
        assertEquals("SomaFM Groove Salad", DataRadioStation.formatShortcutLabel("SomaFM Groove Salad"))
        assertEquals("Radio", DataRadioStation.formatShortcutLabel("   "))

        val longName = "Radio Paradise Main Mix (EU) 320k AAC"
        val formatted = DataRadioStation.formatShortcutLabel(longName)
        assertTrue(formatted.length <= DataRadioStation.MAX_SHORTCUT_LABEL_LENGTH)
        assertTrue(formatted.endsWith("…"))
    }
}
