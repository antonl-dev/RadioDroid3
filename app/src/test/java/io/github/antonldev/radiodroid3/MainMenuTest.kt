package io.github.antonldev.radiodroid3

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MainMenuTest {

    private val nothingSaved = MainMenu.Inputs(
        iconsOnlyFavouritesStyle = false,
        loadIcons = false,
        favouritesEmpty = true,
        historyEmpty = true,
        hasMpdServers = false
    )

    @Test
    fun sectionOf_mapsTheNavigationItems() {
        assertEquals(MainSection.STATIONS, MainSection.of(R.id.nav_item_stations))
        assertEquals(MainSection.FAVOURITES, MainSection.of(R.id.nav_item_starred))
        assertEquals(MainSection.HISTORY, MainSection.of(R.id.nav_item_history))
        assertEquals(MainSection.ALARMS, MainSection.of(R.id.nav_item_alarm))
        assertEquals(MainSection.OTHER, MainSection.of(R.id.nav_item_settings))
        assertEquals(MainSection.OTHER, MainSection.of(-1))
    }

    @Test
    fun stations_offerSearchSleepTimerAndCustomStation() {
        assertEquals(
            MainMenuItems(
                title = R.string.nav_item_stations,
                sleepTimer = true,
                search = true,
                addCustomStation = true,
                openAlarm = true,
                drivingMode = true
            ),
            MainMenu.itemsFor(MainSection.STATIONS, nothingSaved)
        )
    }

    @Test
    fun favourites_offerPlaylistSaveAndLoad_andDeleteOnlyWhenNotEmpty() {
        assertEquals(
            MainMenuItems(
                title = R.string.nav_item_starred,
                sleepTimer = true,
                saveTitle = R.string.nav_item_save_playlist,
                load = true,
                openAlarm = true,
                drivingMode = true
            ),
            MainMenu.itemsFor(MainSection.FAVOURITES, nothingSaved)
        )
        assertEquals(
            R.string.action_delete_favorites,
            MainMenu.itemsFor(MainSection.FAVOURITES, nothingSaved.copy(favouritesEmpty = false)).deleteTitle
        )
    }

    @Test
    fun favourites_offerTheOtherLayoutThanTheCurrentOne() {
        val iconsOnly = MainMenu.itemsFor(
            MainSection.FAVOURITES,
            nothingSaved.copy(iconsOnlyFavouritesStyle = true, loadIcons = true)
        )
        assertEquals(true to false, iconsOnly.listView to iconsOnly.iconsView)

        val list = MainMenu.itemsFor(MainSection.FAVOURITES, nothingSaved.copy(loadIcons = true))
        assertEquals(false to true, list.listView to list.iconsView)

        val noIcons = MainMenu.itemsFor(MainSection.FAVOURITES, nothingSaved)
        assertEquals(false to false, noIcons.listView to noIcons.iconsView)
    }

    @Test
    fun history_offersSave_andDeleteOnlyWhenNotEmpty() {
        assertEquals(
            MainMenuItems(
                title = R.string.nav_item_history,
                sleepTimer = true,
                saveTitle = R.string.nav_item_save_history_playlist,
                openAlarm = true,
                drivingMode = true
            ),
            MainMenu.itemsFor(MainSection.HISTORY, nothingSaved)
        )
        assertEquals(
            R.string.action_delete_history,
            MainMenu.itemsFor(MainSection.HISTORY, nothingSaved.copy(historyEmpty = false)).deleteTitle
        )
    }

    @Test
    fun alarms_offerAddAlarm() {
        assertEquals(
            MainMenuItems(title = R.string.nav_item_alarm, addAlarm = true, drivingMode = true),
            MainMenu.itemsFor(MainSection.ALARMS, nothingSaved)
        )
    }

    @Test
    fun otherSections_hideEverythingAndKeepTheTitle() {
        assertEquals(MainMenuItems(), MainMenu.itemsFor(MainSection.OTHER, nothingSaved))
    }

    @Test
    fun mpd_isShownInEverySectionOnceAServerIsConfigured() {
        for (section in MainSection.entries) {
            assertEquals(true, MainMenu.itemsFor(section, nothingSaved.copy(hasMpdServers = true)).mpd, "$section")
        }
    }
}
