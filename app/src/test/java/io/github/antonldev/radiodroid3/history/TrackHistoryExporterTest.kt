package io.github.antonldev.radiodroid3.history

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.Date

class TrackHistoryExporterTest {

    @Test
    fun toCsv_formatsHeaderAndEscapesSpecialCharacters() {
        val entry = TrackHistoryEntry().apply {
            startTime = Date(1700000000000L)
            artist = "Artist, \"The\""
            track = "Song Title"
            title = "Artist, \"The\" - Song Title"
            stationUuid = "uuid-123"
        }

        val csv = TrackHistoryExporter.toCsv(listOf(entry))
        val expected = "PlayedAtUTC,Artist,Track,Title,StationUUID\n" +
            "2023-11-14T22:13:20Z,\"Artist, \"\"The\"\"\",Song Title,\"Artist, \"\"The\"\" - Song Title\",uuid-123\n"
        assertEquals(expected, csv)
    }
}
