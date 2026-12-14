package io.github.antonldev.radiodroid3.alarm

import android.app.Dialog
import android.app.TimePickerDialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.text.format.DateFormat
import android.widget.TimePicker
import androidx.activity.ComponentDialog
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.DialogFragment
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import java.util.Calendar

class TimePickerFragment : DialogFragment, TimePickerDialog.OnTimeSetListener {
    private var callback: TimePickerDialog.OnTimeSetListener? = null
    private val initialHour: Int
    private val initialMinute: Int

    constructor() {
        val c = Calendar.getInstance()
        initialHour = c.get(Calendar.HOUR_OF_DAY)
        initialMinute = c.get(Calendar.MINUTE)
    }

    constructor(initialHour: Int, initialMinute: Int) {
        this.initialHour = initialHour
        this.initialMinute = initialMinute
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val ctx = requireContext()
        val is24Hour = DateFormat.is24HourFormat(ctx)
        val dialog = ComponentDialog(requireActivity())
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val composeView = ComposeView(ctx).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    val state = rememberTimePickerState(
                        initialHour = initialHour,
                        initialMinute = initialMinute,
                        is24Hour = is24Hour
                    )
                    AlertDialog(
                        onDismissRequest = { dismiss() },
                        title = { Text(stringResource(R.string.nav_item_alarm)) },
                        text = { TimePicker(state = state) },
                        confirmButton = {
                            Button(onClick = {
                                onTimeSet(TimePicker(ctx), state.hour, state.minute)
                                dismiss()
                            }) {
                                Text(stringResource(android.R.string.ok))
                            }
                        },
                        dismissButton = {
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

    fun setCallback(callback: TimePickerDialog.OnTimeSetListener?) {
        this.callback = callback
    }

    override fun onTimeSet(view: TimePicker, hourOfDay: Int, minute: Int) {
        callback?.let {
            it.onTimeSet(view, hourOfDay, minute)
            callback = null
        }
    }
}
