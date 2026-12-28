package io.github.antonldev.radiodroid3.utils

import android.content.Context
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.preference.PreferenceManager

enum class HapticCategory(val prefKey: String) {
    PLAYER("haptics_player"),
    FAVORITE("haptics_favorite"),
    ALARMS("haptics_alarms"),
    EQUALIZER("haptics_equalizer")
}

/**
 * Centralizes optional haptic feedback with a master toggle and per-feature toggles.
 */
object HapticHelper {
    const val PREF_ENABLED = "haptics_enabled"

    fun isMasterEnabled(context: Context): Boolean =
        PreferenceManager.getDefaultSharedPreferences(context).getBoolean(PREF_ENABLED, true)

    fun isEnabled(context: Context, category: HapticCategory): Boolean {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return prefs.getBoolean(PREF_ENABLED, true) && prefs.getBoolean(category.prefKey, true)
    }

    fun performClick(view: View, category: HapticCategory) {
        if (!isEnabled(view.context, category)) return
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
    }

    fun performTick(view: View, category: HapticCategory) {
        if (!isEnabled(view.context, category)) return
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun performToggle(view: View, category: HapticCategory, checked: Boolean) {
        if (!isEnabled(view.context, category)) return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (checked) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(constant)
    }
}
