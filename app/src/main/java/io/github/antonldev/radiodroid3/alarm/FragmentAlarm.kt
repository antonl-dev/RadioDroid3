package io.github.antonldev.radiodroid3.alarm

import android.app.TimePickerDialog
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import kotlinx.coroutines.flow.MutableStateFlow
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import java.util.Locale
import java.util.Observer

class FragmentAlarm : Fragment(), TimePickerDialog.OnTimeSetListener {
    lateinit var ram: RadioAlarmManager
        private set

    private val alarmsState = MutableStateFlow<List<DataRadioStationAlarm>>(emptyList())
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
                    AlarmsScreen(
                        alarms = alarms,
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
        @Suppress("DEPRECATION")
        alarmsObserver?.let { ram.savedAlarmsObservable.addObserver(it) }
    }

    override fun onPause() {
        super.onPause()

        @Suppress("DEPRECATION")
        alarmsObserver?.let { ram.savedAlarmsObservable.deleteObserver(it) }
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
        if (alarms.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = stringResource(R.string.nav_item_alarm),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
    val timeText = String.format(Locale.getDefault(), "%02d:%02d", alarm.hour, alarm.minute)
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
