package io.github.antonldev.radiodroid3.ui.theme

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

class AccentColorTest {

    @Test
    fun fromPrefValue_mapsAllKnownValuesAndFallsBackToSystem() {
        assertEquals(AccentColor.SYSTEM, AccentColorConfig.fromPrefValue(null))
        assertEquals(AccentColor.SYSTEM, AccentColorConfig.fromPrefValue(""))
        assertEquals(AccentColor.SYSTEM, AccentColorConfig.fromPrefValue("unknown"))
        assertEquals(AccentColor.SYSTEM, AccentColorConfig.fromPrefValue("system"))
        assertEquals(AccentColor.BLUE, AccentColorConfig.fromPrefValue("blue"))
        assertEquals(AccentColor.GREEN, AccentColorConfig.fromPrefValue("green"))
        assertEquals(AccentColor.YELLOW, AccentColorConfig.fromPrefValue("yellow"))
        assertEquals(AccentColor.PURPLE, AccentColorConfig.fromPrefValue("purple"))
        assertEquals(AccentColor.TEAL, AccentColorConfig.fromPrefValue("teal"))
        assertEquals(AccentColor.RED, AccentColorConfig.fromPrefValue("red"))
    }

    @Test
    fun getThemeOverlayResId_returnsZeroForSystemAndDistinctNonZeroForCustomAccents() {
        assertEquals(0, AccentColorConfig.getThemeOverlayResId(AccentColor.SYSTEM, darkTheme = false))
        assertEquals(0, AccentColorConfig.getThemeOverlayResId(AccentColor.SYSTEM, darkTheme = true))

        val lightIds = mutableSetOf<Int>()
        val darkIds = mutableSetOf<Int>()
        for (accent in AccentColor.entries.filter { it != AccentColor.SYSTEM }) {
            val light = AccentColorConfig.getThemeOverlayResId(accent, darkTheme = false)
            val dark = AccentColorConfig.getThemeOverlayResId(accent, darkTheme = true)
            assertNotEquals(0, light)
            assertNotEquals(0, dark)
            assertNotEquals(light, dark)
            lightIds.add(light)
            darkIds.add(dark)
        }
        assertEquals(AccentColor.entries.size - 1, lightIds.size)
        assertEquals(AccentColor.entries.size - 1, darkIds.size)
    }
}
