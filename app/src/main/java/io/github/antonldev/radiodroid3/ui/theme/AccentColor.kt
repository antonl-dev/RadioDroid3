package io.github.antonldev.radiodroid3.ui.theme

import android.content.Context
import androidx.annotation.StringRes
import androidx.annotation.StyleRes
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.R

enum class AccentColor(
    val prefValue: String,
    @StringRes val labelResId: Int
) {
    SYSTEM("system", R.string.accent_system),
    BLUE("blue", R.string.accent_blue),
    GREEN("green", R.string.accent_green),
    YELLOW("yellow", R.string.accent_yellow),
    PURPLE("purple", R.string.accent_purple),
    TEAL("teal", R.string.accent_teal),
    RED("red", R.string.accent_red);
}

object AccentColorConfig {
    const val PREF_KEY = "accent_color"

    fun fromPrefValue(value: String?): AccentColor =
        AccentColor.entries.firstOrNull { it.prefValue == value } ?: AccentColor.SYSTEM

    fun getSelected(context: Context): AccentColor {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return fromPrefValue(prefs.getString(PREF_KEY, AccentColor.SYSTEM.prefValue))
    }

    fun isSystemDynamic(context: Context): Boolean =
        getSelected(context) == AccentColor.SYSTEM

    @StyleRes
    fun getThemeOverlayResId(accent: AccentColor, darkTheme: Boolean): Int = when (accent) {
        AccentColor.SYSTEM -> 0
        AccentColor.BLUE ->
            if (darkTheme) R.style.ThemeOverlay_RadioDroid_Accent_Blue_Dark
            else R.style.ThemeOverlay_RadioDroid_Accent_Blue
        AccentColor.GREEN ->
            if (darkTheme) R.style.ThemeOverlay_RadioDroid_Accent_Green_Dark
            else R.style.ThemeOverlay_RadioDroid_Accent_Green
        AccentColor.YELLOW ->
            if (darkTheme) R.style.ThemeOverlay_RadioDroid_Accent_Yellow_Dark
            else R.style.ThemeOverlay_RadioDroid_Accent_Yellow
        AccentColor.PURPLE ->
            if (darkTheme) R.style.ThemeOverlay_RadioDroid_Accent_Purple_Dark
            else R.style.ThemeOverlay_RadioDroid_Accent_Purple
        AccentColor.TEAL ->
            if (darkTheme) R.style.ThemeOverlay_RadioDroid_Accent_Teal_Dark
            else R.style.ThemeOverlay_RadioDroid_Accent_Teal
        AccentColor.RED ->
            if (darkTheme) R.style.ThemeOverlay_RadioDroid_Accent_Red_Dark
            else R.style.ThemeOverlay_RadioDroid_Accent_Red
    }
}
