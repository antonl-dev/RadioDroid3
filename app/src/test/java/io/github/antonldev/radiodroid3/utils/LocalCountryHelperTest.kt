package io.github.antonldev.radiodroid3.utils

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Locale

class LocalCountryHelperTest {

    @Test
    fun resolveCountryCode_respectsAutoOverrideAndNone() {
        assertEquals("IN", LocalCountryHelper.resolveCountryCode(LocalCountryHelper.VALUE_AUTO, "in"))
        assertEquals("DE", LocalCountryHelper.resolveCountryCode("de", "in"))
        assertNull(LocalCountryHelper.resolveCountryCode(LocalCountryHelper.VALUE_NONE, "in"))
        assertNull(LocalCountryHelper.resolveCountryCode(LocalCountryHelper.VALUE_AUTO, null))
    }

    @Test
    fun buildCountryOptions_startsWithAutoAndNoneAndIncludesIsoCountries() {
        val (entries, values) = LocalCountryHelper.buildCountryOptions(Locale.US)
        assertEquals(entries.size, values.size)
        assertEquals(LocalCountryHelper.VALUE_AUTO, values[0])
        assertEquals(LocalCountryHelper.VALUE_NONE, values[1])
        assertTrue(values.contains("IN"))
        assertTrue(values.contains("US"))
    }
}
