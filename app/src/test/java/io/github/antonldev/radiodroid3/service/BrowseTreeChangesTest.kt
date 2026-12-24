package io.github.antonldev.radiodroid3.service

import io.github.antonldev.radiodroid3.station.DataRadioStation
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BrowseTreeChangesTest {

    private fun station(uuid: String) = DataRadioStation().apply { StationUuid = uuid }

    private val favourites = MutableStateFlow(listOf(station("a")))
    private val history = MutableStateFlow(listOf(station("b")))

    // Lets the collector (and the inner collectors started by merge) run on runBlocking's thread.
    private suspend fun settle() = repeat(SETTLE_YIELDS) { yield() }

    private fun collectWhile(block: suspend () -> Unit): List<String> = runBlocking {
        val changed = mutableListOf<String>()
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            RadioDroidBrowser.browseTreeChanges(favourites, history).toList(changed)
        }
        settle()
        block()
        settle()
        job.cancel()
        changed
    }

    @Test
    fun currentLists_doNotTriggerARefresh() {
        assertEquals(emptyList<String>(), collectWhile { })
    }

    @Test
    fun changedLists_refreshTheirOwnTab() {
        val changed = collectWhile {
            favourites.value = listOf(station("a"), station("c"))
            settle()
            history.value = listOf(station("c"), station("b"))
        }

        assertEquals(
            listOf(RadioDroidBrowser.MEDIA_ID_MUSICS_FAVORITE, RadioDroidBrowser.MEDIA_ID_MUSICS_HISTORY),
            changed
        )
    }

    private companion object {
        const val SETTLE_YIELDS = 10
    }
}
