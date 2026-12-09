package io.github.antonldev.radiodroid3

import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.station.M3uParser
import io.github.antonldev.radiodroid3.station.SearchQueryParser
import io.github.antonldev.radiodroid3.station.StationAggregator
import io.github.antonldev.radiodroid3.station.StationFilterHelpers
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * Deterministic fuzz tests exercising parsers, aggregators, and filters
 * with malformed, boundary, and randomized inputs to catch uncaught exceptions.
 */
internal class FuzzTest {

    private val alphabet = (
        "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789" +
            " \t\n\r,.:;\"'[]{}-_/#?&=!@*()\\|`~🎧📻日本語"
        ).toCharArray()

    private fun Random.nextFuzzString(maxLen: Int = 120): String {
        val len = nextInt(0, maxLen + 1)
        return buildString(len) {
            repeat(len) { append(alphabet[nextInt(alphabet.size)]) }
        }
    }

    private fun Random.nextFuzzStation(): DataRadioStation = DataRadioStation().apply {
        StationUuid = nextFuzzString(40)
        Name = nextFuzzString(80)
        StreamUrl = nextFuzzString(100)
        HomePageUrl = nextFuzzString(100)
        IconUrl = nextFuzzString(100)
        Country = nextFuzzString(40)
        CountryCode = nextFuzzString(8)
        State = nextFuzzString(40)
        Language = nextFuzzString(40)
        TagsAll = nextFuzzString(100)
        Codec = listOf("", "MP3", "AAC", "FLAC", "OGG", nextFuzzString(12))[nextInt(6)]
        Bitrate = listOf(-100, -1, 0, 32, 128, 320, Int.MAX_VALUE, Int.MIN_VALUE)[nextInt(8)]
        Votes = nextInt()
        ClickCount = nextInt()
        Working = nextBoolean()
        SslError = nextBoolean()
    }

    @Test
    fun fuzzDecodeJson_neverThrowsUncaughtException() {
        val rng = Random(42)
        val edgeCases = listOf(
            "",
            "null",
            "{}",
            "[]",
            "[null, {}, {\"name\": null, \"bitrate\": \"bad\"}]",
            "{\"stationuuid\": 123, \"votes\": 99999999999999999999}",
            "[{\"name\":\"Test\",\"url\":\"http://x\",\"bitrate\":-1"
        )
        for (input in edgeCases) {
            assertNotNull(DataRadioStation.DecodeJson(input))
        }
        repeat(400) {
            val raw = if (rng.nextBoolean()) {
                rng.nextFuzzString(200)
            } else {
                "[{\"name\":\"${rng.nextFuzzString(30).replace("\"", "")}\",\"bitrate\":${rng.nextInt()}}]"
            }
            assertNotNull(DataRadioStation.DecodeJson(raw))
        }
    }

    @Test
    fun fuzzStationAggregatorAndFilters_neverThrow() {
        val rng = Random(42)
        repeat(300) {
            val count = rng.nextInt(0, 35)
            val stations = List(count) { rng.nextFuzzStation() }
            val grouped = StationAggregator.groupStations(stations)
            assertNotNull(grouped)
            val genres = StationFilterHelpers.extractTopGenres(stations)
            assertNotNull(genres)
            for (station in stations) {
                StationFilterHelpers.isTalkStation(station.TagsAll)
                StationFilterHelpers.isArtistOnlyStation(station.Name)
            }
        }
    }

    @Test
    fun fuzzSearchQueryParserAndM3uParser_neverThrow() {
        val rng = Random(42)
        val prefixes = listOf("", "tag:", "country:", "lang:", "tag:\"\"", "country:\"")
        repeat(500) {
            val query = prefixes[rng.nextInt(prefixes.size)] + rng.nextFuzzString(80)
            val parsed = SearchQueryParser.parse(query)
            assertNotNull(parsed)

            val m3uBody = buildString {
                repeat(rng.nextInt(0, 12)) {
                    when (rng.nextInt(4)) {
                        0 -> appendLine("#EXTM3U")
                        1 -> appendLine("#RADIOBROWSERUUID:${rng.nextFuzzString(40)}")
                        2 -> appendLine("#EXTINF:-1,${rng.nextFuzzString(50)}")
                        else -> appendLine(rng.nextFuzzString(90))
                    }
                }
            }
            assertNotNull(M3uParser.parse(m3uBody.lineSequence()))
            Utils.urlIndicatesHlsStream(rng.nextFuzzString(100))
        }
    }
}
