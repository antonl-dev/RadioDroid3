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
        val localNameFilter: String,
        val extraTags: List<String> = emptyList(),
        val extraCountries: List<String> = emptyList(),
        val extraLanguages: List<String> = emptyList()
    )

    private const val GROUP_UNQUOTED_VALUE = 3

    private val PREFIX_TOKEN_REGEX = Regex(
        """(tag|country|lang|language):(?:"([^"]*)"|(\S+))""",
        RegexOption.IGNORE_CASE
    )

    fun parse(raw: String): ParsedQuery {
        val trimmed = raw.trim()
        val matches = if (trimmed.isEmpty()) emptyList() else PREFIX_TOKEN_REGEX.findAll(trimmed).toList()
        if (matches.isEmpty()) {
            return ParsedQuery(SearchMode.BY_NAME, trimmed, "")
        }

        val state = ParseAccumulator()
        val leftoverBuilder = StringBuilder()
        var cursor = 0

        for (match in matches) {
            if (match.range.first > cursor) {
                leftoverBuilder.append(trimmed, cursor, match.range.first)
            }
            cursor = match.range.last + 1
            val value = match.groupValues[2].ifEmpty { match.groupValues[GROUP_UNQUOTED_VALUE] }.trim()
            if (value.isNotEmpty()) {
                state.addToken(parseMode(match.groupValues[1]), value)
            }
        }
        if (cursor < trimmed.length) {
            leftoverBuilder.append(trimmed, cursor, trimmed.length)
        }

        val resolvedMode = state.primaryMode
        return if (resolvedMode == null) {
            ParsedQuery(SearchMode.BY_NAME, trimmed, "")
        } else {
            val localFilter = leftoverBuilder.toString().trim().replace(Regex("""\s+"""), " ")
            ParsedQuery(
                mode = resolvedMode,
                remoteQuery = state.primaryValue,
                localNameFilter = localFilter,
                extraTags = state.extraTags,
                extraCountries = state.extraCountries,
                extraLanguages = state.extraLanguages
            )
        }
    }

    private fun parseMode(prefix: String): SearchMode = when (prefix.lowercase()) {
        "tag" -> SearchMode.BY_TAG
        "country" -> SearchMode.BY_COUNTRY
        else -> SearchMode.BY_LANGUAGE
    }

    private class ParseAccumulator {
        var primaryMode: SearchMode? = null
        var primaryValue = ""
        val extraTags = ArrayList<String>()
        val extraCountries = ArrayList<String>()
        val extraLanguages = ArrayList<String>()

        fun addToken(mode: SearchMode, value: String) {
            if (primaryMode == null) {
                primaryMode = mode
                primaryValue = value
                return
            }
            when (mode) {
                SearchMode.BY_TAG -> extraTags.add(value)
                SearchMode.BY_COUNTRY -> extraCountries.add(value)
                SearchMode.BY_LANGUAGE -> extraLanguages.add(value)
                SearchMode.BY_NAME -> Unit
            }
        }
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
