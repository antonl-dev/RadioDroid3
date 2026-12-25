package io.github.antonldev.radiodroid3.station

import java.io.IOException
import java.io.Writer

/**
 * Writes stations as an M3U playlist that [M3uParser] reads back: RadioBrowser stations keep
 * their UUID in a `#RADIOBROWSERUUID:` line, custom stations only have their name and stream URL.
 */
object M3uWriter {

    @Throws(IOException::class)
    fun write(stations: List<DataRadioStation>, writer: Writer) {
        writer.write("#EXTM3U\n")
        for (station in stations) {
            if (!station.isCustomStation() && station.StationUuid.isNotBlank()) {
                writer.write("${M3uParser.M3U_UUID_PREFIX}${station.StationUuid}\n")
            }
            writer.write("#EXTINF:-1,${station.Name}\n")
            writer.write("${station.StreamUrl}\n\n")
        }
        writer.flush()
    }
}
