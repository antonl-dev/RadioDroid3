package io.github.antonldev.radiodroid3.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.utils.HapticCategory
import io.github.antonldev.radiodroid3.utils.HapticHelper

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun StarredControlsBar(
    folders: List<String>,
    selectedFolder: String?,
    reorderMode: Boolean,
    onSelectFolder: (String?) -> Unit,
    onCreateFolder: () -> Unit,
    onFolderLongPress: (String) -> Unit,
    onDoneReorder: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (reorderMode) {
            FilterChip(
                selected = true,
                onClick = onDoneReorder,
                label = { Text("Done") }
            )
        }
        FilterChip(
            selected = selectedFolder == null,
            onClick = { onSelectFolder(null) },
            label = { Text("All") }
        )
        folders.forEach { folder ->
            FilterChip(
                selected = selectedFolder == folder,
                onClick = { onSelectFolder(if (selectedFolder == folder) null else folder) },
                label = {
                    Text(
                        text = folder,
                        modifier = Modifier.combinedClickable(
                            onClick = { onSelectFolder(if (selectedFolder == folder) null else folder) },
                            onLongClick = { onFolderLongPress(folder) }
                        )
                    )
                }
            )
        }
        FilterChip(
            selected = false,
            onClick = onCreateFolder,
            label = { Text("+ Folder") }
        )
    }
}

@Composable
internal fun ReorderStepControls(
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = {
                HapticHelper.performTick(view, HapticCategory.FAVORITE)
                onMoveUp()
            },
            enabled = canMoveUp,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_expand_less_black_24dp),
                contentDescription = "Move up",
                tint = if (canMoveUp) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                }
            )
        }
        IconButton(
            onClick = {
                HapticHelper.performTick(view, HapticCategory.FAVORITE)
                onMoveDown()
            },
            enabled = canMoveDown,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_expand_more_black_24dp),
                contentDescription = "Move down",
                tint = if (canMoveDown) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                }
            )
        }
    }
}

@Composable
internal fun FolderNameDialog(
    title: String,
    initialName: String = "",
    confirmLabel: String = "Save",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Folder name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) onConfirm(trimmed)
                }
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    )
}

@Composable
internal fun FolderAssignDialog(
    folders: List<String>,
    currentFolder: String?,
    onDismiss: () -> Unit,
    onAssign: (String?) -> Unit
) {
    var newFolder by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move to folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onAssign(null) }) {
                    Text(if (currentFolder == null) "✓ None (uncategorized)" else "None (uncategorized)")
                }
                folders.forEach { folder ->
                    TextButton(onClick = { onAssign(folder) }) {
                        Text(if (currentFolder == folder) "✓ $folder" else folder)
                    }
                }
                OutlinedTextField(
                    value = newFolder,
                    onValueChange = { newFolder = it },
                    label = { Text("Or new folder") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = newFolder.trim()
                    if (trimmed.isNotEmpty()) onAssign(trimmed) else onDismiss()
                }
            ) {
                Text("Done")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
