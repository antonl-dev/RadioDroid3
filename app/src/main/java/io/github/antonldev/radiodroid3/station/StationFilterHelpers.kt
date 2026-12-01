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
}
