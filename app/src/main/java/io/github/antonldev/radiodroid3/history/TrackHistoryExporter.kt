package io.github.antonldev.radiodroid3.history

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Formats [TrackHistoryEntry] items as RFC-4180 CSV for user export.
 */
object TrackHistoryExporter {

    private fun csvEscape(value: String): String {
        val needsQuotes = value.contains(',') ||
            value.contains('"') ||
            value.contains('\n') ||
            value.contains('\r')
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    fun toCsv(entries: List<TrackHistoryEntry>): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val sb = StringBuilder()
        sb.append("PlayedAtUTC,Artist,Track,Title,StationUUID\n")
        for (entry in entries) {
            val timestamp = if (entry.startTime.time > 0L) {
                dateFormat.format(entry.startTime)
            } else {
                ""
            }
            sb.append(csvEscape(timestamp)).append(',')
                .append(csvEscape(entry.artist)).append(',')
                .append(csvEscape(entry.track)).append(',')
                .append(csvEscape(entry.title)).append(',')
                .append(csvEscape(entry.stationUuid)).append('\n')
        }
        return sb.toString()
    }
}
