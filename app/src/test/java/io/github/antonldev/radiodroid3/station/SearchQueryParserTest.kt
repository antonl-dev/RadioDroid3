package io.github.antonldev.radiodroid3.station

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SearchQueryParserTest {

    @Test
    fun parse_plainNameQuery() {
        val parsed = SearchQueryParser.parse("1.fm")
        assertEquals(SearchQueryParser.SearchMode.BY_NAME, parsed.mode)
        assertEquals("1.fm", parsed.remoteQuery)
        assertEquals("", parsed.localNameFilter)
    }

    @Test
    fun parse_tagPrefixWithStationFilter() {
        val parsed = SearchQueryParser.parse("tag:house 1.fm")
        assertEquals(SearchQueryParser.SearchMode.BY_TAG, parsed.mode)
        assertEquals("house", parsed.remoteQuery)
        assertEquals("1.fm", parsed.localNameFilter)
    }

    @Test
    fun parse_quotedTagWithStationFilter() {
        val parsed = SearchQueryParser.parse("""tag:"deep house" ibiza""")
        assertEquals(SearchQueryParser.SearchMode.BY_TAG, parsed.mode)
        assertEquals("deep house", parsed.remoteQuery)
        assertEquals("ibiza", parsed.localNameFilter)
    }

    @Test
    fun parse_countryAndLanguagePrefixes() {
        val country = SearchQueryParser.parse("country:IN")
        assertEquals(SearchQueryParser.SearchMode.BY_COUNTRY, country.mode)
        assertEquals("IN", country.remoteQuery)
        assertEquals("", country.localNameFilter)

        val lang = SearchQueryParser.parse("lang:english bbc")
        assertEquals(SearchQueryParser.SearchMode.BY_LANGUAGE, lang.mode)
        assertEquals("english", lang.remoteQuery)
        assertEquals("bbc", lang.localNameFilter)
    }

    @Test
    fun formatPrefixedQuery_quotesOnlyWhenSpacesPresent() {
        assertEquals("tag:house ", SearchQueryParser.formatPrefixedQuery(SearchQueryParser.SearchMode.BY_TAG, "house"))
        assertEquals("""tag:"deep house" """, SearchQueryParser.formatPrefixedQuery(SearchQueryParser.SearchMode.BY_TAG, "deep house"))
    }
}
