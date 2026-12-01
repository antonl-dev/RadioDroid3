package io.github.antonldev.radiodroid3.ui.components

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
fun showMaterialSleepTimerDialog(
    context: Context,
    initialMinutes: Int,
    onApply: (Int) -> Unit,
    onClear: () -> Unit
) {
    val dialog = ComponentDialog(context)
    dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

    val composeView = ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {
            RadioDroidTheme {
                var minutes by remember { mutableFloatStateOf(initialMinutes.coerceIn(1, 120).toFloat()) }
                val presets = remember { listOf(15, 30, 45, 60, 90) }
                val rounded = minutes.roundToInt()

                AlertDialog(
                    onDismissRequest = { dialog.dismiss() },
                    title = { Text(stringResource(R.string.sleep_timer_title)) },
                    text = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "$rounded min",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Slider(
                                value = minutes,
                                onValueChange = { minutes = it },
                                valueRange = 1f..120f,
                                modifier = Modifier.fillMaxWidth()
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                            ) {
                                presets.forEach { preset ->
                                    FilterChip(
                                        selected = rounded == preset,
                                        onClick = { minutes = preset.toFloat() },
                                        label = { Text("${preset}m") }
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            onApply(rounded)
                            dialog.dismiss()
                        }) {
                            Text(stringResource(R.string.sleep_timer_apply))
                        }
                    },
                    dismissButton = {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                onClear()
                                dialog.dismiss()
                            }) {
                                Text(stringResource(R.string.sleep_timer_clear))
                            }
                        }
                    }
                )
            }
        }
    }

    dialog.setContentView(composeView)
    dialog.show()
}
