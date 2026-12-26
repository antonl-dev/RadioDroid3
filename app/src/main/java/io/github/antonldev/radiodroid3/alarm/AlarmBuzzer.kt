package io.github.antonldev.radiodroid3.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.ActivityMain
import io.github.antonldev.radiodroid3.R
import java.util.concurrent.TimeUnit

/**
 * Local alarm sound used when the radio station of an alarm cannot be heard
 * (no stream address, network failure, player error, stream stuck buffering...).
 *
 * It is an alarm-category notification whose sound repeats until the user stops it,
 * opens it or the alarm duration is over. It needs no network and plays on the alarm volume.
 */
object AlarmBuzzer {
    private const val TAG = "AlarmBuzzer"
    private const val CHANNEL_ID = "alarm-buzzer"
    private const val LEGACY_CHANNEL_ID = "backup-alarm"
    private const val NOTIFICATION_ID = 2
    private const val REQUEST_STOP = 1003
    private const val REQUEST_OPEN = 1004
    internal const val ACTION_STOP = "io.github.antonldev.radiodroid3.alarm.STOP_BUZZER"

    fun ring(context: Context) {
        Log.i(TAG, "Radio alarm could not be heard, ringing fallback alarm sound")
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val sound = alarmSound(appContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ensureChannel(appContext, manager, sound)
        }
        val prefs = PreferenceManager.getDefaultSharedPreferences(appContext)
        val timeoutMs = TimeUnit.MINUTES.toMillis(AlarmSettings.timeoutMinutes(prefs).toLong())

        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_access_alarms_black_24dp)
            .setContentTitle(appContext.getString(R.string.action_alarm))
            .setContentText(appContext.getString(R.string.alarm_fallback_info))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setTimeoutAfter(timeoutMs)
            .setContentIntent(openAppIntent(appContext))
            .setDeleteIntent(stopIntent(appContext))
            .addAction(0, appContext.getString(R.string.action_stop), stopIntent(appContext))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && sound != null) {
            @Suppress("DEPRECATION")
            builder.setSound(sound, AudioManager.STREAM_ALARM)
        }
        val notification = builder.build().apply {
            // Repeat the sound until the notification is stopped, opened or times out.
            flags = flags or Notification.FLAG_INSISTENT
        }
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            Log.e(TAG, "Cannot post the fallback alarm (notifications not allowed): $e")
        }
    }

    fun silence(context: Context) {
        val manager = context.applicationContext
            .getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.cancel(NOTIFICATION_ID)
    }

    /** The user's alarm sound, or their ringtone or notification sound when no alarm sound is set. */
    private fun alarmSound(context: Context): Uri? =
        listOf(RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_NOTIFICATION)
            .firstNotNullOfOrNull { RingtoneManager.getActualDefaultRingtoneUri(context, it) }

    private fun ensureChannel(context: Context, manager: NotificationManager, sound: Uri?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        // The old channel played its sound once and cannot be changed in place.
        manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.alarm_backup),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.alarm_back_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            val attributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_ALARM)
                .build()
            setSound(sound ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), attributes)
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    private fun immutableFlag(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0

    private fun stopIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_STOP,
        Intent(context, StopReceiver::class.java).setAction(ACTION_STOP),
        PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag()
    )

    private fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST_OPEN,
        Intent(context, ActivityMain::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag()
    )

    /** Handles the notification's Stop action. */
    class StopReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == ACTION_STOP) silence(context)
        }
    }
}
