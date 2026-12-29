package io.github.antonldev.radiodroid3.ui.settings

import android.widget.ImageView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.antonldev.radiodroid3.CountryFlagsLoader
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.ui.theme.AccentColorConfig
import io.github.antonldev.radiodroid3.ui.theme.accentSwatchColors
import io.github.antonldev.radiodroid3.utils.LocalCountryHelper

private const val SWATCH_BORDER_ALPHA = 0.33f
private const val SWATCH_STROKE_FRACTION = 0.06f
private const val SWATCH_START_LEFT = 90f
private const val SWATCH_START_RIGHT = -90f
private const val SWATCH_SWEEP = 180f
private const val SCROLLBAR_ALPHA = 0.45f
private const val SCROLLBAR_WIDTH_DP = 4
private const val MIN_THUMB_HEIGHT_PX = 36f
private const val SEARCHABLE_CHOICE_MIN_ENTRIES = 12

@Composable
internal fun AccentSwatchPreview(
    prefValue: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accent = AccentColorConfig.fromPrefValue(prefValue)
    val (lightColor, darkColor) = accentSwatchColors(accent, context)
    val borderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = SWATCH_BORDER_ALPHA)
    Canvas(modifier = modifier.size(24.dp)) {
        val stroke = size.minDimension * SWATCH_STROKE_FRACTION
        val inset = stroke / 2f
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val topLeft = Offset(inset, inset)
        drawArc(
            color = lightColor,
            startAngle = SWATCH_START_LEFT,
            sweepAngle = SWATCH_SWEEP,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize
        )
        drawArc(
            color = darkColor,
            startAngle = SWATCH_START_RIGHT,
            sweepAngle = SWATCH_SWEEP,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize
        )
        drawCircle(
            color = borderColor,
            radius = (size.minDimension - stroke) / 2f,
            style = Stroke(width = stroke)
        )
    }
}

@Composable
internal fun LocalCountryPreview(
    countryCode: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    when {
        countryCode == LocalCountryHelper.VALUE_NONE -> Unit
        countryCode.isBlank() || countryCode == LocalCountryHelper.VALUE_AUTO -> {
            Icon(
                painter = painterResource(R.drawable.ic_public_24dp),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = modifier.size(24.dp)
            )
        }
        else -> {
            val drawable = remember(countryCode) {
                CountryFlagsLoader.instance.getFlag(context, countryCode)
            }
            if (drawable != null) {
                AndroidView(
                    modifier = modifier
                        .size(width = 28.dp, height = 20.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    factory = { ctx ->
                        ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
                    },
                    update = { iv -> iv.setImageDrawable(drawable) }
                )
            }
        }
    }
}

@Composable
internal fun ChoiceSettingDialog(
    item: SettingItem.Choice,
    currentValue: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val isSearchable = item.entries.size > SEARCHABLE_CHOICE_MIN_ENTRIES
    var searchQuery by remember { mutableStateOf("") }
    val filteredEntries = remember(item.entries, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            item.entries
        } else {
            item.entries.filter { (value, label) ->
                label.contains(q, ignoreCase = true) || value.contains(q, ignoreCase = true)
            }
        }
    }
    val listState = rememberLazyListState()
    val scrollbarColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = SCROLLBAR_ALPHA)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isSearchable) {
                    ChoiceSearchField(query = searchQuery, onQueryChange = { searchQuery = it })
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScrollbar(listState = listState, color = scrollbarColor)
                ) {
                    items(filteredEntries, key = { it.first }) { (value, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelect(value)
                                    onDismiss()
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp)
                        ) {
                            RadioButton(
                                selected = value == currentValue,
                                onClick = {
                                    onSelect(value)
                                    onDismiss()
                                }
                            )
                            if (item.previewType == ChoicePreviewType.ACCENT_COLOR) {
                                AccentSwatchPreview(prefValue = value)
                            } else if (item.previewType == ChoicePreviewType.LOCAL_COUNTRY) {
                                LocalCountryPreview(countryCode = value)
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )
}

@Composable
private fun ChoiceSearchField(
    query: String,
    onQueryChange: (String) -> Unit
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        placeholder = { Text(stringResource(R.string.action_search)) },
        leadingIcon = {
            Icon(
                painter = painterResource(R.drawable.ic_search_24dp),
                contentDescription = null
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close_24dp),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        modifier = Modifier.fillMaxWidth()
    )
}

private fun Modifier.verticalScrollbar(
    listState: LazyListState,
    color: Color
): Modifier = drawWithContent {
    drawContent()
    val layoutInfo = listState.layoutInfo
    val totalItems = layoutInfo.totalItemsCount
    val visibleItems = layoutInfo.visibleItemsInfo
    if (totalItems <= 0 || visibleItems.size >= totalItems) return@drawWithContent

    val firstVisible = visibleItems.firstOrNull() ?: return@drawWithContent
    val viewportHeight = size.height
    val thumbHeight = (viewportHeight * visibleItems.size / totalItems.toFloat())
        .coerceAtLeast(MIN_THUMB_HEIGHT_PX)
        .coerceAtMost(viewportHeight)
    val itemHeight = firstVisible.size.coerceAtLeast(1)
    val scrollFraction = (firstVisible.index + (-firstVisible.offset / itemHeight.toFloat())) /
        (totalItems - visibleItems.size).coerceAtLeast(1).toFloat()
    val thumbTop = (viewportHeight - thumbHeight) * scrollFraction.coerceIn(0f, 1f)
    val barWidth = SCROLLBAR_WIDTH_DP.dp.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(x = size.width - barWidth, y = thumbTop),
        size = Size(width = barWidth, height = thumbHeight),
        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
    )
}

@Composable
internal fun TextInputSettingDialog(
    item: SettingItem.TextInput,
    currentValue: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(currentValue) { mutableStateOf(currentValue) }
    val trimmed = text.trim()
    val isValid = !item.isNumeric || trimmed.toIntOrNull() != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { input ->
                        val filtered = if (item.isNumeric) {
                            input.filter { it.isDigit() }
                        } else {
                            input
                        }
                        text = item.maxLength?.let { max -> filtered.take(max) } ?: filtered
                    },
                    singleLine = true,
                    isError = !isValid,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (item.isNumeric) KeyboardType.Number else KeyboardType.Text
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (item.isLastFmKey) {
                    Text(
                        text = stringResource(R.string.settings_lastfm_api_key_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = isValid,
                onClick = {
                    onSave(trimmed)
                    onDismiss()
                }
            ) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )
}
