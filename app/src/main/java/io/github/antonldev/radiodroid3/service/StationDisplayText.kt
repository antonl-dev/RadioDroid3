package io.github.antonldev.radiodroid3.service

import io.github.antonldev.radiodroid3.station.DataRadioStation

/** Text shown for a station by media controllers such as Android Auto. */
internal object StationDisplayText {
    private const val MAX_TAGS = 3

    data class NowPlaying(val title: String, val subtitle: String)

    /** Country and first tags, e.g. "Germany · rock, classic rock, metal". */
    fun subtitle(station: DataRadioStation): String {
        val tags = station.tagsAll.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(MAX_TAGS)
            .joinToString(", ")
        return listOf(station.country.trim(), tags)
            .filter { it.isNotEmpty() }
            .joinToString(" · ")
    }

    /**
     * Title and subtitle when the stream provides no separate artist and track: the live title
     * over the station name, or the station name over its subtitle so the name is not repeated.
     */
    fun nowPlaying(station: DataRadioStation, liveTitle: String?): NowPlaying {
        val title = liveTitle?.trim().orEmpty()
        return if (title.isEmpty() || title == station.name) {
            NowPlaying(station.name, subtitle(station))
        } else {
            NowPlaying(title, station.name)
        }
    }
}
