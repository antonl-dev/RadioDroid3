package io.github.antonldev.radiodroid3.ui.components

import android.content.Context
import androidx.appcompat.app.AlertDialog as AppCompatAlertDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme

fun showAddCustomStationDialog(
    context: Context,
    onAdded: (DataRadioStation) -> Unit
) {
    var dialogRef: AppCompatAlertDialog? = null
    val composeView = ComposeView(context).apply {
        setContent {
            RadioDroidTheme {
                AddCustomStationDialog(
                    onDismiss = { dialogRef?.dismiss() },
                    onAdd = { name, url, tags ->
                        val customStation = DataRadioStation.createCustom(name, url, tags)
                        dialogRef?.dismiss()
                        onAdded(customStation)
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
internal fun AddCustomStationDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, streamUrl: String, tags: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var streamUrl by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var urlError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_add_custom_station)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Station name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = streamUrl,
                    onValueChange = {
                        streamUrl = it
                        urlError = null
                    },
                    label = { Text("Stream URL (http:// or https://)") },
                    isError = urlError != null,
                    supportingText = urlError?.let { err -> { Text(err) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("Tags (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val trimmedUrl = streamUrl.trim()
                val validScheme = trimmedUrl.startsWith("http://", ignoreCase = true) ||
                    trimmedUrl.startsWith("https://", ignoreCase = true)
                if (!validScheme || trimmedUrl.length < 10) {
                    urlError = "Enter a valid http:// or https:// stream URL"
                } else {
                    onAdd(name.trim().ifEmpty { trimmedUrl }, trimmedUrl, tags.trim())
                }
            }) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
