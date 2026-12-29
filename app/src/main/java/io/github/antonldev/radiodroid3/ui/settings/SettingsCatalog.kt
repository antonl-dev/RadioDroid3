package io.github.antonldev.radiodroid3.ui.settings

import android.content.Context
import android.os.Build
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.utils.DevicePerformance
import io.github.antonldev.radiodroid3.utils.LocalCountryHelper

internal fun buildSettingsCategories(context: Context): List<SettingsCategory> = listOf(
    buildAppearanceCategory(context),
    buildStartupCategory(context),
    buildInteractionCategory(context),
    buildPlayerCategory(context),
    buildAlarmCategory(context),
    buildRecordingsCategory(context),
    buildMpdCategory(context),
    buildConnectivityCategory(context),
    buildOtherCategory(context)
)

internal fun arrayEntries(context: Context, entriesRes: Int, valuesRes: Int): List<Pair<String, String>> {
    val entries = context.resources.getStringArray(entriesRes)
    val values = context.resources.getStringArray(valuesRes)
    return entries.indices.map { i -> values[i] to entries[i] }
}

private fun buildAppearanceCategory(context: Context): SettingsCategory = SettingsCategory(
    key = "pref_category_ui",
    title = context.getString(R.string.settings_appearance),
    iconRes = R.drawable.ic_photo_24dp,
    items = appearanceThemeAndLayoutItems(context) + appearanceVisualItems(context)
)

private fun appearanceThemeAndLayoutItems(context: Context): List<SettingItem> {
    val (countryEntries, countryValues) = LocalCountryHelper.buildCountryOptions()
    val countryPairs = countryValues.indices.map { i ->
        countryValues[i].toString() to countryEntries[i].toString()
    }
    return listOf(
        SettingItem.Choice(
            key = "theme_name",
            title = context.getString(R.string.settings_theme_selection_title),
            defaultValue = context.getString(R.string.theme_system),
            entries = arrayEntries(context, R.array.theme_entries, R.array.theme_values)
        ),
        SettingItem.Choice(
            key = "accent_color",
            title = context.getString(R.string.settings_accent_color_title),
            defaultValue = "system",
            entries = arrayEntries(context, R.array.accent_color_entries, R.array.accent_color_values),
            previewType = ChoicePreviewType.ACCENT_COLOR
        ),
        SettingItem.Toggle(
            key = "circular_icons",
            title = context.getString(R.string.settings_circular_icons),
            defaultValue = false,
            summaryOn = ""
        ),
        SettingItem.Toggle(
            key = "compact_style",
            title = context.getString(R.string.settings_compact_style),
            defaultValue = false,
            summaryOn = context.getString(R.string.settings_compact_style_desc_on),
            summaryOff = context.getString(R.string.settings_compact_style_desc_off)
        ),
        SettingItem.Toggle(
            key = "bottom_navigation",
            title = context.getString(R.string.settings_bottom_navigation),
            defaultValue = true,
            summaryOn = "",
            visibleWhen = { !it.isTv }
        ),
        SettingItem.Choice(
            key = LocalCountryHelper.PREF_KEY,
            title = "Local stations country",
            defaultValue = LocalCountryHelper.VALUE_AUTO,
            entries = countryPairs,
            previewType = ChoicePreviewType.LOCAL_COUNTRY
        ),
        SettingItem.Toggle(
            key = "show_local_country_flag",
            title = "Show country flag on Local tab",
            defaultValue = true,
            summaryOn = "Show your country flag on the Local stations tab",
            summaryOff = "Show only text on the Local stations tab"
        ),
        SettingItem.Action(
            key = "customize_stations_tabs",
            title = "Customize Stations tabs",
            summaryProvider = { "Reorder or hide tabs on the Stations screen" }
        )
    )
}

private fun appearanceVisualItems(context: Context): List<SettingItem> {
    val autoQualityLabel = if (DevicePerformance.isHardwareLowMemory(context)) {
        "Auto (Smooth detected)"
    } else {
        "Auto (Full quality detected)"
    }
    val qualityPairs = listOf(
        DevicePerformance.MODE_AUTO to autoQualityLabel,
        DevicePerformance.MODE_SMOOTH to "Smooth",
        DevicePerformance.MODE_FULL to "Full quality"
    )
    return listOf(
        SettingItem.Choice(
            key = DevicePerformance.PREF_VISUAL_QUALITY,
            title = "Visual quality",
            defaultValue = DevicePerformance.MODE_AUTO,
            entries = qualityPairs,
            summaryFormat = { value, _ -> DevicePerformance.describeMode(context, value) },
            onChanged = { value -> DevicePerformance.applyQualityPreset(context, value) }
        ),
        SettingItem.Toggle(
            key = DevicePerformance.PREF_SHIMMER_ENABLED,
            title = "Shimmer placeholders",
            defaultValue = DevicePerformance.isShimmerEnabled(context),
            summaryOn = "Show animated shimmer while loading",
            summaryOff = "Show static placeholder while loading"
        ),
        SettingItem.Toggle(
            key = DevicePerformance.PREF_FADE_ENABLED,
            title = "Fade-in animations",
            defaultValue = DevicePerformance.isFadeEnabled(context),
            summaryOn = "Fade in newly loaded icons and screens",
            summaryOff = "Show content immediately without fade"
        )
    )
}

private fun buildStartupCategory(context: Context): SettingsCategory = SettingsCategory(
    key = "pref_category_startup",
    title = context.getString(R.string.settings_startup_behaviour),
    iconRes = R.drawable.ic_restore_black_24dp,
    items = listOf(
        SettingItem.Choice(
            key = "startup_action",
            title = context.getString(R.string.startup_action_title),
            defaultValue = context.getString(R.string.startup_show_history),
            entries = arrayEntries(context, R.array.startup_action_entries, R.array.startup_action_entryvalues),
            summaryFormat = { _, _ -> context.getString(R.string.startup_action_title_desc) }
        ),
        SettingItem.Toggle(
            key = "auto_play_on_startup",
            title = context.getString(R.string.settings_auto_play_on_startup),
            defaultValue = false,
            summaryOn = context.getString(R.string.settings_auto_play_on_startup_on),
            summaryOff = context.getString(R.string.settings_auto_play_on_startup_off)
        ),
        SettingItem.Toggle(
            key = "auto_off_on_startup",
            title = context.getString(R.string.settings_auto_off_on_startup),
            defaultValue = false,
            summaryOn = context.getString(R.string.settings_auto_off_on_startup_on),
            summaryOff = context.getString(R.string.settings_auto_off_on_startup_off),
            enabledWhen = { it.getBoolean("auto_play_on_startup", false) }
        ),
        SettingItem.Choice(
            key = "auto_off_timeout",
            title = context.getString(R.string.settings_auto_off_sleep_timer),
            defaultValue = "10",
            entries = arrayEntries(context, R.array.timeout_minutes, R.array.timeout_minutes_values),
            summaryFormat = { _, _ -> context.getString(R.string.settings_auto_off_sleep_timer_desc) },
            enabledWhen = { it.getBoolean("auto_off_on_startup", false) }
        )
    )
)

private fun buildInteractionCategory(context: Context): SettingsCategory = SettingsCategory(
    key = "pref_category_interaction",
    title = context.getString(R.string.settings_interaction),
    iconRes = R.drawable.ic_tune_24dp,
    items = interactionBehaviorItems(context) + hapticsItems(context)
)

private fun interactionBehaviorItems(context: Context): List<SettingItem> = listOf(
    SettingItem.Toggle(
        key = "load_icons",
        title = context.getString(R.string.settings_load_icons),
        defaultValue = true,
        summaryOn = context.getString(R.string.settings_load_icons_on),
        summaryOff = context.getString(R.string.settings_load_icons_off)
    ),
    SettingItem.Toggle(
        key = "icon_click_toggles_favorite",
        title = context.getString(R.string.settings_icon_click_toggles_favorite),
        defaultValue = true,
        summaryOn = context.getString(R.string.settings_icon_click_toggles_favorite_on),
        summaryOff = context.getString(R.string.settings_icon_click_toggles_favorite_off),
        enabledWhen = { it.getBoolean("load_icons", true) }
    ),
    SettingItem.Toggle(
        key = "auto_favorite",
        title = context.getString(R.string.settings_auto_favorite),
        defaultValue = true,
        summaryOn = context.getString(R.string.settings_auto_favorite_on),
        summaryOff = context.getString(R.string.settings_auto_favorite_off)
    ),
    SettingItem.Toggle(
        key = "show_broken",
        title = context.getString(R.string.settings_show_broken),
        defaultValue = false,
        summaryOn = context.getString(R.string.settings_show_broken_on),
        summaryOff = context.getString(R.string.settings_show_broken_off)
    ),
    SettingItem.Toggle(
        key = "click_trend_icon_visible",
        title = context.getString(R.string.settings_click_trend_icon_visible),
        defaultValue = true,
        summaryOn = context.getString(R.string.settings_click_trend_icon_visible_on),
        summaryOff = context.getString(R.string.settings_click_trend_icon_visible_off)
    ),
    SettingItem.Toggle(
        key = "single_use_tags",
        title = context.getString(R.string.settings_single_use_tags),
        defaultValue = false,
        summaryOn = context.getString(R.string.settings_single_use_tags_desc_on),
        summaryOff = context.getString(R.string.settings_single_use_tags_desc_off)
    )
)

private fun hapticsItems(context: Context): List<SettingItem> = listOf(
    SettingItem.SectionHeader(
        key = "haptics_category",
        title = context.getString(R.string.settings_haptics_category)
    ),
    SettingItem.Toggle(
        key = "haptics_enabled",
        title = context.getString(R.string.settings_haptics_enabled),
        defaultValue = true,
        summaryOn = context.getString(R.string.settings_haptics_enabled_desc)
    ),
    SettingItem.Toggle(
        key = "haptics_player",
        title = context.getString(R.string.settings_haptics_player),
        defaultValue = true,
        summaryOn = context.getString(R.string.settings_haptics_player_desc),
        enabledWhen = { it.getBoolean("haptics_enabled", true) }
    ),
    SettingItem.Toggle(
        key = "haptics_favorite",
        title = context.getString(R.string.settings_haptics_favorite),
        defaultValue = true,
        summaryOn = context.getString(R.string.settings_haptics_favorite_desc),
        enabledWhen = { it.getBoolean("haptics_enabled", true) }
    ),
    SettingItem.Toggle(
        key = "haptics_alarms",
        title = context.getString(R.string.settings_haptics_alarms),
        defaultValue = true,
        summaryOn = context.getString(R.string.settings_haptics_alarms_desc),
        enabledWhen = { it.getBoolean("haptics_enabled", true) }
    ),
    SettingItem.Toggle(
        key = "haptics_equalizer",
        title = context.getString(R.string.settings_haptics_equalizer),
        defaultValue = true,
        summaryOn = context.getString(R.string.settings_haptics_equalizer_desc),
        enabledWhen = { it.getBoolean("haptics_enabled", true) }
    )
)
