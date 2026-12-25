package io.github.antonldev.radiodroid3.station

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.io.Reader
import java.io.StringReader

class M3uImporterTest {

    private fun serverStation(uuid: String) = DataRadioStation().apply {
        this.stationUuid = uuid
        this.name = "Server $uuid"
        this.streamUrl = "http://server/$uuid"
    }

    @Test
    fun import_resolvesRadioBrowserUuidsThroughTheLookup() {
        val known = serverStation("uuid-1")
        val requested = mutableListOf<List<String>>()
        val importer = M3uImporter { uuids ->
            requested.add(uuids)
            listOf(known)
        }

        val playlist = """
            #EXTM3U
            #RADIOBROWSERUUID:uuid-1
            #EXTINF:-1,Old name
            http://old/stream
            #RADIOBROWSERUUID:uuid-1
            #EXTINF:-1,Duplicate
            http://old/stream
        """.trimIndent()

        val stations = importer.import(StringReader(playlist))!!

        assertEquals(listOf(listOf("uuid-1")), requested)
        assertEquals(2, stations.size)
        assertSame(known, stations[0])
    }

    @Test
    fun import_keepsUnknownEntriesAsCustomStations() {
        val importer = M3uImporter { emptyList() }

        val playlist = """
            #RADIOBROWSERUUID:gone
            #EXTINF:-1,My radio
            http://my/stream
            http://bare/stream
        """.trimIndent()

        val stations = importer.import(StringReader(playlist))!!

        assertEquals(listOf("My radio", "http://bare/stream"), stations.map { it.name })
        assertEquals(listOf("http://my/stream", "http://bare/stream"), stations.map { it.streamUrl })
        assertTrue(stations.all { it.isCustomStation() })
    }

    @Test
    fun import_skipsEntriesWithoutStreamWhenTheServerDoesNotKnowThem() {
        val importer = M3uImporter { null }

        val stations = importer.import(StringReader("#RADIOBROWSERUUID:gone\n"))!!

        assertEquals(emptyList<DataRadioStation>(), stations)
    }

    @Test
    fun import_doesNotQueryTheServerWithoutRadioBrowserUuids() {
        var queried = false
        val importer = M3uImporter {
            queried = true
            emptyList()
        }
        val custom = DataRadioStation.createCustom("Custom", "http://custom/stream")

        val stations = importer.import(
            StringReader("${M3uParser.M3U_UUID_PREFIX}${custom.stationUuid}\nhttp://custom/stream\n")
        )!!

        assertEquals(false, queried)
        assertEquals(listOf("http://custom/stream"), stations.map { it.streamUrl })
    }

    @Test
    fun import_returnsNullWhenThePlaylistCannotBeRead() {
        val importer = M3uImporter { emptyList() }
        val broken = object : Reader() {
            override fun read(cbuf: CharArray, off: Int, len: Int): Int = throw IOException("broken")
            override fun close() = Unit
        }

        assertNull(importer.import(broken))
    }
}
