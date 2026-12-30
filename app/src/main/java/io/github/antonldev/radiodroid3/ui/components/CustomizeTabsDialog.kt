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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.antonldev.radiodroid3.station.StationsTabConfig
import io.github.antonldev.radiodroid3.station.TabItemState
import io.github.antonldev.radiodroid3.utils.HapticCategory
import io.github.antonldev.radiodroid3.utils.HapticHelper
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private const val DRAG_ALPHA = 0.85f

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
                CustomizeTabsList(
                    items = items,
                    onMove = { from, to ->
                        items = items.toMutableList().apply { add(to, removeAt(from)) }
                    },
                    onToggle = { index, checked ->
                        items = items.mapIndexed { i, existing ->
                            if (i == index) existing.copy(enabled = checked) else existing
                        }
                    }
                )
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
private fun CustomizeTabsList(
    items: List<TabItemState>,
    onMove: (Int, Int) -> Unit,
    onToggle: (Int, Boolean) -> Unit
) {
    val view = LocalView.current
    val listState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(listState) { from, to ->
        onMove(from.index, to.index)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 360.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        itemsIndexed(
            items = items,
            key = { _, item -> item.tab.id }
        ) { index, item ->
            ReorderableItem(reorderableState, key = item.tab.id) { isDragging ->
                val actions = buildList {
                    if (index > 0) {
                        add(CustomAccessibilityAction("Move up") { onMove(index, index - 1); true })
                    }
                    if (index < items.lastIndex) {
                        add(CustomAccessibilityAction("Move down") { onMove(index, index + 1); true })
                    }
                }
                CustomizeTabRow(
                    item = item,
                    modifier = Modifier
                        .longPressDraggableHandle(
                            onDragStarted = {
                                HapticHelper.performTick(view, HapticCategory.FAVORITE)
                            },
                            onDragStopped = {
                                HapticHelper.performTick(view, HapticCategory.FAVORITE)
                            }
                        )
                        .graphicsLayer { alpha = if (isDragging) DRAG_ALPHA else 1f }
                        .let { mod ->
                            if (actions.isEmpty()) mod else mod.semantics { customActions = actions }
                        },
                    dragHandleModifier = Modifier.draggableHandle(
                        onDragStarted = {
                            HapticHelper.performTick(view, HapticCategory.FAVORITE)
                        },
                        onDragStopped = {
                            HapticHelper.performTick(view, HapticCategory.FAVORITE)
                        }
                    ),
                    onToggle = { checked -> onToggle(index, checked) }
                )
            }
        }
    }
}

@Composable
private fun CustomizeTabRow(
    item: TabItemState,
    modifier: Modifier = Modifier,
    dragHandleModifier: Modifier = Modifier,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ReorderDragHandle(modifier = dragHandleModifier)
        Text(
            text = stringResource(item.tab.titleRes),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = item.enabled,
            enabled = item.tab.canHide,
            onCheckedChange = onToggle
        )
    }
}
