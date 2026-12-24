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

    private val PREFIX_TOKEN_REGEX = Regex(
        """(tag|country|lang|language):(?:"([^"]*)"|(\S+))""",
        RegexOption.IGNORE_CASE
    )

    fun parse(raw: String): ParsedQuery {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return ParsedQuery(SearchMode.BY_NAME, "", "")
        }

        val matches = PREFIX_TOKEN_REGEX.findAll(trimmed).toList()
        if (matches.isEmpty()) {
            return ParsedQuery(SearchMode.BY_NAME, trimmed, "")
        }

        var primaryMode: SearchMode? = null
        var primaryValue = ""
        val extraTags = ArrayList<String>()
        val extraCountries = ArrayList<String>()
        val extraLanguages = ArrayList<String>()
        val leftoverBuilder = StringBuilder()
        var cursor = 0

        for (match in matches) {
            if (match.range.first > cursor) {
                leftoverBuilder.append(trimmed, cursor, match.range.first)
            }
            cursor = match.range.last + 1

            val prefix = match.groupValues[1].lowercase()
            val quotedVal = match.groupValues[2]
            val plainVal = match.groupValues[3]
            val value = quotedVal.ifEmpty { plainVal }.trim()
            if (value.isEmpty()) continue

            val mode = when (prefix) {
                "tag" -> SearchMode.BY_TAG
                "country" -> SearchMode.BY_COUNTRY
                else -> SearchMode.BY_LANGUAGE
            }
            if (primaryMode == null) {
                primaryMode = mode
                primaryValue = value
            } else {
                when (mode) {
                    SearchMode.BY_TAG -> extraTags.add(value)
                    SearchMode.BY_COUNTRY -> extraCountries.add(value)
                    SearchMode.BY_LANGUAGE -> extraLanguages.add(value)
                    SearchMode.BY_NAME -> Unit
                }
            }
        }
        if (cursor < trimmed.length) {
            leftoverBuilder.append(trimmed, cursor, trimmed.length)
        }

        val resolvedMode = primaryMode ?: return ParsedQuery(SearchMode.BY_NAME, trimmed, "")
        val localFilter = leftoverBuilder.toString().trim().replace(Regex("""\s+"""), " ")
        return ParsedQuery(
            mode = resolvedMode,
            remoteQuery = primaryValue,
            localNameFilter = localFilter,
            extraTags = extraTags,
            extraCountries = extraCountries,
            extraLanguages = extraLanguages
        )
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
