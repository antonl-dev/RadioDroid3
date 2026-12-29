package io.github.antonldev.radiodroid3.ui.settings

import android.content.Context
import android.os.Build
import io.github.antonldev.radiodroid3.R

internal fun buildPlayerCategory(context: Context): SettingsCategory = SettingsCategory(
    key = "pref_category_player",
    title = context.getString(R.string.settings_play),
    iconRes = R.drawable.ic_play_arrow_24dp,
    items = playerCoreItems(context) + playerControlItems(context)
)

private fun playerCoreItems(context: Context): List<SettingItem> = listOf(
    SettingItem.Choice(
        key = "music_search_provider",
        title = "Default music search app",
        defaultValue = "ask",
        entries = arrayEntries(
            context,
            R.array.music_search_provider_entries,
            R.array.music_search_provider_values
        )
    ),
    SettingItem.Toggle(
        key = "smooth_station_fade",
        title = "Smooth station fade",
        defaultValue = true,
        summaryOn = "Fade volume out and back in when switching stations"
    ),
    SettingItem.Toggle(
        key = "alarm_increasing_volume",
        title = "Increasing alarm volume",
        defaultValue = true,
        summaryOn = "Gradually fade alarm volume in over 15 seconds"
    ),
    SettingItem.Toggle(
        key = "disable_lockscreen_skip",
        title = "Ignore skip controls when screen is off",
        defaultValue = false,
        summaryOn = "Ignore previous/next skip controls when the screen is off"
    ),
    SettingItem.Toggle(
        key = "play_external",
        title = context.getString(R.string.settings_play_external),
        defaultValue = false,
        summaryOn = context.getString(R.string.settings_play_external_desc_on),
        summaryOff = context.getString(R.string.settings_play_external_desc_off)
    ),
    SettingItem.Action(
        key = "external_player_package",
        title = "External player app",
        summaryProvider = { it.externalPlayerLabel },
        showExternalPlayerIcon = true
    )
)

private fun playerControlItems(context: Context): List<SettingItem> = listOf(
    SettingItem.Toggle(
        key = "warn_no_wifi",
        title = context.getString(R.string.settings_warn_no_wifi),
        defaultValue = false,
        summaryOn = context.getString(R.string.settings_warn_no_wifi_on),
        summaryOff = context.getString(R.string.settings_warn_no_wifi_off)
    ),
    SettingItem.Toggle(
        key = "pause_when_noisy",
        title = context.getString(R.string.settings_pause_when_noisy),
        defaultValue = true,
        summaryOn = ""
    ),
    SettingItem.Toggle(
        key = "stop_on_task_removed",
        title = "Stop playback on Recents swipe",
        defaultValue = true,
        summaryOn = "Stop playback when closed from Recents",
        summaryOff = "Keep playing in the background when closed from Recents"
    ),
    SettingItem.Toggle(
        key = "auto_resume_on_wired_headset_connection",
        title = context.getString(R.string.settings_auto_resume_on_wired_headset_connected),
        defaultValue = false,
        summaryOn = context.getString(R.string.settings_auto_resume_on_wired_headset_connected_on),
        summaryOff = context.getString(R.string.settings_auto_resume_do_not_resume)
    ),
    SettingItem.Toggle(
        key = "auto_resume_on_bluetooth_a2dp_connection",
        title = context.getString(R.string.settings_auto_resume_on_bluetooth_a2dp_connected),
        defaultValue = false,
        summaryOn = context.getString(R.string.settings_auto_resume_on_bluetooth_a2dp_connected_on),
        summaryOff = context.getString(R.string.settings_auto_resume_do_not_resume)
    ),
    SettingItem.Toggle(
        key = "enable_rewind",
        title = context.getString(R.string.settings_enable_rewind),
        defaultValue = true,
        summaryOn = context.getString(R.string.settings_enable_rewind_on),
        summaryOff = context.getString(R.string.settings_enable_rewind_off)
    ),
    SettingItem.Toggle(
        key = "show_rewind_in_mini_player",
        title = context.getString(R.string.settings_rewind_in_mini_player),
        defaultValue = false,
        summaryOn = context.getString(R.string.settings_rewind_in_mini_player_on),
        summaryOff = context.getString(R.string.settings_rewind_in_mini_player_off),
        enabledWhen = { it.getBoolean("enable_rewind", true) }
    ),
    SettingItem.Action(
        key = "equalizer",
        title = context.getString(R.string.settings_equalizer),
        summaryProvider = { "" }
    )
)

internal fun buildAlarmCategory(context: Context): SettingsCategory = SettingsCategory(
    key = "pref_category_alarm",
    title = context.getString(R.string.settings_alarm),
    iconRes = R.drawable.ic_access_alarms_black_24dp,
    items = listOf(
        SettingItem.Toggle(
            key = "alarm_external",
            title = context.getString(R.string.settings_alarm_external),
            defaultValue = false,
            summaryOn = context.getString(R.string.settings_alarm_external_desc_on),
            summaryOff = context.getString(R.string.settings_alarm_external_desc_off)
        ),
        SettingItem.Action(
            key = "shareapp_package",
            title = context.getString(R.string.settings_alarm_audio_player),
            summaryProvider = { it.alarmAppPackage },
            enabledWhen = { false }
        ),
        SettingItem.Choice(
            key = "alarm_timeout",
            title = context.getString(R.string.settings_alarm_sleep_timer),
            defaultValue = "10",
            entries = arrayEntries(context, R.array.timeout_minutes, R.array.timeout_minutes_values),
            summaryFormat = { _, _ -> context.getString(R.string.settings_alarm_sleep_timer_desc) },
            enabledWhen = { !it.getBoolean("alarm_external", false) }
        )
    )
)

internal fun buildRecordingsCategory(context: Context): SettingsCategory = SettingsCategory(
    key = "pref_category_recordings",
    title = context.getString(R.string.settings_recordings),
    iconRes = R.drawable.ic_fiber_manual_record_black_24dp,
    items = listOf(
        SettingItem.Choice(
            key = "record_name_formatting",
            title = context.getString(R.string.settings_record_name_formatting),
            defaultValue = context.getString(R.string.settings_record_name_formatting_default),
            entries = arrayEntries(
                context,
                R.array.settings_record_name_formatting_list_display,
                R.array.settings_record_name_formatting_list
            )
        )
    )
)

internal fun buildMpdCategory(context: Context): SettingsCategory = SettingsCategory(
    key = "pref_category_mpd",
    title = context.getString(R.string.settings_mpd),
    iconRes = R.drawable.ic_mpd_24dp,
    items = listOf(
        SettingItem.Action(
            key = "mpd_servers_viewer",
            title = context.getString(R.string.settings_view_mpd_servers),
            summaryProvider = { "" }
        )
    )
)

internal fun buildConnectivityCategory(context: Context): SettingsCategory = SettingsCategory(
    key = "pref_category_connectivity",
    title = context.getString(R.string.settings_connectivity),
    iconRes = R.drawable.ic_public_24dp,
    items = connectivityTimeoutItems(context) + connectivityNetworkAndSyncItems(context)
)

private fun connectivityTimeoutItems(context: Context): List<SettingItem> = listOf(
    SettingItem.TextInput(
        key = "stream_connect_timeout",
        title = context.getString(R.string.settings_connect_timeout),
        defaultValue = "5",
        isNumeric = true,
        maxLength = 2,
        summaryFormat = {
            context.getString(R.string.settings_seconds_format, it.toIntOrNull() ?: DEFAULT_CONNECT_TIMEOUT)
        }
    ),
    SettingItem.TextInput(
        key = "stream_read_timeout",
        title = context.getString(R.string.settings_read_timeout),
        defaultValue = "10",
        isNumeric = true,
        maxLength = 2,
        summaryFormat = { context.getString(R.string.settings_seconds_format, it.toIntOrNull() ?: DEFAULT_TEN_SECONDS) }
    ),
    SettingItem.TextInput(
        key = "settings_retry_timeout",
        title = context.getString(R.string.settings_retry_timeout),
        defaultValue = "10",
        isNumeric = true,
        maxLength = 2,
        summaryFormat = { context.getString(R.string.settings_seconds_format, it.toIntOrNull() ?: DEFAULT_TEN_SECONDS) }
    ),
    SettingItem.TextInput(
        key = "settings_retry_delay",
        title = context.getString(R.string.settings_retry_delay),
        defaultValue = "100",
        isNumeric = true,
        maxLength = 8,
        summaryFormat = {
            context.getString(R.string.settings_milliseconds_format, it.toIntOrNull() ?: DEFAULT_RETRY_DELAY_MS)
        }
    ),
    SettingItem.TextInput(
        key = "settings_resume_within",
        title = context.getString(R.string.settings_resume_timeout),
        defaultValue = "60",
        isNumeric = true,
        maxLength = 3,
        summaryFormat = {
            context.getString(R.string.settings_seconds_format, it.toIntOrNull() ?: DEFAULT_RESUME_SECONDS)
        }
    )
)

private const val DEFAULT_CONNECT_TIMEOUT = 5
private const val DEFAULT_TEN_SECONDS = 10
private const val DEFAULT_RETRY_DELAY_MS = 100
private const val DEFAULT_RESUME_SECONDS = 60

private fun connectivityNetworkAndSyncItems(context: Context): List<SettingItem> = listOf(
    SettingItem.Toggle(
        key = "settings_check_radio_browser_server",
        title = context.getString(R.string.settings_check_radio_browser_server),
        defaultValue = false,
        summaryOn = context.getString(R.string.settings_check_radio_browser_server_desc_on),
        summaryOff = context.getString(R.string.settings_check_radio_browser_server_desc_off),
        visibleWhen = { it.sdkInt > Build.VERSION_CODES.N }
    ),
    SettingItem.Toggle(
        key = "disable_click_count",
        title = "Disable click-count reporting",
        defaultValue = false,
        summaryOn = "Play cached stream URLs directly instead of pinging Radio Browser on every play"
    ),
    SettingItem.Toggle(
        key = "data_saver_auto_bitrate",
        title = "Save data on mobile / Data Saver",
        defaultValue = true,
        summaryOn = "Switch to a lower bitrate or warn on high-bitrate streams when on metered data or Data Saver"
    ),
    SettingItem.Choice(
        key = "data_saver_max_bitrate",
        title = "Max bitrate on metered data",
        defaultValue = "128",
        entries = arrayEntries(
            context,
            R.array.data_saver_bitrate_entries,
            R.array.data_saver_bitrate_values
        ),
        enabledWhen = { it.getBoolean("data_saver_auto_bitrate", true) }
    ),
    SettingItem.Toggle(
        key = "data_saver_warn_high_bitrate",
        title = "Warn on high-bitrate fallback",
        defaultValue = true,
        summaryOn = "Ask before playing a high-bitrate stream when no lower-bitrate stream is available",
        enabledWhen = { it.getBoolean("data_saver_auto_bitrate", true) }
    ),
    SettingItem.Action(
        key = "settings_proxy",
        title = context.getString(R.string.settings_proxy),
        summaryProvider = { "" }
    ),
    SettingItem.Choice(
        key = "directory_sync_frequency",
        title = "Offline station directory",
        defaultValue = "daily",
        entries = arrayEntries(
            context,
            R.array.directory_sync_frequency_entries,
            R.array.directory_sync_frequency_values
        )
    ),
    SettingItem.Toggle(
        key = "directory_sync_wifi_only",
        title = "Sync directory on Wi-Fi only",
        defaultValue = true,
        summaryOn = "Download the full station list (~5 MB) only on unmetered Wi-Fi"
    ),
    SettingItem.Action(
        key = "directory_sync_now",
        title = "Sync station directory now",
        summaryProvider = { it.syncSummary }
    )
)

internal fun buildOtherCategory(context: Context): SettingsCategory = SettingsCategory(
    key = "pref_category_other",
    title = context.getString(R.string.settings_other),
    iconRes = R.drawable.ic_live_help_24dp,
    items = listOf(
        SettingItem.TextInput(
            key = "last_fm_api_key",
            title = context.getString(R.string.settings_lastfm_api_key),
            defaultValue = "",
            summaryFormat = { value ->
                value.ifBlank { context.getString(R.string.settings_lastfm_api_key_desc) }
            },
            isLastFmKey = true
        ),
        SettingItem.Action(
            key = context.getString(R.string.key_ignore_battery_optimization),
            title = context.getString(R.string.settings_disable_battery_optimization),
            summaryProvider = { state ->
                if (state.isBatteryOptimizationIgnored) {
                    context.getString(R.string.settings_ignore_battery_optimization_summary_on)
                } else {
                    context.getString(R.string.settings_ignore_battery_optimization_summary_off)
                }
            },
            visibleWhen = { it.sdkInt >= Build.VERSION_CODES.M }
        ),
        SettingItem.Action(
            key = "backup_export",
            title = "Export backup",
            summaryProvider = { "Save favorites and history to a JSON file" }
        ),
        SettingItem.Action(
            key = "backup_import",
            title = "Restore backup",
            summaryProvider = { "Import favorites and history from a JSON file" }
        ),
        SettingItem.Action(
            key = "show_statistics",
            title = context.getString(R.string.settings_statistics),
            summaryProvider = { "" }
        ),
        SettingItem.Toggle(
            key = "auto_check_for_updates",
            title = context.getString(R.string.settings_auto_check_updates),
            defaultValue = true,
            summaryOn = context.getString(R.string.settings_auto_check_updates_summary)
        ),
        SettingItem.Action(
            key = "check_for_updates",
            title = context.getString(R.string.settings_check_for_updates),
            summaryProvider = { context.getString(R.string.settings_check_for_updates_summary) },
            visibleWhen = { !it.isPlayFlavor }
        ),
        SettingItem.Action(
            key = "show_about",
            title = context.getString(R.string.settings_about),
            summaryProvider = { "" }
        )
    )
)
