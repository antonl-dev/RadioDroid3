package io.github.antonldev.radiodroid3.station

import android.content.SharedPreferences
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StationsTabConfigTest {

    private class InMemoryPrefs : SharedPreferences {
        private val data = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
        override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) { /* No-op */ }
        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) { /* No-op */ }

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            override fun putString(key: String?, value: String?) = apply { if (key != null) data[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { /* No-op */ }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) data[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) data[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) data[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) data[key] = value }
            override fun remove(key: String?) = apply { data.remove(key) }
            override fun clear() = apply { data.clear() }
            override fun commit(): Boolean = true
            override fun apply() { /* No-op */ }
        }
    }

    @Test
    fun defaultConfig_includesAllTabsInDefaultOrder() {
        val prefs = InMemoryPrefs()
        val tabs = StationsTabConfig.activeTabs(prefs, hasLocalCountry = true)
        assertEquals(StationsTab.entries, tabs)
    }

    @Test
    fun saveAndLoad_preservesCustomOrderAndHiddenTabs_whileKeepingSearchEnabled() {
        val prefs = InMemoryPrefs()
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
        val prefs = InMemoryPrefs()
        val customized = StationsTabConfig.loadTabConfig(prefs).map {
            if (it.tab == StationsTab.LOCAL) it.copy(enabled = false) else it
        }
        StationsTabConfig.saveTabConfig(prefs, customized)
        assertFalse(StationsTabConfig.activeTabs(prefs, hasLocalCountry = true).contains(StationsTab.LOCAL))

        StationsTabConfig.resetTabConfig(prefs)
        assertTrue(StationsTabConfig.activeTabs(prefs, hasLocalCountry = true).contains(StationsTab.LOCAL))
    }
}
