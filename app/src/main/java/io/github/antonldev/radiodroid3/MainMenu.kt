package io.github.antonldev.radiodroid3

import android.view.Menu
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import androidx.appcompat.widget.SearchView
import androidx.appcompat.widget.Toolbar

/** The top-level screens of [ActivityMain] that have their own toolbar actions. */
enum class MainSection {
    STATIONS, FAVOURITES, HISTORY, ALARMS, OTHER;

    companion object {
        fun of(@IdRes navigationItemId: Int): MainSection = when (navigationItemId) {
            R.id.nav_item_stations -> STATIONS
            R.id.nav_item_starred -> FAVOURITES
            R.id.nav_item_history -> HISTORY
            R.id.nav_item_alarm -> ALARMS
            else -> OTHER
        }
    }
}

/**
 * Which toolbar actions [ActivityMain] shows. A null title leaves the toolbar title as it is;
 * a null [saveTitle] or [deleteTitle] hides that action.
 */
data class MainMenuItems(
    @StringRes val title: Int? = null,
    val sleepTimer: Boolean = false,
    val search: Boolean = false,
    val addCustomStation: Boolean = false,
    @StringRes val saveTitle: Int? = null,
    val load: Boolean = false,
    val listView: Boolean = false,
    val iconsView: Boolean = false,
    @StringRes val deleteTitle: Int? = null,
    val addAlarm: Boolean = false,
    val openAlarm: Boolean = false,
    val drivingMode: Boolean = false,
    val reorderFavorites: Boolean = false,
    val mpd: Boolean = false,
    val nowPlaying: Boolean = false
)

object MainMenu {

    data class Inputs(
        val iconsOnlyFavouritesStyle: Boolean,
        val loadIcons: Boolean,
        val favouritesEmpty: Boolean,
        val historyEmpty: Boolean,
        val hasMpdServers: Boolean,
        val isTv: Boolean = false
    )

    fun itemsFor(section: MainSection, inputs: Inputs): MainMenuItems {
        val items = when (section) {
            MainSection.STATIONS -> MainMenuItems(
                title = R.string.nav_item_stations,
                sleepTimer = true,
                search = true,
                addCustomStation = true,
                openAlarm = true,
                drivingMode = true
            )
            MainSection.FAVOURITES -> MainMenuItems(
                title = R.string.nav_item_starred,
                sleepTimer = true,
                saveTitle = R.string.nav_item_save_playlist,
                load = true,
                // Offer the layout that is not the current one.
                listView = inputs.iconsOnlyFavouritesStyle,
                iconsView = !inputs.iconsOnlyFavouritesStyle && inputs.loadIcons,
                deleteTitle = R.string.action_delete_favorites.takeUnless { inputs.favouritesEmpty },
                openAlarm = true,
                drivingMode = true,
                reorderFavorites = !inputs.favouritesEmpty
            )
            MainSection.HISTORY -> MainMenuItems(
                title = R.string.nav_item_history,
                sleepTimer = true,
                saveTitle = R.string.nav_item_save_history_playlist,
                deleteTitle = R.string.action_delete_history.takeUnless { inputs.historyEmpty },
                openAlarm = true,
                drivingMode = true
            )
            MainSection.ALARMS -> MainMenuItems(
                title = R.string.nav_item_alarm,
                addAlarm = true,
                drivingMode = true
            )
            MainSection.OTHER -> MainMenuItems()
        }
        return items.copy(
            mpd = inputs.hasMpdServers,
            nowPlaying = inputs.isTv,
            drivingMode = items.drivingMode && !inputs.isTv
        )
    }

    fun applyTo(menu: Menu, toolbar: Toolbar, items: MainMenuItems) {
        menu.findItem(R.id.action_set_sleep_timer)?.isVisible = items.sleepTimer
        menu.findItem(R.id.action_add_custom_station)?.isVisible = items.addCustomStation
        menu.findItem(R.id.action_reorder_favorites)?.isVisible = items.reorderFavorites
        menu.findItem(R.id.action_load)?.isVisible = items.load
        menu.findItem(R.id.action_list_view)?.isVisible = items.listView
        menu.findItem(R.id.action_icons_view)?.isVisible = items.iconsView
        menu.findItem(R.id.action_add_alarm)?.isVisible = items.addAlarm
        menu.findItem(R.id.action_open_alarm)?.isVisible = items.openAlarm
        menu.findItem(R.id.action_driving_mode)?.isVisible = items.drivingMode
        menu.findItem(R.id.action_mpd)?.isVisible = items.mpd
        menu.findItem(R.id.action_now_playing)?.isVisible = items.nowPlaying
        menu.findItem(R.id.action_save)?.let { save ->
            save.isVisible = items.saveTitle != null
            items.saveTitle?.let(save::setTitle)
        }
        menu.findItem(R.id.action_delete)?.let { delete ->
            delete.isVisible = items.deleteTitle != null
            items.deleteTitle?.let(delete::setTitle)
        }
        menu.findItem(R.id.action_search)?.let { search ->
            search.isVisible = items.search
            if (items.search) {
                search.actionView?.isActivated = true
                search.actionView?.isFocusable = true
                (search.actionView as? SearchView)?.setIconifiedByDefault(false)
            }
        }
        items.title?.let(toolbar::setTitle)
    }
}
