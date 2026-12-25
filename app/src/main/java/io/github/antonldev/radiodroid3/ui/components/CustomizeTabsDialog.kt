package io.github.antonldev.radiodroid3.ui.components

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.antonldev.radiodroid3.station.StationsTab
import io.github.antonldev.radiodroid3.station.StationsTabConfig
import io.github.antonldev.radiodroid3.station.TabItemState

fun showCustomizeTabsDialog(
    context: Context,
    prefs: SharedPreferences,
    onSaved: () -> Unit = {}
) {
    showComposeDialog(context) { dismiss ->
        CustomizeTabsDialogContent(
            initialItems = StationsTabConfig.loadTabConfig(prefs),
            onDismiss = dismiss,
            onReset = {
                StationsTabConfig.resetTabConfig(prefs)
                dismiss()
                onSaved()
            },
            onSave = { updated ->
                StationsTabConfig.saveTabConfig(prefs, updated)
                dismiss()
                onSaved()
            }
        )
    }
}

@Composable
internal fun CustomizeTabsDialogContent(
    initialItems: List<TabItemState>,
    onDismiss: () -> Unit,
    onReset: () -> Unit,
    onSave: (List<TabItemState>) -> Unit
) {
    var items by remember { mutableStateOf(initialItems) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Customize Stations tabs") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Reorder or hide tabs. Search is always kept enabled.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(
                        items = items,
                        key = { _, item -> item.tab.id }
                    ) { index, item ->
                        CustomizeTabRow(
                            item = item,
                            canMoveUp = index > 0,
                            canMoveDown = index < items.lastIndex,
                            onMove = { delta ->
                                val mutable = items.toMutableList()
                                val moved = mutable.removeAt(index)
                                mutable.add(index + delta, moved)
                                items = mutable
                            },
                            onToggle = { checked ->
                                items = items.mapIndexed { i, existing ->
                                    if (i == index) existing.copy(enabled = checked) else existing
                                }
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(items) }) {
                Text("Save")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onReset) {
                    Text("Reset")
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        }
    )
}

@Composable
private fun CustomizeTabRow(
    item: TabItemState,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(item.tab.titleRes),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        IconButton(enabled = canMoveUp, onClick = { onMove(-1) }) {
            Text("↑", style = MaterialTheme.typography.titleMedium)
        }
        IconButton(enabled = canMoveDown, onClick = { onMove(1) }) {
            Text("↓", style = MaterialTheme.typography.titleMedium)
        }
        Switch(
            checked = item.enabled,
            enabled = item.tab.canHide,
            onCheckedChange = onToggle
        )
    }
}
