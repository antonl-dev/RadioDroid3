package io.github.antonldev.radiodroid3.utils

import java.util.Locale

/**
 * Resolves the effective Local-tab country code from user preference and auto-detection.
 */
object LocalCountryHelper {
    const val PREF_KEY = "local_country_code"
    const val VALUE_AUTO = "AUTO"
    const val VALUE_NONE = "NONE"

    fun resolveCountryCode(prefValue: String?, autoDetectedCode: String?): String? {
        return when {
            prefValue == VALUE_NONE -> null
            !prefValue.isNullOrBlank() && prefValue != VALUE_AUTO && prefValue.length == 2 ->
                prefValue.uppercase(Locale.ROOT)
            else -> autoDetectedCode?.takeIf { it.length == 2 }?.uppercase(Locale.ROOT)
        }
    }

    fun buildCountryOptions(
        displayLocale: Locale = Locale.getDefault()
    ): Pair<Array<CharSequence>, Array<CharSequence>> {
        val countries = Locale.getISOCountries()
            .map { code ->
                val name = Locale.Builder().setRegion(code).build()
                    .getDisplayCountry(displayLocale).ifBlank { code }
                code to "$name ($code)"
            }
            .sortedBy { it.second.lowercase(displayLocale) }

        val entries = ArrayList<CharSequence>(countries.size + 2).apply {
            add("Automatic (SIM / network / locale)")
            add("Hide Local tab")
            countries.forEach { add(it.second) }
        }
        val values = ArrayList<CharSequence>(countries.size + 2).apply {
            add(VALUE_AUTO)
            add(VALUE_NONE)
            countries.forEach { add(it.first) }
        }
        return entries.toTypedArray() to values.toTypedArray()
    }
}
