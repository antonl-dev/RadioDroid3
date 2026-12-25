package io.github.antonldev.radiodroid3.station

import io.github.antonldev.radiodroid3.testutil.InMemorySharedPreferences
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StationsTabConfigTest {

    @Test
    fun defaultConfig_includesAllTabsInDefaultOrder() {
        val prefs = InMemorySharedPreferences()
        val tabs = StationsTabConfig.activeTabs(prefs, hasLocalCountry = true)
        assertEquals(StationsTab.entries, tabs)
    }

    @Test
    fun saveAndLoad_preservesCustomOrderAndHiddenTabs_whileKeepingSearchEnabled() {
        val prefs = InMemorySharedPreferences()
        val initial = StationsTabConfig.loadTabConfig(prefs)
        val reordered = listOf(
            TabItemState(StationsTab.SEARCH, enabled = false), // Search cannot be hidden
            TabItemState(StationsTab.TAGS, enabled = true),
            TabItemState(StationsTab.LOCAL, enabled = false)
        ) + initial.filter {
            it.tab != StationsTab.SEARCH && it.tab != StationsTab.TAGS && it.tab != StationsTab.LOCAL
        }

        StationsTabConfig.saveTabConfig(prefs, reordered)
        val active = StationsTabConfig.activeTabs(prefs, hasLocalCountry = true)

        assertEquals(StationsTab.SEARCH, active[0])
        assertEquals(StationsTab.TAGS, active[1])
        assertFalse(active.contains(StationsTab.LOCAL))
        assertTrue(active.contains(StationsTab.SEARCH))
    }

    @Test
    fun resetTabConfig_restoresDefaults() {
        val prefs = InMemorySharedPreferences()
        val customized = StationsTabConfig.loadTabConfig(prefs).map {
            if (it.tab == StationsTab.LOCAL) it.copy(enabled = false) else it
        }
        StationsTabConfig.saveTabConfig(prefs, customized)
        assertFalse(StationsTabConfig.activeTabs(prefs, hasLocalCountry = true).contains(StationsTab.LOCAL))

        StationsTabConfig.resetTabConfig(prefs)
        assertTrue(StationsTabConfig.activeTabs(prefs, hasLocalCountry = true).contains(StationsTab.LOCAL))
    }
}
