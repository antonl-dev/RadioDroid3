package io.github.antonldev.radiodroid3.ui.components

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.station.DataRadioStation

fun showAddCustomStationDialog(
    context: Context,
    onAdded: (DataRadioStation) -> Unit
) {
    showComposeDialog(context) { dismiss ->
        AddCustomStationDialog(
            onDismiss = dismiss,
            onAdd = { name, url, tags, iconUrl ->
                val customStation = DataRadioStation.createCustom(name, url, tags, iconUrl)
                dismiss()
                onAdded(customStation)
            }
        )
    }
}

@Composable
internal fun AddCustomStationDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, streamUrl: String, tags: String, iconUrl: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var streamUrl by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var iconUrl by remember { mutableStateOf("") }
    val draftIconKey = remember { "custom_${System.currentTimeMillis()}" }
    var urlError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_add_custom_station)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                StationIconPickerSection(
                    stationUuidKey = draftIconKey,
                    iconUrl = iconUrl,
                    onIconUrlChange = { iconUrl = it }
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
                    onAdd(name.trim().ifEmpty { trimmedUrl }, trimmedUrl, tags.trim(), iconUrl.trim())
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
