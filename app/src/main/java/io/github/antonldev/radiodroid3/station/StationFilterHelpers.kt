package io.github.antonldev.radiodroid3.station

/**
 * Pure filtering and tag-sanitization helpers shared across station and category screens.
 */
object StationFilterHelpers {
    private val TALK_TAGS = setOf(
        "talk", "news", "speech", "spoken word", "podcast", "sports", "religion", "islam", "quran"
    )
    private val IGNORED_GENRE_TAGS = setOf("music", "radio", "fm", "am", "online", "live")

    fun isTrashTag(tag: String): Boolean {
        val trimmed = tag.trim()
        val lower = trimmed.lowercase()
        return trimmed.length < 2 ||
            lower.startsWith("#") ||
            lower.contains("http") ||
            lower.contains("www.") ||
            lower.contains(".com") ||
            lower.contains(".net") ||
            lower.contains(".org")
    }

    fun isTalkStation(tagsAll: String): Boolean {
        if (tagsAll.isBlank()) return false
        return tagsAll.split(',').any { it.trim().lowercase() in TALK_TAGS }
    }

    fun isArtistOnlyStation(name: String): Boolean {
        val lower = name.trim().lowercase()
        return lower.startsWith("exclusively ") || lower.startsWith("exclusive radio")
    }

    fun extractTopGenres(stations: List<DataRadioStation>, limit: Int = 60): List<String> {
        return stations.asSequence()
            .flatMap { it.TagsAll.split(',').asSequence() }
            .map { it.trim().lowercase() }
            .filter { !isTrashTag(it) && it !in IGNORED_GENRE_TAGS }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }
    }

    const val SEARCH_RESULT_LIMIT = 500

    /**
     * Reuse the cached remote list only when refining the same search style
     * and the previous server response was not truncated by [resultLimit].
     */
    fun shouldReuseRemoteResults(
        lastRemoteQuery: String,
        newQuery: String,
        lastSearchSucceeded: Boolean,
        sameSearchStyle: Boolean,
        lastResultCount: Int,
        resultLimit: Int = SEARCH_RESULT_LIMIT
    ): Boolean {
        return lastRemoteQuery.isNotEmpty() &&
            newQuery.startsWith(lastRemoteQuery) &&
            lastSearchSucceeded &&
            sameSearchStyle &&
            lastResultCount < resultLimit
    }

    private fun stationHasTag(station: DataRadioStation, tag: String): Boolean =
        station.TagsAll.split(',').any { it.trim().equals(tag, ignoreCase = true) }

    private fun stationMatchesCountry(station: DataRadioStation, country: String): Boolean =
        station.CountryCode.equals(country, ignoreCase = true) ||
            station.Country.contains(country, ignoreCase = true)

    private fun stationMatchesLanguage(station: DataRadioStation, language: String): Boolean =
        station.Language.split(',').any { it.trim().equals(language, ignoreCase = true) } ||
            station.Language.contains(language, ignoreCase = true)

    fun matchesExtraFilters(
        station: DataRadioStation,
        parsed: SearchQueryParser.ParsedQuery
    ): Boolean {
        if (parsed.extraTags.isNotEmpty() && !parsed.extraTags.all { stationHasTag(station, it) }) {
            return false
        }
        if (parsed.extraCountries.isNotEmpty() && !parsed.extraCountries.all { stationMatchesCountry(station, it) }) {
            return false
        }
        if (parsed.extraLanguages.isNotEmpty() && !parsed.extraLanguages.all { stationMatchesLanguage(station, it) }) {
            return false
        }
        return true
    }

    /**
     * Filters a local station list using plain name substring matching or
     * Google-style `tag:`, `country:`, and `lang:` prefixes via [SearchQueryParser].
     */
    fun matchesStructuredQuery(station: DataRadioStation, rawQuery: String): Boolean {
        val parsed = SearchQueryParser.parse(rawQuery)
        val remote = parsed.remoteQuery.trim()
        if (remote.isEmpty()) return true

        val local = parsed.localNameFilter.trim()
        val nameMatches = { filter: String ->
            filter.isEmpty() || station.Name.contains(filter, ignoreCase = true)
        }

        val primaryMatches = when (parsed.mode) {
            SearchQueryParser.SearchMode.BY_NAME -> nameMatches(remote)
            SearchQueryParser.SearchMode.BY_TAG -> stationHasTag(station, remote) && nameMatches(local)
            SearchQueryParser.SearchMode.BY_COUNTRY -> stationMatchesCountry(station, remote) && nameMatches(local)
            SearchQueryParser.SearchMode.BY_LANGUAGE -> stationMatchesLanguage(station, remote) && nameMatches(local)
        }
        return primaryMatches && matchesExtraFilters(station, parsed)
    }

    fun filterLocalStations(
        stations: List<DataRadioStation>,
        rawQuery: String
    ): List<DataRadioStation> {
        if (rawQuery.isBlank()) return stations
        return stations.filter { matchesStructuredQuery(it, rawQuery) }
    }
}
