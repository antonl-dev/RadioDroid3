package io.github.antonldev.radiodroid3.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.AlarmClock
import android.widget.Toast
import androidx.preference.PreferenceManager
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import io.github.antonldev.radiodroid3.ActivityMain
import io.github.antonldev.radiodroid3.BuildConfig
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.station.DataRadioStation
import java.util.Calendar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class RadioAlarmManager(private val context: Context) {
    private val list = ArrayList<DataRadioStationAlarm>()
    private val pendingIntentFlag =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0

    private val _alarmsFlow = MutableStateFlow<List<DataRadioStationAlarm>>(emptyList())
    val alarmsFlow: StateFlow<List<DataRadioStationAlarm>> = _alarmsFlow.asStateFlow()

    init {
        load()
    }

    fun add(station: DataRadioStation, hour: Int, minute: Int) {
        if (BuildConfig.DEBUG) {
            Log.d("ALARM", "added station:${station.name}")
        }
        val alarm = DataRadioStationAlarm().apply {
            this.station = station
            this.hour = hour
            this.minute = minute
            this.weekDays = ArrayList()
            this.id = getFreeId()
        }
        list.add(alarm)

        save()
        setEnabled(alarm.id, true)
    }

    fun getList(): Array<DataRadioStationAlarm> {
        return list.toTypedArray()
    }

    internal fun getFreeId(): Int {
        var i = 0
        while (!checkIdFree(i)) {
            i++
        }
        if (BuildConfig.DEBUG) {
            Log.d("ALARM", "new free id:$i")
        }
        return i
    }

    internal fun checkIdFree(id: Int): Boolean {
        for (alarm in list) {
            if (alarm.id == id) {
                return false
            }
        }
        return true
    }

    internal fun save() {
        val sharedPref = PreferenceManager.getDefaultSharedPreferences(context)
        val editor = sharedPref.edit()

        var items = ""

        for (alarm in list) {
            val station = alarm.station ?: continue
            if (BuildConfig.DEBUG) {
                Log.d("ALARM", "save item:${alarm.id}/${station.name}")
            }
            editor.putString("alarm.${alarm.id}.station", station.toJson().toString())
            editor.putInt("alarm.${alarm.id}.timeHour", alarm.hour)
            editor.putInt("alarm.${alarm.id}.timeMinutes", alarm.minute)
            editor.putBoolean("alarm.${alarm.id}.enabled", alarm.enabled)
            editor.putBoolean("alarm.${alarm.id}.repeating", alarm.repeating)

            val gson = Gson()
            val weekdaysString = gson.toJson(alarm.weekDays)
            editor.putString("alarm.${alarm.id}.weekDays", weekdaysString)

            items = if (items.isEmpty()) {
                "${alarm.id}"
            } else {
                "$items,${alarm.id}"
            }
        }

        editor.putString("alarm.ids", items)
        editor.apply()

        _alarmsFlow.value = list.toList()
    }

    fun load() {
        list.clear()
        if (BuildConfig.DEBUG) {
            Log.d("ALARM", "load()")
        }

        val sharedPref = PreferenceManager.getDefaultSharedPreferences(context)
        val ids = sharedPref.getString("alarm.ids", "") ?: ""
        if (ids.isEmpty()) {
            Log.w("ALARM", "empty load() string")
            _alarmsFlow.value = list.toList()
            return
        }

        val idsArr = ids.split(",")
        if (BuildConfig.DEBUG) {
            Log.d("ALARM", "load() - ${idsArr.size}")
        }
        val gson = Gson()
        for (id in idsArr) {
            val alarm = parseAlarm(sharedPref, gson, id) ?: continue
            list.add(alarm)
        }
        _alarmsFlow.value = list.toList()
    }

    private fun parseAlarm(
        sharedPref: android.content.SharedPreferences,
        gson: Gson,
        id: String
    ): DataRadioStationAlarm? {
        val alarmId = try {
            id.toInt()
        } catch (e: NumberFormatException) {
            Log.e("ALARM", "could not decode:$id", e)
            null
        }
        val station = if (alarmId != null) {
            DataRadioStation.decodeJsonSingle(sharedPref.getString("alarm.$id.station", null))
        } else {
            null
        }
        return if (alarmId != null && station != null) {
            val weekDaysString = sharedPref.getString("alarm.$id.weekDays", "[]")
            DataRadioStationAlarm().apply {
                this.id = alarmId
                this.station = station
                weekDays = gson.fromJson(weekDaysString, object : TypeToken<List<Int>>() {}.type)
                hour = sharedPref.getInt("alarm.$id.timeHour", 0)
                minute = sharedPref.getInt("alarm.$id.timeMinutes", 0)
                enabled = sharedPref.getBoolean("alarm.$id.enabled", false)
                repeating = sharedPref.getBoolean("alarm.$id.repeating", false)
            }
        } else {
            null
        }
    }

    fun setEnabled(alarmId: Int, enabled: Boolean) {
        val current = getById(alarmId)
        if (current == null || enabled == current.enabled) return
        val updated = updateAlarm(alarmId) { it.enabled = enabled } ?: return
        if (enabled) {
            start(alarmId)
            showAlarmSetToast(updated)
        } else {
            stop(alarmId)
        }
    }

    private fun updateAlarm(
        alarmId: Int,
        transform: (DataRadioStationAlarm) -> Unit
    ): DataRadioStationAlarm? {
        val idx = list.indexOfFirst { it.id == alarmId }
        if (idx < 0) return null
        val updated = list[idx].copy().apply(transform)
        list[idx] = updated
        save()
        return updated
    }

    internal fun getById(id: Int): DataRadioStationAlarm? {
        return list.firstOrNull { it.id == id }
    }

    internal fun start(alarmId: Int) {
        val alarm = getById(alarmId) ?: return
        stop(alarmId)

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("id", alarmId)
        }
        val alarmIntent = PendingIntent.getBroadcast(
            context,
            alarmId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or pendingIntentFlag
        )
        val alarmMgr = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val calendar = Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis()
            set(Calendar.HOUR_OF_DAY, alarm.hour)
            set(Calendar.MINUTE, alarm.minute)
            set(Calendar.SECOND, 0)
        }

        // if new calendar is in the past, move it 1 day ahead
        // add 1 min, to ignore already fired events
        if (calendar.timeInMillis < System.currentTimeMillis() + MIN_ALARM_LEAD_MS) {
            if (BuildConfig.DEBUG) {
                Log.d("ALARM", "moved ahead one day")
            }
            calendar.timeInMillis += ONE_DAY_IN_MILLIS
        }

        if (alarm.repeating) {
            val weekDays = alarm.weekDays
            if (weekDays != null) {
                var currentDayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
                weekDays.sort()
                var limiter = MAX_WEEKDAY_SEARCH_ITERATIONS
                while (!weekDays.contains(currentDayOfWeek - 1) && limiter > 0) {
                    calendar.timeInMillis += ONE_DAY_IN_MILLIS
                    currentDayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
                    limiter--
                }
            }
        }

        Log.d(
            "ALARM",
            "started:$alarmId ${calendar.get(Calendar.DAY_OF_WEEK)} " +
                "${calendar.get(Calendar.DAY_OF_MONTH)}.${calendar.get(Calendar.MONTH)} " +
                "${calendar.get(Calendar.HOUR_OF_DAY)}:${calendar.get(Calendar.MINUTE)}"
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            if (BuildConfig.DEBUG) {
                Log.d("ALARM", "START setAlarmClock")
            }
            alarmMgr.setAlarmClock(
                AlarmManager.AlarmClockInfo(calendar.timeInMillis, showAlarmsIntent()),
                alarmIntent
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            if (BuildConfig.DEBUG) {
                Log.d("ALARM", "START setExact")
            }
            alarmMgr.setExact(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, alarmIntent)
        } else {
            if (BuildConfig.DEBUG) {
                Log.d("ALARM", "START set")
            }
            alarmMgr.set(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, alarmIntent)
        }
    }

    /**
     * What the system opens when the user taps the next alarm (lock screen, quick settings):
     * the Alarm tab. It must not be the alarm's own broadcast, which would set the alarm off.
     */
    private fun showAlarmsIntent(): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST_CODE_SHOW_ALARMS,
        Intent(context, ActivityMain::class.java)
            .setAction(AlarmClock.ACTION_SHOW_ALARMS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or pendingIntentFlag
    )

    /** Rings alarm [alarmId] again in [minutes], once, without changing its regular schedule. */
    fun snooze(alarmId: Int, minutes: Int): Long {
        val triggerAtMs = AlarmSnooze.triggerAtMs(System.currentTimeMillis(), minutes)
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("id", alarmId)
        }
        val snoozeIntent = PendingIntent.getBroadcast(
            context,
            AlarmSnooze.requestCode(alarmId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or pendingIntentFlag
        )
        val alarmMgr = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmMgr.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMs, showAlarmsIntent()), snoozeIntent)
        Log.d("ALARM", "snoozed:$alarmId for $minutes min")
        return triggerAtMs
    }

    internal fun stop(alarmId: Int) {
        val alarm = getById(alarmId)
        if (alarm != null) {
            if (BuildConfig.DEBUG) {
                Log.d("ALARM", "stopped:$alarmId")
            }
            val intent = Intent(context, AlarmReceiver::class.java)
            val alarmIntent = PendingIntent.getBroadcast(context, alarmId, intent, pendingIntentFlag)
            val alarmMgr = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmMgr.cancel(alarmIntent)
        }
    }

    fun changeTime(alarmId: Int, hourOfDay: Int, minute: Int) {
        val updated = updateAlarm(alarmId) {
            it.hour = hourOfDay
            it.minute = minute
        } ?: return
        if (updated.enabled) {
            stop(alarmId)
            start(alarmId)
            showAlarmSetToast(updated)
        }
    }

    private fun showAlarmSetToast(alarm: DataRadioStationAlarm) {
        Toast.makeText(
            context,
            context.getString(R.string.notify_alarm_set, alarm.hour, alarm.minute),
            Toast.LENGTH_SHORT
        ).show()
    }

    fun changeWeekDays(alarmId: Int, weekday: Int) {
        updateAlarm(alarmId) { alarm ->
            val weekDays = alarm.weekDays ?: ArrayList<Int>().also { alarm.weekDays = it }
            val position = weekDays.indexOf(weekday)
            if (position == -1) {
                weekDays.add(weekday)
            } else {
                weekDays.removeAt(position)
            }
        } ?: return
        start(alarmId)
    }

    fun remove(id: Int) {
        val alarm = getById(id)
        if (alarm != null) {
            stop(id)
            list.remove(alarm)
            save()
            Toast.makeText(context, R.string.notify_alarm_deleted, Toast.LENGTH_SHORT).show()
        }
    }

    fun getStation(stationId: Int): DataRadioStation? {
        return getById(stationId)?.station
    }

    fun resetAllAlarms() {
        for (alarm in list) {
            if (alarm.enabled) {
                if (BuildConfig.DEBUG) {
                    Log.d("ALARM", "started alarm with id:${alarm.id}")
                }
                start(alarm.id)
            }
        }
    }

    fun toggleRepeating(id: Int) {
        updateAlarm(id) { it.repeating = !it.repeating } ?: return
        start(id)
    }

    companion object {
        private const val REQUEST_CODE_SHOW_ALARMS = 99_999
        private const val ONE_DAY_IN_MILLIS = 24 * 60 * 60 * 1000
        private const val MIN_ALARM_LEAD_MS = 60
        private const val MAX_WEEKDAY_SEARCH_ITERATIONS = 6
    }
}
