package io.github.antonldev.radiodroid3

import io.github.antonldev.radiodroid3.testutil.InMemorySharedPreferences
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LoadIconsSettingTest {

    @Test
    fun iconsAreNotLoadedWhenTheSettingIsOff() {
        val prefs = InMemorySharedPreferences()
        prefs.edit().putBoolean("load_icons", false).apply()

        assertFalse(Utils.shouldLoadIcons(prefs))
    }

    @Test
    fun changingTheSettingAppliesWithoutRestart() {
        val prefs = InMemorySharedPreferences()
        prefs.edit().putBoolean("load_icons", true).apply()
        assertTrue(Utils.shouldLoadIcons(prefs))

        prefs.edit().putBoolean("load_icons", false).apply()
        assertFalse(Utils.shouldLoadIcons(prefs))

        prefs.edit().putBoolean("load_icons", true).apply()
        assertTrue(Utils.shouldLoadIcons(prefs))
    }

    @Test
    fun iconsAreLoadedByDefaultLikeTheSettingsScreenShows() {
        assertTrue(Utils.shouldLoadIcons(InMemorySharedPreferences()))
    }
}
