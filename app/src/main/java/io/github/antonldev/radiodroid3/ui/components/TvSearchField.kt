package io.github.antonldev.radiodroid3.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import io.github.antonldev.radiodroid3.Utils

private val TV_ACTIVATE_KEYS = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter)

internal data class TvSearchField(
    val readOnly: Boolean,
    val modifier: Modifier,
    val activate: () -> Unit
)

/**
 * Prevents Android TV D-pad pass-through focus from auto-opening the soft keyboard on search
 * bars; pressing Center/Enter activates editing, while Up/Down moves focus out of the field.
 */
@Composable
internal fun rememberTvSearchFieldState(): TvSearchField {
    val context = LocalContext.current
    val isTv = remember(context) { Utils.isRunningOnTV(context) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val view = LocalView.current
    var isEditing by remember { mutableStateOf(false) }

    val tvModifier = if (!isTv) {
        Modifier
    } else {
        Modifier
            .onFocusChanged { focusState ->
                if (!focusState.isFocused) {
                    isEditing = false
                }
            }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) {
                    false
                } else {
                    when {
                        !isEditing && event.key in TV_ACTIVATE_KEYS -> {
                            isEditing = true
                            keyboardController?.show()
                            true
                        }
                        event.key == Key.DirectionDown -> {
                            isEditing = false
                            focusManager.moveFocus(FocusDirection.Down) ||
                                view.focusSearch(android.view.View.FOCUS_DOWN)?.requestFocus() == true
                        }
                        event.key == Key.DirectionUp -> {
                            isEditing = false
                            focusManager.moveFocus(FocusDirection.Up) ||
                                view.focusSearch(android.view.View.FOCUS_UP)?.requestFocus() == true
                        }
                        else -> false
                    }
                }
            }
    }

    return TvSearchField(
        readOnly = isTv && !isEditing,
        modifier = tvModifier,
        activate = {
            if (isTv) {
                isEditing = true
            }
        }
    )
}
