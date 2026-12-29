package io.github.antonldev.radiodroid3.ui.settings

import android.content.SharedPreferences
import androidx.annotation.DrawableRes
import io.github.antonldev.radiodroid3.station.live.metadata.lastfm.KeyCheckResult

internal data class SettingsCategory(
    val key: String,
    val title: String,
    @DrawableRes val iconRes: Int,
    val items: List<SettingItem>
)

internal sealed interface SettingItem {
    val key: String
    val title: String
    val enabledWhen: (SharedPreferences) -> Boolean
    val visibleWhen: (SettingsEnvironment) -> Boolean

    data class SectionHeader(
        override val key: String,
        override val title: String,
        override val enabledWhen: (SharedPreferences) -> Boolean = { true },
        override val visibleWhen: (SettingsEnvironment) -> Boolean = { true }
    ) : SettingItem

    data class Toggle(
        override val key: String,
        override val title: String,
        val defaultValue: Boolean,
        val summaryOn: String,
        val summaryOff: String = summaryOn,
        override val enabledWhen: (SharedPreferences) -> Boolean = { true },
        override val visibleWhen: (SettingsEnvironment) -> Boolean = { true }
    ) : SettingItem

    data class Choice(
        override val key: String,
        override val title: String,
        val defaultValue: String,
        val entries: List<Pair<String, String>>,
        val summaryFormat: ((String, SharedPreferences) -> String)? = null,
        val previewType: ChoicePreviewType = ChoicePreviewType.NONE,
        val onChanged: ((String) -> Unit)? = null,
        override val enabledWhen: (SharedPreferences) -> Boolean = { true },
        override val visibleWhen: (SettingsEnvironment) -> Boolean = { true }
    ) : SettingItem

    data class TextInput(
        override val key: String,
        override val title: String,
        val defaultValue: String,
        val isNumeric: Boolean = false,
        val maxLength: Int? = null,
        val summaryFormat: (String) -> String,
        val isLastFmKey: Boolean = false,
        override val enabledWhen: (SharedPreferences) -> Boolean = { true },
        override val visibleWhen: (SettingsEnvironment) -> Boolean = { true }
    ) : SettingItem

    data class Action(
        override val key: String,
        override val title: String,
        val summaryProvider: (SettingsRuntimeState) -> String,
        val showExternalPlayerIcon: Boolean = false,
        override val enabledWhen: (SharedPreferences) -> Boolean = { true },
        override val visibleWhen: (SettingsEnvironment) -> Boolean = { true }
    ) : SettingItem
}

internal enum class ChoicePreviewType {
    NONE,
    ACCENT_COLOR,
    LOCAL_COUNTRY
}

internal data class SettingsEnvironment(
    val isTv: Boolean,
    val isPlayFlavor: Boolean,
    val sdkInt: Int
)

internal sealed interface LastFmUiState {
    data object Empty : LastFmUiState
    data object Checking : LastFmUiState
    data object Valid : LastFmUiState
    data class Error(val message: String) : LastFmUiState

    companion object {
        fun from(result: KeyCheckResult): LastFmUiState = when (result) {
            KeyCheckResult.Valid -> Valid
            is KeyCheckResult.Invalid -> Error(result.message)
            is KeyCheckResult.NetworkError -> Error(result.message)
        }
    }
}

internal data class SettingsRuntimeState(
    val externalPlayerLabel: String,
    val externalPlayerPackage: String?,
    val alarmAppPackage: String,
    val syncSummary: String,
    val isBatteryOptimizationIgnored: Boolean,
    val lastFmState: LastFmUiState
)
