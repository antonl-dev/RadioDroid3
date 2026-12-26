package io.github.antonldev.radiodroid3.ui.components

import android.widget.Toast
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.antonldev.radiodroid3.FavouriteManager
import io.github.antonldev.radiodroid3.HistoryManager
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.service.PlayerEvents
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import io.github.antonldev.radiodroid3.utils.CustomStationIconHelper

internal fun applyCustomStationIcon(
    favouriteManager: FavouriteManager,
    stationUuid: String,
    newIconUrl: String,
    historyManager: HistoryManager? = null
) {
    favouriteManager.updateStationIcon(stationUuid, newIconUrl)
    historyManager?.updateStationIcon(stationUuid, newIconUrl)
    val playingStation = PlayerServiceUtil.getCurrentStation()
    if (playingStation?.stationUuid == stationUuid) {
        playingStation.iconUrl = newIconUrl
        PlayerEvents.notifyMetaUpdate()
    }
}

@Composable
internal fun CustomIconDialog(
    stationUuid: String,
    initialIconUrl: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val context = LocalContext.current
    var iconUrl by remember(stationUuid) { mutableStateOf(initialIconUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.custom_icon_dialog_title)) },
        text = {
            StationIconPickerSection(
                stationUuidKey = stationUuid,
                iconUrl = iconUrl,
                onIconUrlChange = { iconUrl = it }
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleaned = iconUrl.trim()
                    if (cleaned.isEmpty()) {
                        CustomStationIconHelper.deleteCustomIcons(context, stationUuid)
                    }
                    onSave(cleaned)
                }
            ) {
                Text(stringResource(R.string.custom_icon_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
internal fun StationIconPickerSection(
    stationUuidKey: String,
    iconUrl: String,
    onIconUrlChange: (String) -> Unit
) {
    val context = LocalContext.current
    val hasRegistryOwner = LocalActivityResultRegistryOwner.current != null

    val imagePicker = if (hasRegistryOwner) {
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri ->
            if (uri != null) {
                val savedUri = CustomStationIconHelper.savePickedIcon(context, stationUuidKey, uri)
                if (savedUri != null) {
                    onIconUrlChange(savedUri)
                } else {
                    Toast.makeText(
                        context,
                        context.getString(R.string.custom_icon_save_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    } else {
        null
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StationArtworkBox(
            url = iconUrl.trim().takeIf { it.isNotEmpty() },
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(14.dp)),
            useThumbnail = false,
            fillBounds = true
        )
        OutlinedTextField(
            value = iconUrl,
            onValueChange = onIconUrlChange,
            label = { Text(stringResource(R.string.custom_icon_url_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (imagePicker != null || iconUrl.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (imagePicker != null) {
                    OutlinedButton(
                        onClick = { imagePicker.launch("image/*") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.custom_icon_pick_image))
                    }
                }
                if (iconUrl.isNotBlank()) {
                    TextButton(
                        onClick = {
                            CustomStationIconHelper.deleteCustomIcons(context, stationUuidKey)
                            onIconUrlChange("")
                        }
                    ) {
                        Text(stringResource(R.string.custom_icon_reset))
                    }
                }
            }
        }
    }
}
