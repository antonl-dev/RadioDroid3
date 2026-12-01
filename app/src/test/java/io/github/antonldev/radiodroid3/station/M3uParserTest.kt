package io.github.antonldev.radiodroid3.station

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class M3uParserTest {

    @Test
    fun parse_supportsRadioBrowserUuidEntriesAndStandardExtInfWithoutUuid() {
        val m3u = """
            #EXTM3U
            #RADIOBROWSERUUID:11111111-2222-3333-4444-555555555555
            #EXTINF:-1,Radio One
            https://example.com/radio1.mp3

            #EXTINF:-1,My Custom Stream
            https://stream.custom.fm/live.aac

            http://bare.example.org:8000/stream
        """.trimIndent()

        val entries = M3uParser.parse(m3u.lineSequence())
        assertEquals(3, entries.size)

        assertEquals("11111111-2222-3333-4444-555555555555", entries[0].uuid)
        assertEquals("Radio One", entries[0].name)
        assertEquals("https://example.com/radio1.mp3", entries[0].streamUrl)

        assertNull(entries[1].uuid)
        assertEquals("My Custom Stream", entries[1].name)
        assertEquals("https://stream.custom.fm/live.aac", entries[1].streamUrl)

        assertNull(entries[2].uuid)
        assertNull(entries[2].name)
        assertEquals("http://bare.example.org:8000/stream", entries[2].streamUrl)
    }

    @Test
    fun parse_preservesUuidOnlyEntries() {
        val m3u = """
            #RADIOBROWSERUUID:aaaa-bbbb
            #RADIOBROWSERUUID:cccc-dddd
        """.trimIndent()

        val entries = M3uParser.parse(m3u.lineSequence())
        assertEquals(2, entries.size)
        assertEquals("aaaa-bbbb", entries[0].uuid)
        assertNull(entries[0].streamUrl)
        assertEquals("cccc-dddd", entries[1].uuid)
        assertNull(entries[1].streamUrl)
    }
}
