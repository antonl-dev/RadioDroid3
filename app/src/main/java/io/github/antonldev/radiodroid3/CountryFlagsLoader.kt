package io.github.antonldev.radiodroid3

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat

class CountryFlagsLoader private constructor() {

    fun getFlagResId(context: Context, countryCode: String?): Int {
        if (countryCode.isNullOrBlank()) return 0
        val resources = context.resources
        val resourceName = "flag_" + countryCode.lowercase()
        return resources.getIdentifier(resourceName, "drawable", context.packageName)
    }

    fun getFlag(context: Context, countryCode: String?): Drawable? {
        val resourceId = getFlagResId(context, countryCode)
        return if (resourceId != 0) ContextCompat.getDrawable(context, resourceId) else null
    }

    companion object {
        @JvmStatic
        val instance: CountryFlagsLoader = CountryFlagsLoader()
    }
}
