package io.github.antonldev.radiodroid3.station

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.StringWriter

class M3uWriterTest {

    private val radioBrowserStation = DataRadioStation().apply {
        this.stationUuid = "11111111-2222-3333-4444-555555555555"
        this.name = "Radio One"
        this.streamUrl = "https://example.com/radio1.mp3"
    }

    private val customStation = DataRadioStation.createCustom(
        name = "My Custom Stream",
        streamUrl = "https://stream.custom.fm/live.aac"
    )

    private fun write(vararg stations: DataRadioStation): String =
        StringWriter().also { M3uWriter.write(stations.toList(), it) }.toString()

    @Test
    fun write_emitsHeaderUuidOnlyForRadioBrowserStationsAndOneBlockPerStation() {
        assertEquals(
            "#EXTM3U\n" +
                "#RADIOBROWSERUUID:11111111-2222-3333-4444-555555555555\n" +
                "#EXTINF:-1,Radio One\n" +
                "https://example.com/radio1.mp3\n\n" +
                "#EXTINF:-1,My Custom Stream\n" +
                "https://stream.custom.fm/live.aac\n\n",
            write(radioBrowserStation, customStation)
        )
    }

    @Test
    fun write_skipsTheUuidLineWhenTheUuidIsBlank() {
        val noUuid = DataRadioStation().apply {
            this.name = "Bare"
            this.streamUrl = "http://bare.example.org:8000/stream"
        }

        assertEquals("#EXTM3U\n#EXTINF:-1,Bare\nhttp://bare.example.org:8000/stream\n\n", write(noUuid))
    }

    @Test
    fun writtenPlaylist_isReadBackByM3uParser() {
        val entries = M3uParser.parse(write(radioBrowserStation, customStation).lineSequence())

        assertEquals(
            listOf(
                M3uParser.Entry(
                    "11111111-2222-3333-4444-555555555555",
                    "Radio One",
                    "https://example.com/radio1.mp3"
                ),
                M3uParser.Entry(null, "My Custom Stream", "https://stream.custom.fm/live.aac")
            ),
            entries
        )
    }
}
