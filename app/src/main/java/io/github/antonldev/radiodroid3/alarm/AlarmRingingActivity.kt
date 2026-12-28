package io.github.antonldev.radiodroid3.alarm

import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Date
import java.util.concurrent.TimeUnit

/** Full-screen alarm shown over the lock screen while a radio alarm rings: Snooze or Stop. */
class AlarmRingingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()

        val stationName = intent.getStringExtra(AlarmRinging.EXTRA_STATION_NAME).orEmpty()
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        val snoozeMinutes = AlarmSettings.snoozeMinutes(prefs)
        val alarmDurationMs = TimeUnit.MINUTES.toMillis(AlarmSettings.timeoutMinutes(prefs).toLong())

        setContent {
            RadioDroidTheme {
                AlarmRingingScreen(
                    stationName = stationName,
                    snoozeMinutes = snoozeMinutes,
                    onSnooze = {
                        AlarmRinging.snooze(this)
                        finish()
                    },
                    onStop = {
                        AlarmRinging.stop(this)
                        finish()
                    }
                )
            }
        }

        // Close when the alarm ends elsewhere: notification action, player stopped, or alarm duration over.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                AlarmRinging.ringing.collect { if (it == null) finish() }
            }
        }
        lifecycleScope.launch {
            delay(alarmDurationMs)
            AlarmRinging.dismiss(this@AlarmRingingActivity)
            finish()
        }
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

private const val CLOCK_REFRESH_MS = 1_000L
private const val CLOCK_TEXT_SP = 72

@Composable
private fun AlarmRingingScreen(
    stationName: String,
    snoozeMinutes: Int,
    onSnooze: () -> Unit,
    onStop: () -> Unit
) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(CLOCK_REFRESH_MS)
        }
    }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = DateFormat.getTimeFormat(context).format(now),
                fontSize = CLOCK_TEXT_SP.sp,
                fontWeight = FontWeight.Light,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.action_alarm),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            if (stationName.isNotEmpty()) {
                Text(
                    text = stationName,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(48.dp))
            FilledTonalButton(onClick = onSnooze, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                Text(
                    text = stringResource(R.string.alarm_snooze_for, snoozeMinutes),
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Spacer(Modifier.height(16.dp))
            Button(onClick = onStop, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                Text(text = stringResource(R.string.action_stop), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
