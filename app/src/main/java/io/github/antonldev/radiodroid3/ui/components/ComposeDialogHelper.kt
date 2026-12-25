package io.github.antonldev.radiodroid3.ui.components

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentDialog
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme

/**
 * Shows a Material 3 [ComponentDialog] backed by Compose and [RadioDroidTheme].
 */
fun showComposeDialog(
    context: Context,
    cancelable: Boolean = true,
    onDismiss: (() -> Unit)? = null,
    content: @Composable (dismiss: () -> Unit) -> Unit
): ComponentDialog {
    val dialog = ComponentDialog(context)
    dialog.setCancelable(cancelable)
    dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
    onDismiss?.let { cb -> dialog.setOnCancelListener { cb() } }
    val composeView = ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            val registryOwner = context as? ActivityResultRegistryOwner
            RadioDroidTheme {
                if (registryOwner != null) {
                    CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
                        content { dialog.dismiss() }
                    }
                } else {
                    content { dialog.dismiss() }
                }
            }
        }
    }
    dialog.setContentView(composeView)
    dialog.show()
    return dialog
}

/**
 * Shows a Material 3 confirmation [AlertDialog] with Confirm and optional Cancel buttons.
 */
fun showMaterialConfirmDialog(
    context: Context,
    title: String? = null,
    message: String,
    confirmText: String,
    cancelText: String? = null,
    cancelable: Boolean = true,
    onCancel: (() -> Unit)? = null,
    onConfirm: () -> Unit
): ComponentDialog = showComposeDialog(context, cancelable = cancelable, onDismiss = onCancel) { dismiss ->
    AlertDialog(
        onDismissRequest = {
            if (cancelable) {
                onCancel?.invoke()
                dismiss()
            }
        },
        title = title?.let { { Text(it) } },
        text = { Text(message) },
        confirmButton = {
            Button(onClick = {
                dismiss()
                onConfirm()
            }) {
                Text(confirmText)
            }
        },
        dismissButton = cancelText?.let {
            {
                TextButton(onClick = {
                    dismiss()
                    onCancel?.invoke()
                }) {
                    Text(it)
                }
            }
        }
    )
}
