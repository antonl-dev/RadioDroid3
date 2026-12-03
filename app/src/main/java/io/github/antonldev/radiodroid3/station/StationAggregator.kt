package io.github.antonldev.radiodroid3.station

data class StationGroup(
    val primary: DataRadioStation,
    val variants: List<DataRadioStation>
)

/**
 * Aggregates duplicate station entries that differ only by bitrate or codec.
 */
object StationAggregator {
    private val SUFFIX_PATTERN = Regex(
        """(?i)(?:\s*[-/|()\[\]]*\s*(?:\d{2,4}\s*k(?:bps)?|mp3|aac\+?|flac|ogg|opus|hq|hd)\s*[\)\]]*)+$"""
    )
    private val WHITESPACE_PATTERN = Regex("""\s+""")

    fun normalizeName(name: String): String {
        val stripped = name.trim().replace(SUFFIX_PATTERN, "").trim()
        val base = if (stripped.isNotEmpty()) stripped else name.trim()
        return base.replace(WHITESPACE_PATTERN, " ").lowercase()
    }

    fun groupStations(stations: List<DataRadioStation>): List<StationGroup> {
        if (stations.isEmpty()) return emptyList()

        val grouped = LinkedHashMap<String, MutableList<DataRadioStation>>()
        for (station in stations) {
            val key = "${normalizeName(station.Name)}|${station.CountryCode.trim().lowercase()}"
            grouped.getOrPut(key) { mutableListOf() }.add(station)
        }

        return grouped.values.map { rawVariants ->
            val sorted = rawVariants.sortedWith(
                compareByDescending<DataRadioStation> { it.Working }
                    .thenByDescending { it.Bitrate }
                    .thenByDescending { it.ClickCount }
            )
            val seenUrls = HashSet<String>()
            val uniqueVariants = sorted.filter { station ->
                val url = station.StreamUrl.trim()
                url.isEmpty() || seenUrls.add(url)
            }
            StationGroup(primary = uniqueVariants.first(), variants = uniqueVariants)
        }
    }

    /**
     * Picks the best working variant within [maxBitrateKbps], preferring higher bitrates and AAC.
     */
    fun selectVariantForLimit(
        variants: List<DataRadioStation>,
        maxBitrateKbps: Int
    ): DataRadioStation? {
        return variants
            .filter { it.Working && it.Bitrate in 1..maxBitrateKbps }
            .maxWithOrNull(
                compareBy<DataRadioStation> { it.Bitrate }
                    .thenBy { it.Codec.contains("aac", ignoreCase = true) }
                    .thenBy { it.ClickCount }
            )
    }
}
