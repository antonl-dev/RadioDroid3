package io.github.antonldev.radiodroid3.ui.settings

import android.content.SharedPreferences
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.antonldev.radiodroid3.utils.DevicePerformance

private const val BOTTOM_LIST_PADDING_DP = 96
private const val FADE_DURATION_MS = 180
private const val SLIDE_DURATION_MS = 250
private const val PARALLAX_DIVISOR = 4
private const val Z_FOREGROUND = 1f
private const val Z_BACKGROUND = -1f

@Composable
internal fun SettingsScreen(
    categoryKey: String?,
    highlightKey: String?,
    prefs: SharedPreferences,
    environment: SettingsEnvironment,
    runtimeState: SettingsRuntimeState,
    onOpenCategory: (String) -> Unit,
    onActionClick: (String) -> Unit,
    onRefreshLastFmKey: () -> Unit,
    onLastFmKeyChanged: (String) -> Unit
) {
    val context = LocalContext.current
    val categories = remember(context) { buildSettingsCategories(context) }
    var prefsVersion by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var activeChoiceItem by remember { mutableStateOf<SettingItem.Choice?>(null) }
    var activeTextItem by remember { mutableStateOf<SettingItem.TextInput?>(null) }

    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            prefsVersion++
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val currentCategory = remember(categories, categoryKey) {
        categoryKey?.let { key -> categories.firstOrNull { it.key == key } }
    }
    val fadeEnabled = remember(context) { DevicePerformance.isFadeEnabled(context) }

    AnimatedSettingsPages(
        currentCategory = currentCategory,
        highlightKey = highlightKey,
        fadeEnabled = fadeEnabled,
        categories = categories,
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        prefs = prefs,
        prefsVersion = prefsVersion,
        environment = environment,
        runtimeState = runtimeState,
        onOpenCategory = onOpenCategory,
        onOpenChoice = { activeChoiceItem = it },
        onOpenText = { activeTextItem = it },
        onActionClick = onActionClick,
        onRefreshLastFmKey = onRefreshLastFmKey
    )

    SettingsDialogsHost(
        prefs = prefs,
        activeChoiceItem = activeChoiceItem,
        activeTextItem = activeTextItem,
        onDismissChoice = { activeChoiceItem = null },
        onDismissText = { activeTextItem = null },
        onLastFmKeyChanged = onLastFmKeyChanged
    )
}

@Composable
private fun AnimatedSettingsPages(
    currentCategory: SettingsCategory?,
    highlightKey: String?,
    fadeEnabled: Boolean,
    categories: List<SettingsCategory>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    prefs: SharedPreferences,
    prefsVersion: Int,
    environment: SettingsEnvironment,
    runtimeState: SettingsRuntimeState,
    onOpenCategory: (String) -> Unit,
    onOpenChoice: (SettingItem.Choice) -> Unit,
    onOpenText: (SettingItem.TextInput) -> Unit,
    onActionClick: (String) -> Unit,
    onRefreshLastFmKey: () -> Unit
) {
    AnimatedContent(
        targetState = currentCategory,
        transitionSpec = {
            val duration = if (fadeEnabled) SLIDE_DURATION_MS else 0
            val spec = tween<androidx.compose.ui.unit.IntOffset>(
                durationMillis = duration,
                easing = FastOutSlowInEasing
            )
            val isForward = targetState != null && initialState == null
            if (isForward) {
                (slideInHorizontally(spec) { it } togetherWith
                    slideOutHorizontally(spec) { -it / PARALLAX_DIVISOR })
                    .apply { targetContentZIndex = Z_FOREGROUND }
            } else {
                (slideInHorizontally(spec) { -it / PARALLAX_DIVISOR } togetherWith
                    slideOutHorizontally(spec) { it })
                    .apply { targetContentZIndex = Z_BACKGROUND }
            }
        },
        contentKey = { it?.key ?: "root" },
        label = "settingsCategorySlide",
        modifier = Modifier.fillMaxSize()
    ) { category ->
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            if (category == null) {
                SettingsRootContent(
                    categories = categories,
                    searchQuery = searchQuery,
                    onSearchQueryChange = onSearchQueryChange,
                    prefs = prefs,
                    prefsVersion = prefsVersion,
                    environment = environment,
                    runtimeState = runtimeState,
                    onOpenCategory = onOpenCategory,
                    onItemClick = { item ->
                        handleSettingClick(item, prefs, onOpenChoice, onOpenText, onActionClick)
                    },
                    onRefreshLastFmKey = onRefreshLastFmKey
                )
            } else {
                SettingsCategoryContent(
                    category = category,
                    highlightKey = highlightKey,
                    prefs = prefs,
                    prefsVersion = prefsVersion,
                    environment = environment,
                    runtimeState = runtimeState,
                    onItemClick = { item ->
                        handleSettingClick(item, prefs, onOpenChoice, onOpenText, onActionClick)
                    },
                    onRefreshLastFmKey = onRefreshLastFmKey
                )
            }
        }
    }
}

@Composable
private fun SettingsDialogsHost(
    prefs: SharedPreferences,
    activeChoiceItem: SettingItem.Choice?,
    activeTextItem: SettingItem.TextInput?,
    onDismissChoice: () -> Unit,
    onDismissText: () -> Unit,
    onLastFmKeyChanged: (String) -> Unit
) {
    activeChoiceItem?.let { choice ->
        val currentValue = prefs.getString(choice.key, choice.defaultValue) ?: choice.defaultValue
        ChoiceSettingDialog(
            item = choice,
            currentValue = currentValue,
            onSelect = { newValue ->
                prefs.edit().putString(choice.key, newValue).apply()
                choice.onChanged?.invoke(newValue)
            },
            onDismiss = onDismissChoice
        )
    }

    activeTextItem?.let { textItem ->
        val currentValue = prefs.getString(textItem.key, textItem.defaultValue) ?: textItem.defaultValue
        TextInputSettingDialog(
            item = textItem,
            currentValue = currentValue,
            onSave = { newValue ->
                prefs.edit().putString(textItem.key, newValue).apply()
                if (textItem.isLastFmKey) {
                    onLastFmKeyChanged(newValue)
                }
            },
            onDismiss = onDismissText
        )
    }
}

@Composable
private fun SettingsRootContent(
    categories: List<SettingsCategory>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    prefs: SharedPreferences,
    prefsVersion: Int,
    environment: SettingsEnvironment,
    runtimeState: SettingsRuntimeState,
    onOpenCategory: (String) -> Unit,
    onItemClick: (SettingItem) -> Unit,
    onRefreshLastFmKey: () -> Unit
) {
    val trimmed = searchQuery.trim().lowercase()
    val matchingItems = remember(categories, trimmed, environment, prefsVersion) {
        if (trimmed.isEmpty()) {
            emptyList()
        } else {
            categories.flatMap { cat ->
                cat.items
                    .filter { it !is SettingItem.SectionHeader && it.visibleWhen(environment) }
                    .filter {
                        it.title.lowercase().contains(trimmed) ||
                            cat.title.lowercase().contains(trimmed)
                    }
                    .map { cat to it }
            }
        }
    }

    val context = LocalContext.current
    val fadeEnabled = remember(context) { DevicePerformance.isFadeEnabled(context) }
    Column(modifier = Modifier.fillMaxSize()) {
        SettingsSearchField(query = searchQuery, onQueryChange = onSearchQueryChange)
        Crossfade(
            targetState = trimmed.isEmpty(),
            animationSpec = tween(durationMillis = if (fadeEnabled) FADE_DURATION_MS else 0),
            label = "settingsSearchCrossfade",
            modifier = Modifier.fillMaxSize()
        ) { isRoot ->
            if (isRoot) {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = BOTTOM_LIST_PADDING_DP.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(categories, key = { it.key }) { category ->
                        SettingsCategoryRow(
                            title = category.title,
                            iconRes = category.iconRes,
                            onClick = { onOpenCategory(category.key) }
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                    }
                }
            } else if (matchingItems.isEmpty()) {
                Text(
                    text = "No matching settings",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = BOTTOM_LIST_PADDING_DP.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(matchingItems, key = { (cat, item) -> "${cat.key}:${item.key}" }) { (cat, item) ->
                        SettingItemRow(
                            item = item,
                            categoryTitle = cat.title,
                            prefs = prefs,
                            prefsVersion = prefsVersion,
                            runtimeState = runtimeState,
                            onClick = { onItemClick(item) },
                            onRefreshLastFmKey = onRefreshLastFmKey
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCategoryContent(
    category: SettingsCategory,
    highlightKey: String?,
    prefs: SharedPreferences,
    prefsVersion: Int,
    environment: SettingsEnvironment,
    runtimeState: SettingsRuntimeState,
    onItemClick: (SettingItem) -> Unit,
    onRefreshLastFmKey: () -> Unit
) {
    val visibleItems = remember(category, environment, prefsVersion) {
        category.items.filter { it.visibleWhen(environment) }
    }
    val listState = rememberLazyListState()

    LaunchedEffect(highlightKey, visibleItems) {
        if (!highlightKey.isNullOrBlank()) {
            val index = visibleItems.indexOfFirst { it.key == highlightKey }
            if (index >= 0) {
                listState.animateScrollToItem(index)
            }
        }
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = BOTTOM_LIST_PADDING_DP.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(visibleItems, key = { it.key }) { item ->
            SettingItemRow(
                item = item,
                categoryTitle = null,
                prefs = prefs,
                prefsVersion = prefsVersion,
                runtimeState = runtimeState,
                onClick = { onItemClick(item) },
                onRefreshLastFmKey = onRefreshLastFmKey
            )
        }
    }
}

@Composable
private fun SettingItemRow(
    item: SettingItem,
    categoryTitle: String?,
    prefs: SharedPreferences,
    prefsVersion: Int,
    runtimeState: SettingsRuntimeState,
    onClick: () -> Unit,
    onRefreshLastFmKey: () -> Unit
) {
    @Suppress("UNUSED_EXPRESSION")
    prefsVersion
    val enabled = item.enabledWhen(prefs)
    when (item) {
        is SettingItem.SectionHeader -> SettingsSectionHeader(title = item.title)
        is SettingItem.Toggle -> {
            val checked = prefs.getBoolean(item.key, item.defaultValue)
            val baseSummary = if (checked) item.summaryOn else item.summaryOff
            val summary = prefixCategory(categoryTitle, baseSummary)
            SettingsToggleRow(
                title = item.title,
                summary = summary,
                checked = checked,
                enabled = enabled,
                onCheckedChange = { newValue ->
                    prefs.edit().putBoolean(item.key, newValue).apply()
                }
            )
        }
        is SettingItem.Choice -> ChoiceSettingRow(
            item = item,
            categoryTitle = categoryTitle,
            prefs = prefs,
            enabled = enabled,
            onClick = onClick
        )
        is SettingItem.TextInput -> TextInputSettingRow(
            item = item,
            categoryTitle = categoryTitle,
            prefs = prefs,
            runtimeState = runtimeState,
            enabled = enabled,
            onClick = onClick,
            onRefreshLastFmKey = onRefreshLastFmKey
        )
        is SettingItem.Action -> {
            val baseSummary = item.summaryProvider(runtimeState)
            SettingsValueRow(
                title = item.title,
                summary = prefixCategory(categoryTitle, baseSummary),
                enabled = enabled,
                onClick = onClick,
                trailing = if (item.showExternalPlayerIcon) {
                    { ExternalPlayerTrailingIcon(packageName = runtimeState.externalPlayerPackage) }
                } else {
                    null
                }
            )
        }
    }
}

@Composable
private fun ChoiceSettingRow(
    item: SettingItem.Choice,
    categoryTitle: String?,
    prefs: SharedPreferences,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val currentValue = prefs.getString(item.key, item.defaultValue) ?: item.defaultValue
    val label = item.entries.firstOrNull { it.first == currentValue }?.second ?: currentValue
    val baseSummary = item.summaryFormat?.invoke(currentValue, prefs) ?: label
    val trailing: (@Composable () -> Unit)? = when (item.previewType) {
        ChoicePreviewType.ACCENT_COLOR -> {
            { AccentSwatchPreview(prefValue = currentValue) }
        }
        ChoicePreviewType.LOCAL_COUNTRY -> {
            { LocalCountryPreview(countryCode = currentValue) }
        }
        ChoicePreviewType.NONE -> null
    }
    SettingsValueRow(
        title = item.title,
        summary = prefixCategory(categoryTitle, baseSummary),
        enabled = enabled,
        onClick = onClick,
        trailing = trailing
    )
}

@Composable
private fun TextInputSettingRow(
    item: SettingItem.TextInput,
    categoryTitle: String?,
    prefs: SharedPreferences,
    runtimeState: SettingsRuntimeState,
    enabled: Boolean,
    onClick: () -> Unit,
    onRefreshLastFmKey: () -> Unit
) {
    val currentValue = prefs.getString(item.key, item.defaultValue) ?: item.defaultValue
    val baseSummary = if (item.isLastFmKey && runtimeState.lastFmState is LastFmUiState.Error) {
        runtimeState.lastFmState.message
    } else {
        item.summaryFormat(currentValue)
    }
    val trailing: (@Composable () -> Unit)? = if (item.isLastFmKey) {
        { LastFmApiKeyTrailing(state = runtimeState.lastFmState, onRefreshClick = onRefreshLastFmKey) }
    } else {
        null
    }
    SettingsValueRow(
        title = item.title,
        summary = prefixCategory(categoryTitle, baseSummary),
        enabled = enabled,
        onClick = onClick,
        trailing = trailing
    )
}

private fun prefixCategory(categoryTitle: String?, summary: String): String = when {
    categoryTitle == null -> summary
    summary.isBlank() -> categoryTitle
    else -> "$categoryTitle • $summary"
}

private fun handleSettingClick(
    item: SettingItem,
    prefs: SharedPreferences,
    onOpenChoice: (SettingItem.Choice) -> Unit,
    onOpenText: (SettingItem.TextInput) -> Unit,
    onActionClick: (String) -> Unit
) {
    when (item) {
        is SettingItem.SectionHeader -> Unit
        is SettingItem.Toggle -> {
            val current = prefs.getBoolean(item.key, item.defaultValue)
            prefs.edit().putBoolean(item.key, !current).apply()
        }
        is SettingItem.Choice -> onOpenChoice(item)
        is SettingItem.TextInput -> onOpenText(item)
        is SettingItem.Action -> onActionClick(item.key)
    }
}
