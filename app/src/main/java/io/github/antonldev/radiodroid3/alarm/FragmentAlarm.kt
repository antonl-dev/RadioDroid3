package io.github.antonldev.radiodroid3.alarm

import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TimePicker
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.preference.PreferenceManager
import kotlinx.coroutines.flow.MutableStateFlow
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.service.PlayerService
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import io.github.antonldev.radiodroid3.ui.components.showMaterialSleepTimerDialog
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import java.util.Locale
import java.util.Observer

class FragmentAlarm : Fragment(), TimePickerDialog.OnTimeSetListener {
    lateinit var ram: RadioAlarmManager
        private set

    private val alarmsState = MutableStateFlow<List<DataRadioStationAlarm>>(emptyList())
    private val timerSecondsState = MutableStateFlow(0L)
    private var timerReceiver: BroadcastReceiver? = null
    @Suppress("DEPRECATION")
    private var alarmsObserver: Observer? = null
    private var clickedAlarm: DataRadioStationAlarm? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val radioDroidApp = requireActivity().application as RadioDroidApp
        ram = radioDroidApp.alarmManager

        @Suppress("DEPRECATION")
        alarmsObserver = Observer { _, _ -> refreshListAndView() }

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    val alarms by alarmsState.collectAsStateWithLifecycle()
                    val timerSeconds by timerSecondsState.collectAsStateWithLifecycle()
                    AlarmsScreen(
                        alarms = alarms,
                        timerSeconds = timerSeconds,
                        onOpenSleepTimer = { openSleepTimerDialog() },
                        onClearSleepTimer = { PlayerServiceUtil.clearTimer() },
                        onAlarmClick = { clickOnItem(it) },
                        onToggleEnabled = { alarm, enabled -> ram.setEnabled(alarm.id, enabled) },
                        onToggleRepeating = { alarm -> ram.toggleRepeating(alarm.id) },
                        onToggleWeekday = { alarm, day -> ram.changeWeekDays(alarm.id, day) },
                        onDeleteAlarm = { alarm -> ram.remove(alarm.id) }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()

        refreshListAndView()
        timerSecondsState.value = PlayerServiceUtil.getTimerSeconds()
        @Suppress("DEPRECATION")
        alarmsObserver?.let { ram.savedAlarmsObservable.addObserver(it) }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                timerSecondsState.value = PlayerServiceUtil.getTimerSeconds()
            }
        }
        timerReceiver = receiver
        LocalBroadcastManager.getInstance(requireContext()).registerReceiver(
            receiver,
            IntentFilter(PlayerService.PLAYER_SERVICE_TIMER_UPDATE)
        )
    }

    override fun onPause() {
        super.onPause()

        timerReceiver?.let {
            LocalBroadcastManager.getInstance(requireContext()).unregisterReceiver(it)
            timerReceiver = null
        }
        @Suppress("DEPRECATION")
        alarmsObserver?.let { ram.savedAlarmsObservable.deleteObserver(it) }
    }

    private fun openSleepTimerDialog() {
        val ctx = context ?: return
        val prefs = PreferenceManager.getDefaultSharedPreferences(ctx)
        val currentSeconds = PlayerServiceUtil.getTimerSeconds()
        val initialMinutes = when {
            currentSeconds <= 0L -> prefs.getInt("sleep_timer_default_minutes", 10)
            currentSeconds < 60L -> 1
            else -> (currentSeconds / 60L).toInt()
        }
        showMaterialSleepTimerDialog(
            context = ctx,
            initialMinutes = initialMinutes,
            activeSeconds = currentSeconds,
            onApply = { minutes ->
                PlayerServiceUtil.clearTimer()
                PlayerServiceUtil.addTimer(minutes * 60)
                prefs.edit().putInt("sleep_timer_default_minutes", minutes).apply()
            },
            onClear = {
                PlayerServiceUtil.clearTimer()
            }
        )
    }

    private fun refreshListAndView() {
        alarmsState.value = ram.getList().toList()
    }

    private fun clickOnItem(anObject: DataRadioStationAlarm) {
        clickedAlarm = anObject
        val newFragment = TimePickerFragment(anObject.hour, anObject.minute)
        newFragment.setCallback(this)
        newFragment.show(requireActivity().supportFragmentManager, "timePicker")
    }

    override fun onTimeSet(view: TimePicker, hourOfDay: Int, minute: Int) {
        clickedAlarm?.let { alarm ->
            ram.changeTime(alarm.id, hourOfDay, minute)
            view.invalidate()
        }
    }
}

@Composable
private fun AlarmsScreen(
    alarms: List<DataRadioStationAlarm>,
    timerSeconds: Long,
    onOpenSleepTimer: () -> Unit,
    onClearSleepTimer: () -> Unit,
    onAlarmClick: (DataRadioStationAlarm) -> Unit,
    onToggleEnabled: (DataRadioStationAlarm, Boolean) -> Unit,
    onToggleRepeating: (DataRadioStationAlarm) -> Unit,
    onToggleWeekday: (DataRadioStationAlarm, Int) -> Unit,
    onDeleteAlarm: (DataRadioStationAlarm) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "sleep_timer_card") {
                SleepTimerQuickCard(
                    timerSeconds = timerSeconds,
                    onSetClick = onOpenSleepTimer,
                    onClearClick = onClearSleepTimer
                )
            }
            if (alarms.isEmpty()) {
                item(key = "empty_alarms") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.nav_item_alarm),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                items(
                    items = alarms,
                    key = { it.id }
                ) { alarm ->
                    AlarmCard(
                        alarm = alarm,
                        onClick = { onAlarmClick(alarm) },
                        onToggleEnabled = { onToggleEnabled(alarm, it) },
                        onToggleRepeating = { onToggleRepeating(alarm) },
                        onToggleWeekday = { day -> onToggleWeekday(alarm, day) },
                        onDelete = { onDeleteAlarm(alarm) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SleepTimerQuickCard(
    timerSeconds: Long,
    onSetClick: () -> Unit,
    onClearClick: () -> Unit
) {
    val mins = timerSeconds / 60L
    val secs = timerSeconds % 60L
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSetClick),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_query_builder_black_24dp),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.nav_item_add_sleep),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (timerSeconds > 0L) {
                        String.format(Locale.US, "%02d:%02d remaining", mins, secs)
                    } else {
                        "Tap to stop playback automatically"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (timerSeconds > 0L) {
                TextButton(onClick = onClearClick) {
                    Text(stringResource(R.string.sleep_timer_clear))
                }
            }
            FilledTonalButton(onClick = onSetClick) {
                Text(if (timerSeconds > 0L) "Edit" else "Set")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlarmCard(
    alarm: DataRadioStationAlarm,
    onClick: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleRepeating: () -> Unit,
    onToggleWeekday: (Int) -> Unit,
    onDelete: () -> Unit
) {
    val timeText = String.format(Locale.US, "%02d:%02d", alarm.hour, alarm.minute)
    val weekdays = stringArrayResource(R.array.weekdays)

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = alarm.station?.Name ?: "",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = alarm.enabled,
                        onCheckedChange = onToggleEnabled
                    )
                    IconButton(onClick = onDelete) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete_black_24dp),
                            contentDescription = stringResource(R.string.image_button_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(8.dp))

            FilterChip(
                selected = alarm.repeating,
                onClick = onToggleRepeating,
                label = {
                    Text(
                        text = stringResource(
                            if (alarm.repeating) R.string.image_button_dont_repeat else R.string.image_button_repeat
                        )
                    )
                }
            )

            if (alarm.repeating) {
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    weekdays.forEachIndexed { dayIndex, dayLabel ->
                        val selected = alarm.weekDays?.contains(dayIndex) == true
                        FilterChip(
                            selected = selected,
                            onClick = { onToggleWeekday(dayIndex) },
                            label = { Text(text = dayLabel) }
                        )
                    }
                }
            }
        }
    }
}
