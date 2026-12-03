package io.github.antonldev.radiodroid3.station

import android.content.SharedPreferences
import io.github.antonldev.radiodroid3.R

enum class StationsTab(
    val id: String,
    val titleRes: Int,
    val canHide: Boolean = true
) {
    LOCAL("local", R.string.action_local),
    TOP_CLICK("top_click", R.string.action_top_click),
    TOP_VOTE("top_vote", R.string.action_top_vote),
    CHANGED_LATELY("changed_lately", R.string.action_changed_lately),
    CURRENTLY_HEARD("currently_heard", R.string.action_currently_playing),
    TAGS("tags", R.string.action_tags),
    COUNTRIES("countries", R.string.action_countries),
    LANGUAGES("languages", R.string.action_languages),
    SEARCH("search", R.string.action_search, canHide = false);

    companion object {
        fun fromId(id: String): StationsTab? = entries.firstOrNull { it.id == id }
    }
}

data class TabItemState(
    val tab: StationsTab,
    val enabled: Boolean
)

/**
 * Persists user-customized ordering and visibility of Stations tabs.
 */
object StationsTabConfig {
    const val PREF_TAB_ORDER = "stations_tab_order"
    const val PREF_HIDDEN_TABS = "stations_hidden_tabs"

    fun loadTabConfig(prefs: SharedPreferences): List<TabItemState> {
        val rawOrder = prefs.getString(PREF_TAB_ORDER, null).orEmpty()
        val hiddenIds = prefs.getString(PREF_HIDDEN_TABS, null)
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?: emptySet()

        val ordered = LinkedHashSet<StationsTab>()
        if (rawOrder.isNotBlank()) {
            rawOrder.split(',').forEach { id ->
                StationsTab.fromId(id.trim())?.let { ordered.add(it) }
            }
        }
        // Append any newly added or missing tabs in default order.
        StationsTab.entries.forEach { ordered.add(it) }

        return ordered.map { tab ->
            TabItemState(
                tab = tab,
                enabled = !tab.canHide || tab.id !in hiddenIds
            )
        }
    }

    fun saveTabConfig(prefs: SharedPreferences, items: List<TabItemState>) {
        val order = items.joinToString(",") { it.tab.id }
        val hidden = items.filter { it.tab.canHide && !it.enabled }.joinToString(",") { it.tab.id }
        prefs.edit()
            .putString(PREF_TAB_ORDER, order)
            .putString(PREF_HIDDEN_TABS, hidden)
            .apply()
    }

    fun resetTabConfig(prefs: SharedPreferences) {
        prefs.edit()
            .remove(PREF_TAB_ORDER)
            .remove(PREF_HIDDEN_TABS)
            .apply()
    }

    fun activeTabs(prefs: SharedPreferences, hasLocalCountry: Boolean): List<StationsTab> {
        return loadTabConfig(prefs)
            .filter { it.enabled && (hasLocalCountry || it.tab != StationsTab.LOCAL) }
            .map { it.tab }
    }
}
