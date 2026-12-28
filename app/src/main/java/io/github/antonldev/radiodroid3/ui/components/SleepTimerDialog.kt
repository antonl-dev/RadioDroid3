package io.github.antonldev.radiodroid3.ui.components

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.widget.Toast
import androidx.activity.ComponentDialog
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import io.github.antonldev.radiodroid3.utils.HapticCategory
import io.github.antonldev.radiodroid3.utils.HapticHelper
import kotlin.math.roundToInt

private const val MAX_SLEEP_MINUTES = 120
private const val SECONDS_PER_MINUTE = 60L
private const val ONE_SECOND_MS = 1000L
private val SLEEP_PRESET_MINUTES = listOf(15, 30, 45, 60, 90)

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun SleepTimerDialogContent(
    initialMinutes: Int,
    activeSeconds: Long,
    onApply: (Int) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var minutes by remember { mutableFloatStateOf(initialMinutes.coerceIn(1, MAX_SLEEP_MINUTES).toFloat()) }
    var remainingSeconds by remember { mutableLongStateOf(activeSeconds.coerceAtLeast(0L)) }
    val rounded = minutes.roundToInt()

    LaunchedEffect(activeSeconds) {
        remainingSeconds = activeSeconds.coerceAtLeast(0L)
        while (remainingSeconds > 0L) {
            delay(ONE_SECOND_MS)
            remainingSeconds = (remainingSeconds - 1L).coerceAtLeast(0L)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sleep_timer_title)) },
        text = {
            SleepTimerDialogBody(
                remainingSeconds = remainingSeconds,
                minutes = minutes,
                rounded = rounded,
                onMinutesChange = { minutes = it }
            )
        },
        confirmButton = {
            val view = LocalView.current
            Button(onClick = {
                HapticHelper.performClick(view, HapticCategory.ALARMS)
                onApply(rounded)
                Toast.makeText(context, "Sleep timer set for $rounded min", Toast.LENGTH_SHORT).show()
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepTimerDialogBody(
    remainingSeconds: Long,
    minutes: Float,
    rounded: Int,
    onMinutesChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (remainingSeconds > 0L) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = stringResource(
                        R.string.sleep_timer,
                        (remainingSeconds / SECONDS_PER_MINUTE).toInt(),
                        (remainingSeconds % SECONDS_PER_MINUTE).toInt()
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
        Text(
            text = "$rounded min",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        Slider(
            value = minutes,
            onValueChange = onMinutesChange,
            valueRange = 1f..120f,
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
}

fun showMaterialSleepTimerDialog(
    context: Context,
    initialMinutes: Int,
    activeSeconds: Long = 0L,
    onApply: (Int) -> Unit,
    onClear: () -> Unit
) {
    val dialog = ComponentDialog(context)
    dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

    val composeView = ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {
            RadioDroidTheme {
                SleepTimerDialogContent(
                    initialMinutes = initialMinutes,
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
