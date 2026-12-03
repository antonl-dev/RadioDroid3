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
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.appcompat.app.AlertDialog as AppCompatAlertDialog
import io.github.antonldev.radiodroid3.station.StationsTab
import io.github.antonldev.radiodroid3.station.StationsTabConfig
import io.github.antonldev.radiodroid3.station.TabItemState
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme

fun showCustomizeTabsDialog(
    context: Context,
    prefs: SharedPreferences,
    onSaved: () -> Unit = {}
) {
    var dialogRef: AppCompatAlertDialog? = null
    val composeView = ComposeView(context).apply {
        setContent {
            RadioDroidTheme {
                CustomizeTabsDialogContent(
                    initialItems = StationsTabConfig.loadTabConfig(prefs),
                    onDismiss = { dialogRef?.dismiss() },
                    onReset = {
                        StationsTabConfig.resetTabConfig(prefs)
                        dialogRef?.dismiss()
                        onSaved()
                    },
                    onSave = { updated ->
                        StationsTabConfig.saveTabConfig(prefs, updated)
                        dialogRef?.dismiss()
                        onSaved()
                    }
                )
            }
        }
    }
    dialogRef = AppCompatAlertDialog.Builder(context)
        .setView(composeView)
        .create()
    dialogRef.show()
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
                            IconButton(
                                enabled = index > 0,
                                onClick = {
                                    val mutable = items.toMutableList()
                                    val moved = mutable.removeAt(index)
                                    mutable.add(index - 1, moved)
                                    items = mutable
                                }
                            ) {
                                Text("↑", style = MaterialTheme.typography.titleMedium)
                            }
                            IconButton(
                                enabled = index < items.lastIndex,
                                onClick = {
                                    val mutable = items.toMutableList()
                                    val moved = mutable.removeAt(index)
                                    mutable.add(index + 1, moved)
                                    items = mutable
                                }
                            ) {
                                Text("↓", style = MaterialTheme.typography.titleMedium)
                            }
                            Switch(
                                checked = item.enabled,
                                enabled = item.tab.canHide,
                                onCheckedChange = { checked ->
                                    items = items.mapIndexed { i, existing ->
                                        if (i == index) existing.copy(enabled = checked) else existing
                                    }
                                }
                            )
                        }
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
