package io.github.antonldev.radiodroid3

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.widget.ImageView
import androidx.activity.ComponentDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.DialogFragment
import io.github.antonldev.radiodroid3.interfaces.IApplicationSelected
import io.github.antonldev.radiodroid3.players.ExternalPlayerHelper
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme

class ApplicationSelectorDialog : DialogFragment() {
    private var callback: IApplicationSelected? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        val viableApps = ExternalPlayerHelper.queryViablePlayers(context)

        val dialog = ComponentDialog(requireActivity())
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    AlertDialog(
                        onDismissRequest = { dismiss() },
                        title = { Text(stringResource(R.string.alert_select_external_alarm_app)) },
                        text = {
                            if (viableApps.isEmpty()) {
                                Text(
                                    text = "No compatible external audio player apps found.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 360.dp)
                                ) {
                                    items(viableApps, key = { it.packageName }) { app ->
                                        ListItem(
                                            leadingContent = {
                                                AndroidView(
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .clip(RoundedCornerShape(8.dp)),
                                                    factory = { ctx ->
                                                        ImageView(ctx).apply {
                                                            scaleType = ImageView.ScaleType.FIT_CENTER
                                                        }
                                                    },
                                                    update = { iv ->
                                                        iv.setImageDrawable(
                                                            ExternalPlayerHelper.loadAppIcon(
                                                                iv.context,
                                                                app.packageName
                                                            )
                                                        )
                                                    }
                                                )
                                            },
                                            headlineContent = { Text(app.label) },
                                            supportingContent = if (app.isRecommended) {
                                                { Text("Recommended") }
                                            } else {
                                                null
                                            },
                                            colors = ListItemDefaults.colors(containerColor = ComposeColor.Transparent),
                                            modifier = Modifier.clickable {
                                                callback?.onAppSelected(app.packageName, app.activityName)
                                                dismiss()
                                            }
                                        )
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { dismiss() }) {
                                Text(stringResource(android.R.string.cancel))
                            }
                        }
                    )
                }
            }
        }
        dialog.setContentView(composeView)
        return dialog
    }

    fun setCallback(callback: IApplicationSelected?) {
        this.callback = callback
    }
}
