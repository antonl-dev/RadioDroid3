package io.github.antonldev.radiodroid3.database

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.StringReader
import java.util.concurrent.TimeUnit

class StationDirectorySyncManagerTest {

    @Test
    fun streamStationsIntoBatches_parsesAndBatchesCorrectly() {
        val json = """
            [
              {"stationuuid":"u1","name":"Station One","url":"https://a.example/1","tags":"house,deep house","countrycode":"DE","language":"english","bitrate":192,"clickcount":500,"lastcheckok":1,"ssl_error":0,"hls":0},
              {"stationuuid":"u2","name":"Station Two","url":"https://a.example/2","tags":"jazz","countrycode":"US","language":"english","bitrate":128,"clickcount":120,"lastcheckok":0,"ssl_error":1,"hls":1},
              {"stationuuid":"","name":"Missing Uuid","url":"https://a.example/3"}
            ]
        """.trimIndent()

        val batches = mutableListOf<List<DirectoryStationEntity>>()
        val total = StationDirectorySyncManager.streamStationsIntoBatches(
            reader = StringReader(json),
            batchSize = 1
        ) { batch ->
            batches.add(batch)
        }

        assertEquals(2, total)
        assertEquals(2, batches.size)
        assertEquals("Station One", batches[0][0].name)
        assertTrue(batches[0][0].working)
        assertFalse(batches[0][0].sslError)
        assertFalse(batches[1][0].working)
        assertTrue(batches[1][0].sslError)
        assertTrue(batches[1][0].hls)
    }

    @Test
    fun syncIntervalMs_returnsExpectedDurations() {
        assertEquals(TimeUnit.DAYS.toMillis(1), StationDirectorySyncManager.syncIntervalMs("daily"))
        assertEquals(TimeUnit.DAYS.toMillis(3), StationDirectorySyncManager.syncIntervalMs("3days"))
        assertEquals(TimeUnit.DAYS.toMillis(7), StationDirectorySyncManager.syncIntervalMs("weekly"))
        assertEquals(Long.MAX_VALUE, StationDirectorySyncManager.syncIntervalMs("off"))
    }

    @Test
    fun isDirectoryFresh_expiresOldDataAfterGraceWindow() {
        val now = TimeUnit.DAYS.toMillis(30)
        val twoDaysAgo = now - TimeUnit.DAYS.toMillis(2)
        val tenDaysAgo = now - TimeUnit.DAYS.toMillis(10)

        assertTrue(StationDirectorySyncManager.isDirectoryFresh(twoDaysAgo, now, "daily"))
        assertFalse(StationDirectorySyncManager.isDirectoryFresh(tenDaysAgo, now, "daily"))
        assertTrue(StationDirectorySyncManager.isDirectoryFresh(tenDaysAgo, now, "weekly"))
        assertFalse(StationDirectorySyncManager.isDirectoryFresh(twoDaysAgo, now, "off"))
    }
}
