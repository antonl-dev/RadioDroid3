package io.github.antonldev.radiodroid3.station

/**
 * Parses Google-style structured station search queries such as:
 * - `tag:house 1.fm`
 * - `tag:"deep house" ibiza`
 * - `country:IN radio`
 * - `lang:english news`
 */
object SearchQueryParser {

    enum class SearchMode {
        BY_NAME,
        BY_TAG,
        BY_COUNTRY,
        BY_LANGUAGE
    }

    data class ParsedQuery(
        val mode: SearchMode,
        val remoteQuery: String,
        val localNameFilter: String
    )

    private val PREFIX_REGEX = Regex(
        """^(tag|country|lang|language):(?:"([^"]*)"|(\S+))(?:\s+(.*))?$""",
        RegexOption.IGNORE_CASE
    )

    fun parse(raw: String): ParsedQuery {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return ParsedQuery(SearchMode.BY_NAME, "", "")
        }

        val match = PREFIX_REGEX.matchEntire(trimmed)
        if (match != null) {
            val prefix = match.groupValues[1].lowercase()
            val quotedVal = match.groupValues[2]
            val plainVal = match.groupValues[3]
            val value = quotedVal.ifEmpty { plainVal }.trim()
            val rest = match.groupValues[4].trim()

            if (value.isNotEmpty()) {
                val mode = when (prefix) {
                    "tag" -> SearchMode.BY_TAG
                    "country" -> SearchMode.BY_COUNTRY
                    else -> SearchMode.BY_LANGUAGE
                }
                return ParsedQuery(mode, value, rest)
            }
        }

        return ParsedQuery(SearchMode.BY_NAME, trimmed, "")
    }

    fun formatPrefixedQuery(mode: SearchMode, value: String): String {
        val trimmed = value.trim()
        val prefix = when (mode) {
            SearchMode.BY_TAG -> "tag"
            SearchMode.BY_COUNTRY -> "country"
            SearchMode.BY_LANGUAGE -> "lang"
            SearchMode.BY_NAME -> return trimmed
        }
        val formattedVal = if (trimmed.any { it.isWhitespace() }) "\"$trimmed\"" else trimmed
        return "$prefix:$formattedVal "
    }
}
