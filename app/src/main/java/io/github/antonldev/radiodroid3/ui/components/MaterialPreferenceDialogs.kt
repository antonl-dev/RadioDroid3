package io.github.antonldev.radiodroid3.ui.components

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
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
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                ) {
                    items(filteredOptions, key = { it.second }) { (entry, value) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectOption(value) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            RadioButton(
                                selected = value == currentValue,
                                onClick = { selectOption(value) }
                            )
                            Text(
                                text = entry,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )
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
