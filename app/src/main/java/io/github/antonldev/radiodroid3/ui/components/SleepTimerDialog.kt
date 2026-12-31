package io.github.antonldev.radiodroid3.ui.components

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.ComponentDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import io.github.antonldev.radiodroid3.service.SleepTimerChoice
import io.github.antonldev.radiodroid3.service.SleepTimerEndTime
import io.github.antonldev.radiodroid3.service.SleepTimerPreferences
import io.github.antonldev.radiodroid3.service.SleepTimerPreferences.Mode
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import io.github.antonldev.radiodroid3.utils.HapticCategory
import io.github.antonldev.radiodroid3.utils.HapticHelper
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

private const val MAX_SLEEP_MINUTES = 120
private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3600L
private const val MINUTES_PER_HOUR = 60
private const val ONE_SECOND_MS = 1000L
private const val SUGGESTED_END_MINUTES_AHEAD = 60
private val SLEEP_PRESET_MINUTES = listOf(15, 30, 45, 60, 90)

/** Formats [seconds] as H:MM:SS when >= 1 hour, or MM:SS when under 1 hour. */
fun formatSleepTimerRemaining(seconds: Long): String {
    val safeSeconds = seconds.coerceAtLeast(0L)
    val hours = safeSeconds / SECONDS_PER_HOUR
    val mins = (safeSeconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
    val secs = safeSeconds % SECONDS_PER_MINUTE
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

/** Local time of day, formatted the way the user's device shows times (12 or 24 hours). */
fun formatTimeOfDay(context: Context, hour: Int, minute: Int): String {
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
    }
    return DateFormat.getTimeFormat(context).format(cal.time)
}

/** Time of day at which a sleep timer with [remainingSeconds] left stops playback. */
fun formatSleepTimerEnd(context: Context, remainingSeconds: Long): String {
    val endMs = SleepTimerEndTime.endsAtMs(System.currentTimeMillis(), remainingSeconds)
    return DateFormat.getTimeFormat(context).format(java.util.Date(endMs))
}

private class SleepTimerDialogState(prefs: SleepTimerPreferences) {
    var mode by mutableStateOf(prefs.mode)
    var minutes by mutableFloatStateOf(prefs.minutes.coerceIn(1, MAX_SLEEP_MINUTES).toFloat())
    var endTime by mutableStateOf(
        prefs.endTime ?: SleepTimerEndTime.suggestedEnd(System.currentTimeMillis(), SUGGESTED_END_MINUTES_AHEAD)
    )

    val choice: SleepTimerChoice
        get() = when (mode) {
            Mode.DURATION -> SleepTimerChoice.Duration(minutes.roundToInt())
            Mode.END_TIME -> SleepTimerChoice.EndTime(endTime.hour, endTime.minute)
        }
}

@Composable
private fun SleepTimerDialogContent(
    prefs: SleepTimerPreferences,
    activeSeconds: Long,
    onApply: (SleepTimerChoice) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val state = remember { SleepTimerDialogState(prefs) }
    var remainingSeconds by remember { mutableLongStateOf(activeSeconds.coerceAtLeast(0L)) }

    LaunchedEffect(activeSeconds) {
        remainingSeconds = activeSeconds.coerceAtLeast(0L)
        while (remainingSeconds > 0L) {
            delay(ONE_SECOND_MS)
            remainingSeconds = (remainingSeconds - 1L).coerceAtLeast(0L)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_alarm_sleep_timer)) },
        text = { SleepTimerDialogBody(state, remainingSeconds) },
        confirmButton = {
            val view = LocalView.current
            Button(onClick = {
                HapticHelper.performClick(view, HapticCategory.ALARMS)
                val choice = state.choice
                onApply(choice)
                Toast.makeText(context, confirmationText(context, choice), Toast.LENGTH_SHORT).show()
                onDismiss()
            }) {
                Text(stringResource(R.string.sleep_timer_apply))
            }
        },
        dismissButton = {
            val view = LocalView.current
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (remainingSeconds > 0L) {
                    TextButton(onClick = {
                        HapticHelper.performClick(view, HapticCategory.ALARMS)
                        onClear()
                        Toast.makeText(context, "Sleep timer cancelled", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }) {
                        Text("Cancel timer")
                    }
                } else {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(android.R.string.cancel))
                    }
                }
            }
        }
    )
}

private fun confirmationText(context: Context, choice: SleepTimerChoice): String = when (choice) {
    is SleepTimerChoice.Duration -> context.getString(R.string.sleep_timer_set_duration, choice.minutes)
    is SleepTimerChoice.EndTime ->
        context.getString(R.string.sleep_timer_stops_at, formatTimeOfDay(context, choice.hour, choice.minute))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SleepTimerDialogBody(state: SleepTimerDialogState, remainingSeconds: Long) {
    val modes = listOf(
        Mode.DURATION to stringResource(R.string.sleep_timer_mode_duration),
        Mode.END_TIME to stringResource(R.string.sleep_timer_mode_end_time)
    )
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (remainingSeconds > 0L) {
            ActiveTimerBadge(remainingSeconds)
        }
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            modes.forEachIndexed { index, (mode, label) ->
                SegmentedButton(
                    selected = state.mode == mode,
                    onClick = { state.mode = mode },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                    label = { Text(label) }
                )
            }
        }
        when (state.mode) {
            Mode.DURATION -> DurationPicker(state.minutes) { state.minutes = it }
            Mode.END_TIME -> EndTimePicker(state.endTime) { state.endTime = it }
        }
    }
}

@Composable
private fun ActiveTimerBadge(remainingSeconds: Long) {
    val context = LocalContext.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = formatSleepTimerRemaining(remainingSeconds),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                text = stringResource(R.string.sleep_timer_stops_at, formatSleepTimerEnd(context, remainingSeconds)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DurationPicker(minutes: Float, onMinutesChange: (Float) -> Unit) {
    val rounded = minutes.roundToInt()
    Text(
        text = "$rounded min",
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary
    )
    Slider(
        value = minutes,
        onValueChange = onMinutesChange,
        valueRange = 1f..MAX_SLEEP_MINUTES.toFloat(),
        modifier = Modifier.fillMaxWidth()
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        SLEEP_PRESET_MINUTES.forEach { preset ->
            FilterChip(
                selected = rounded == preset,
                onClick = { onMinutesChange(preset.toFloat()) },
                label = { Text("${preset}m") }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EndTimePicker(
    endTime: SleepTimerEndTime.HourMinute,
    onEndTimeChange: (SleepTimerEndTime.HourMinute) -> Unit
) {
    val context = LocalContext.current
    var showTimePicker by remember { mutableStateOf(false) }
    val secondsLeft = SleepTimerChoice.EndTime(endTime.hour, endTime.minute).seconds(System.currentTimeMillis())
    // Round up so 12:40 picked at 11:35:20 reads "1 h 05 min", like the clock difference.
    val totalMinutes = (secondsLeft + SECONDS_PER_MINUTE.toInt() - 1) / SECONDS_PER_MINUTE.toInt()
    val hours = totalMinutes / MINUTES_PER_HOUR
    val mins = totalMinutes % MINUTES_PER_HOUR

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { showTimePicker = true },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = formatTimeOfDay(context, endTime.hour, endTime.minute),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = if (hours > 0) {
                    stringResource(R.string.sleep_timer_in, hours, mins)
                } else {
                    "In $mins min"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.sleep_timer_change_time),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }

    if (showTimePicker) {
        val pickerState = rememberTimePickerState(
            initialHour = endTime.hour,
            initialMinute = endTime.minute,
            is24Hour = DateFormat.is24HourFormat(context)
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text(stringResource(R.string.sleep_timer_change_time)) },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                Button(onClick = {
                    onEndTimeChange(SleepTimerEndTime.HourMinute(pickerState.hour, pickerState.minute))
                    showTimePicker = false
                }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }
}

private fun showSleepTimerDialog(
    context: Context,
    prefs: SleepTimerPreferences,
    activeSeconds: Long,
    onApply: (SleepTimerChoice) -> Unit,
    onClear: () -> Unit
) {
    val dialog = ComponentDialog(context)
    dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

    val composeView = ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {
            RadioDroidTheme {
                SleepTimerDialogContent(
                    prefs = prefs,
                    activeSeconds = activeSeconds,
                    onApply = onApply,
                    onClear = onClear,
                    onDismiss = { dialog.dismiss() }
                )
            }
        }
    }

    dialog.setContentView(composeView)
    dialog.show()
}

/**
 * Opens the sleep timer dialog: stop playback after a duration or at a time of day.
 * The dialog opens on the last choice, and applying it replaces any running timer.
 */
fun openSleepTimerDialog(context: Context) {
    val prefs = SleepTimerPreferences(PreferenceManager.getDefaultSharedPreferences(context))
    showSleepTimerDialog(
        context = context,
        prefs = prefs,
        activeSeconds = PlayerServiceUtil.getTimerSeconds(),
        onApply = { choice ->
            PlayerServiceUtil.clearTimer()
            PlayerServiceUtil.addTimer(choice.seconds(System.currentTimeMillis()))
            prefs.remember(choice)
        },
        onClear = { PlayerServiceUtil.clearTimer() }
    )
}
