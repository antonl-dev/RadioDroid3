package net.programmierecke.radiodroid2

import android.content.Context
import android.util.Log

object GoogleProviderHelper {
    @JvmStatic
    fun use(@Suppress("UNUSED_PARAMETER") ctx: Context) {
        Log.i("HLP", "Google helper not installed because compiled as FREE version.")
    }
}
