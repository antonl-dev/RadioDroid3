package io.github.antonldev.radiodroid3

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FavouriteFoldersTest {

    private class InMemoryBackingStore : FoldersBackingStore {
        private var raw: String? = null
        override fun readJson(): String? = raw
        override fun writeJson(json: String) {
            raw = json
        }
    }

    @Test
    fun createRenameDeleteAndAssign_persistsAcrossReload() {
        val backing = InMemoryBackingStore()
        val folders = FavouriteFolders(backing)

        assertTrue(folders.createFolder("Chill"))
        assertFalse(folders.createFolder("chill"))
        assertFalse(folders.createFolder("   "))

        folders.assignStation("uuid-1", "Chill")
        folders.assignStation("uuid-2", "News")
        assertEquals(listOf("Chill", "News"), folders.state.value.folders)
        assertEquals("Chill", folders.state.value.assignments["uuid-1"])
        assertEquals("News", folders.state.value.assignments["uuid-2"])

        assertTrue(folders.renameFolder("Chill", "Ambient"))
        assertEquals("Ambient", folders.state.value.assignments["uuid-1"])

        folders.deleteFolder("News")
        assertNull(folders.state.value.assignments["uuid-2"])
        assertEquals(listOf("Ambient"), folders.state.value.folders)

        val reloaded = FavouriteFolders(backing)
        assertEquals(listOf("Ambient"), reloaded.state.value.folders)
        assertEquals("Ambient", reloaded.state.value.assignments["uuid-1"])
    }
}
