package io.github.antonldev.radiodroid3.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.format.DateFormat
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * The "alarm is ringing" state shared by the lock-screen alarm screen and its notification.
 * While a radio alarm sounds (the station, or the fallback sound), the user can stop it or
 * snooze it from either place.
 */
object AlarmRinging {
    private const val TAG = "AlarmRinging"
    private const val CHANNEL_ID = "alarm-ringing"
    private const val NOTIFICATION_ID = 3
    private const val REQUEST_SCREEN = 1005
    private const val REQUEST_STOP = 1006
    private const val REQUEST_SNOOZE = 1007
    internal const val EXTRA_ALARM_ID = "alarm_id"
    internal const val EXTRA_STATION_NAME = "station_name"
    private const val ACTION_STOP = "io.github.antonldev.radiodroid3.alarm.STOP_ALARM"
    private const val ACTION_SNOOZE = "io.github.antonldev.radiodroid3.alarm.SNOOZE_ALARM"

    data class Ringing(val alarmId: Int, val stationName: String)

    private val _ringing = MutableStateFlow<Ringing?>(null)

    /** The alarm currently ringing, or null. The alarm screen closes when it becomes null. */
    val ringing: StateFlow<Ringing?> = _ringing.asStateFlow()

    /** Shows the alarm screen (full screen on the lock screen) and its notification. */
    fun start(context: Context, alarmId: Int, stationName: String) {
        val appContext = context.applicationContext
        _ringing.value = Ringing(alarmId, stationName)
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(appContext, manager)
        val prefs = PreferenceManager.getDefaultSharedPreferences(appContext)
        val timeoutMs = TimeUnit.MINUTES.toMillis(AlarmSettings.timeoutMinutes(prefs).toLong())
        val screen = screenIntent(appContext, alarmId, stationName)
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_access_alarms_black_24dp)
            .setContentTitle(appContext.getString(R.string.action_alarm))
            .setContentText(stationName)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            // The channel has no sound. Not setSilent(): it makes the notification a non-alerting
            // group member, and the system then refuses to open the full-screen alarm.
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(timeoutMs)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            .addAction(0, appContext.getString(R.string.alarm_snooze), actionIntent(appContext, ACTION_SNOOZE))
            .addAction(0, appContext.getString(R.string.action_stop), actionIntent(appContext, ACTION_STOP))
            .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            Log.e(TAG, "Cannot post the alarm notification: $e")
        }
    }

    /** Stops the station and the fallback sound, and closes the alarm screen. */
    fun stop(context: Context) {
        Log.i(TAG, "Alarm stopped by the user")
        silence(context)
        PlayerServiceUtil.stop()
    }

    /** Stops for now and rings the same alarm again after the snooze duration. */
    fun snooze(context: Context) {
        val current = _ringing.value
        stop(context)
        if (current == null) return
        val appContext = context.applicationContext
        val prefs = PreferenceManager.getDefaultSharedPreferences(appContext)
        val minutes = AlarmSettings.snoozeMinutes(prefs)
        val alarmManager = (appContext as RadioDroidApp).alarmManager
        val triggerAtMs = alarmManager.snooze(current.alarmId, minutes)
        val time = DateFormat.getTimeFormat(appContext).format(Date(triggerAtMs))
        Toast.makeText(appContext, appContext.getString(R.string.alarm_snoozed_until, time), Toast.LENGTH_SHORT)
            .show()
    }

    /** Closes the alarm screen and its notification, and the fallback sound, without touching playback. */
    fun dismiss(context: Context) {
        if (_ringing.value == null) return
        silence(context)
    }

    private fun silence(context: Context) {
        _ringing.value = null
        AlarmBuzzer.silence(context)
        val manager = context.applicationContext
            .getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.cancel(NOTIFICATION_ID)
    }

    private fun ensureChannel(context: Context, manager: NotificationManager) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.alarm_ringing_channel),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.alarm_ringing_channel_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            // The station or the fallback sound makes the noise; this notification stays silent.
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun immutableFlag(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0

    private fun screenIntent(context: Context, alarmId: Int, stationName: String): PendingIntent =
        PendingIntent.getActivity(
            context,
            REQUEST_SCREEN,
            Intent(context, AlarmRingingActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
                .putExtra(EXTRA_ALARM_ID, alarmId)
                .putExtra(EXTRA_STATION_NAME, stationName),
            PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag()
        )

    private fun actionIntent(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        if (action == ACTION_STOP) REQUEST_STOP else REQUEST_SNOOZE,
        Intent(context, ActionReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag()
    )

    /** Handles the notification's Stop and Snooze actions. */
    class ActionReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                ACTION_STOP -> stop(context)
                ACTION_SNOOZE -> snooze(context)
            }
        }
    }
}
