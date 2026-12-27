package io.github.antonldev.radiodroid3.ui.components

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentDialog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import io.github.antonldev.radiodroid3.CountryFlagsLoader
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.ui.theme.AccentColor
import io.github.antonldev.radiodroid3.ui.theme.AccentColorConfig
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import io.github.antonldev.radiodroid3.ui.theme.accentSwatchColors
import io.github.antonldev.radiodroid3.utils.LocalCountryHelper
import io.github.antonldev.radiodroid3.views.IntEditTextPreference

fun showMaterialListPreferenceDialog(context: Context, preference: ListPreference) {
    val entries = preference.entries ?: return
    val entryValues = preference.entryValues ?: return
    val dialog = ComponentDialog(context)
    dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

    val composeView = ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {
            RadioDroidTheme {
                MaterialListPreferenceDialogContent(
                    preference = preference,
                    entries = entries,
                    entryValues = entryValues,
                    onDismiss = { dialog.dismiss() }
                )
            }
        }
    }

    dialog.setContentView(composeView)
    dialog.show()
}

private const val SEARCHABLE_LIST_MIN_ENTRIES = 12

@Composable
private fun MaterialListPreferenceDialogContent(
    preference: ListPreference,
    entries: Array<CharSequence>,
    entryValues: Array<CharSequence>,
    onDismiss: () -> Unit
) {
    val currentValue = preference.value
    val listKind = when (preference.key) {
        AccentColorConfig.PREF_KEY -> ListDialogKind.ACCENT_COLOR
        LocalCountryHelper.PREF_KEY -> ListDialogKind.LOCAL_COUNTRY
        else -> ListDialogKind.DEFAULT
    }
    val isSearchable = entries.size > SEARCHABLE_LIST_MIN_ENTRIES
    var searchQuery by remember { mutableStateOf("") }
    val options = remember(entries, entryValues) {
        entries.indices.mapNotNull { idx ->
            val valStr = entryValues.getOrNull(idx)?.toString() ?: return@mapNotNull null
            entries[idx].toString() to valStr
        }
    }
    val filteredOptions = remember(options, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            options
        } else {
            options.filter { (label, value) ->
                label.contains(q, ignoreCase = true) || value.contains(q, ignoreCase = true)
            }
        }
    }

    val selectOption: (String) -> Unit = { value ->
        if (preference.callChangeListener(value)) {
            preference.value = value
        }
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(preference.dialogTitle?.toString() ?: preference.title?.toString().orEmpty()) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isSearchable) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.action_search)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                PreferenceOptionsList(
                    options = filteredOptions,
                    currentValue = currentValue,
                    listKind = listKind,
                    onSelect = selectOption
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )
}

private enum class ListDialogKind {
    DEFAULT,
    ACCENT_COLOR,
    LOCAL_COUNTRY
}

@Composable
private fun PreferenceOptionsList(
    options: List<Pair<String, String>>,
    currentValue: String?,
    listKind: ListDialogKind,
    onSelect: (String) -> Unit
) {
    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 360.dp)
            .verticalScrollbar(
                listState,
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = SCROLLBAR_ALPHA)
            )
            .padding(end = 6.dp)
    ) {
        items(options, key = { it.second }) { (entry, value) ->
            when (listKind) {
                ListDialogKind.ACCENT_COLOR -> AccentColorOptionRow(
                    label = entry,
                    prefValue = value,
                    selected = value == currentValue,
                    onClick = { onSelect(value) }
                )
                ListDialogKind.LOCAL_COUNTRY -> CountryFlagOptionRow(
                    label = entry,
                    code = value,
                    selected = value == currentValue,
                    onClick = { onSelect(value) }
                )
                ListDialogKind.DEFAULT -> DefaultListOptionRow(
                    label = entry,
                    selected = value == currentValue,
                    onClick = { onSelect(value) }
                )
            }
        }
    }
}

@Composable
private fun DefaultListOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun CountryFlagOptionRow(
    label: String,
    code: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val flagResId = remember(code, context) {
        if (code == LocalCountryHelper.VALUE_AUTO || code == LocalCountryHelper.VALUE_NONE) {
            0
        } else {
            CountryFlagsLoader.instance.getFlagResId(context, code)
        }
    }
    val flagShape = RoundedCornerShape(4.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.size(width = 28.dp, height = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                code == LocalCountryHelper.VALUE_AUTO -> Icon(
                    painter = painterResource(R.drawable.ic_public_24dp),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                flagResId != 0 -> Image(
                    painter = painterResource(flagResId),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 28.dp, height = 20.dp)
                        .clip(flagShape)
                        .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, flagShape)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        RadioButton(
            selected = selected,
            onClick = onClick
        )
    }
}

@Composable
private fun AccentColorOptionRow(
    label: String,
    prefValue: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val accent = remember(prefValue) { AccentColorConfig.fromPrefValue(prefValue) }
    val (lightPrimary, darkPrimary) = remember(accent, context) {
        accentSwatchColors(accent, context)
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SplitAccentSwatch(
            leftColor = lightPrimary,
            rightColor = darkPrimary,
            borderColor = borderColor
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (accent == AccentColor.SYSTEM) {
                Text(
                    text = stringResource(R.string.accent_system_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        RadioButton(
            selected = selected,
            onClick = onClick
        )
    }
}

private const val SWATCH_LEFT_START_ANGLE = 90f
private const val SWATCH_RIGHT_START_ANGLE = -90f
private const val SWATCH_HALF_SWEEP = 180f
private const val SCROLLBAR_ALPHA = 0.45f
private const val SCROLLBAR_WIDTH_DP = 3.5f

private fun Modifier.verticalScrollbar(
    state: LazyListState,
    color: ComposeColor
): Modifier = drawWithContent {
    drawContent()
    val layoutInfo = state.layoutInfo
    val totalItems = layoutInfo.totalItemsCount
    val visibleItems = layoutInfo.visibleItemsInfo
    val canScroll = state.canScrollForward || state.canScrollBackward
    if (visibleItems.isNotEmpty() && canScroll) {
        val avgItemHeight = visibleItems.sumOf { it.size }.toFloat() / visibleItems.size
        val estimatedTotalHeight = avgItemHeight * totalItems
        val viewportHeight = size.height
        if (estimatedTotalHeight > viewportHeight) {
            val thumbHeight = (viewportHeight / estimatedTotalHeight * viewportHeight)
                .coerceAtLeast(24.dp.toPx())
            val firstIndex = state.firstVisibleItemIndex
            val firstOffset = state.firstVisibleItemScrollOffset
            val scrollProgress = ((firstIndex * avgItemHeight + firstOffset) /
                (estimatedTotalHeight - viewportHeight)).coerceIn(0f, 1f)
            val thumbY = scrollProgress * (viewportHeight - thumbHeight)
            val widthPx = SCROLLBAR_WIDTH_DP.dp.toPx()
            drawRoundRect(
                color = color,
                topLeft = Offset(size.width - widthPx, thumbY),
                size = Size(widthPx, thumbHeight),
                cornerRadius = CornerRadius(widthPx / 2f, widthPx / 2f)
            )
        }
    }
}

@Composable
private fun SplitAccentSwatch(
    leftColor: ComposeColor,
    rightColor: ComposeColor,
    borderColor: ComposeColor
) {
    Canvas(modifier = Modifier.size(28.dp)) {
        val strokeWidth = 1.5.dp.toPx()
        drawArc(
            color = leftColor,
            startAngle = SWATCH_LEFT_START_ANGLE,
            sweepAngle = SWATCH_HALF_SWEEP,
            useCenter = true
        )
        drawArc(
            color = rightColor,
            startAngle = SWATCH_RIGHT_START_ANGLE,
            sweepAngle = SWATCH_HALF_SWEEP,
            useCenter = true
        )
        drawCircle(
            color = borderColor,
            style = Stroke(width = strokeWidth)
        )
    }
}

fun showMaterialEditTextPreferenceDialog(context: Context, preference: EditTextPreference) {
    val dialog = ComponentDialog(context)
    dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
    val isNumeric = preference is IntEditTextPreference
    val isLastFmKey = preference.key == "last_fm_api_key"

    val composeView = ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {
            RadioDroidTheme {
                var textValue by remember { mutableStateOf(preference.text.orEmpty()) }
                AlertDialog(
                    onDismissRequest = { dialog.dismiss() },
                    title = { Text(preference.dialogTitle?.toString() ?: preference.title?.toString().orEmpty()) },
                    text = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val msg = preference.dialogMessage?.toString()
                            if (!msg.isNullOrBlank()) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedTextField(
                                value = textValue,
                                onValueChange = { textValue = it },
                                singleLine = true,
                                keyboardOptions = if (isNumeric) {
                                    KeyboardOptions(keyboardType = KeyboardType.Number)
                                } else {
                                    KeyboardOptions.Default
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (isLastFmKey) {
                                val uriHandler = LocalUriHandler.current
                                Text(
                                    text = stringResource(R.string.settings_lastfm_get_key_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    textDecoration = TextDecoration.Underline,
                                    modifier = Modifier.clickable {
                                        uriHandler.openUri("https://www.last.fm/api/account/create")
                                    }
                                )
                            }
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            val finalValue = if (isLastFmKey) textValue.trim() else textValue
                            if (preference.callChangeListener(finalValue)) {
                                preference.text = finalValue
                            }
                            dialog.dismiss()
                        }) {
                            Text(stringResource(android.R.string.ok))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { dialog.dismiss() }) {
                            Text(stringResource(android.R.string.cancel))
                        }
                    }
                )
            }
        }
    }

    dialog.setContentView(composeView)
    dialog.show()
}
