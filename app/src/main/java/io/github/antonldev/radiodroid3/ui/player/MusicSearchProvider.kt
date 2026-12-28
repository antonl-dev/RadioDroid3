package io.github.antonldev.radiodroid3.ui.player

internal data class MusicSearchProvider(
    val id: String,
    val label: String,
    val packageName: String?,
    val searchTemplate: String? = null,
    val isCustom: Boolean = false
)
