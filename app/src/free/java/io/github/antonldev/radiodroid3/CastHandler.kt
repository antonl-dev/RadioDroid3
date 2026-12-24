package io.github.antonldev.radiodroid3

import android.content.Context
import android.view.Menu
import android.view.MenuItem
import io.github.antonldev.radiodroid3.cast.CastAwareActivity

class CastHandler {
    val isReal: Boolean
        get() = false

    val isCastAvailable: Boolean
        get() = false

    fun setActivity(@Suppress("UNUSED_PARAMETER") activity: CastAwareActivity?) {}

    fun onCreate(@Suppress("UNUSED_PARAMETER") activity: ActivityMain?) {}

    fun onPause() {}

    fun onResume() {}

    fun getRouteItem(
        @Suppress("UNUSED_PARAMETER") context: Context,
        @Suppress("UNUSED_PARAMETER") menu: Menu
    ): MenuItem? = null

    val isCastSessionAvailable: Boolean
        get() = false

    fun playRemote(
        @Suppress("UNUSED_PARAMETER") title: String?,
        @Suppress("UNUSED_PARAMETER") url: String?,
        @Suppress("UNUSED_PARAMETER") iconurl: String?
    ) {}
}
