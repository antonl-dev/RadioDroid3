package io.github.antonldev.radiodroid3.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.RemoteException
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.preference.PreferenceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.antonldev.radiodroid3.BuildConfig
import io.github.antonldev.radiodroid3.IPlayerService
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.service.ConnectivityChecker
import io.github.antonldev.radiodroid3.service.PlayerService
import io.github.antonldev.radiodroid3.station.DataRadioStation

class AlarmReceiver : BroadcastReceiver() {
    internal var url: String? = null
    internal var alarmId: Int = 0
    internal var station: DataRadioStation? = null
    internal var powerManager: PowerManager? = null
    internal var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    internal var itsPlayerService: IPlayerService? = null
    internal var timeout: Int = DEFAULT_TIMEOUT_MINUTES

    private val svcConn = object : ServiceConnection {
        override fun onServiceConnected(className: ComponentName, binder: IBinder) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Service came online")
            }
            itsPlayerService = IPlayerService.Stub.asInterface(binder)
            try {
                station?.let { st ->
                    st.playableUrl = url
                    itsPlayerService?.SetStation(st)
                    itsPlayerService?.Play(true)
                    itsPlayerService?.addTimer(timeout * SECONDS_PER_MINUTE)
                }
            } catch (e: RemoteException) {
                Log.e(TAG, "play error:$e")
            }

            releaseLocks()
        }

        override fun onServiceDisconnected(className: ComponentName) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Service offline")
            }
            itsPlayerService = null
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "received broadcast")
        }
        acquireLocks(context)

        Toast.makeText(
            context,
            context.resources.getText(R.string.alert_alarm_working),
            Toast.LENGTH_SHORT
        ).show()

        alarmId = intent.getIntExtra("id", -1)
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "alarm id:$alarmId")
        }

        val radioDroidApp = context.applicationContext as RadioDroidApp
        val ram = radioDroidApp.alarmManager
        val foundStation = ram.getStation(alarmId)
        station = foundStation
        ram.resetAllAlarms()

        if (foundStation != null && alarmId >= 0) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "radio id:$alarmId")
            }

            val sharedPref = PreferenceManager.getDefaultSharedPreferences(radioDroidApp)
            val warnOnMetered = sharedPref.getBoolean("warn_no_wifi", false)
            val isMetered = ConnectivityChecker.getCurrentConnectionType(radioDroidApp) ==
                ConnectivityChecker.ConnectionType.METERED
            if (warnOnMetered && isMetered) {
                playSystemAlarm(context)
            } else {
                play(context, foundStation.stationUuid)
            }
        } else {
            Toast.makeText(
                context,
                context.resources.getText(R.string.alert_alarm_not_working),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun acquireLocks(context: Context) {
        powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        if (wakeLock == null) {
            wakeLock = powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AlarmReceiver:")
        }
        if (wakeLock?.isHeld == false) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "acquire wakelock")
            }
            wakeLock?.acquire(WAKE_LOCK_TIMEOUT_MS)
        }
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wm != null) {
            if (wifiLock == null) {
                val lockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm.createWifiLock(lockMode, "AlarmReceiver")
            }
            if (wifiLock?.isHeld == false) {
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "acquire wifilock")
                }
                wifiLock?.acquire()
            }
        } else {
            Log.e(TAG, "could not acquire wifi lock")
        }
    }

    private fun releaseLocks() {
        wakeLock?.let {
            if (it.isHeld) {
                it.release()
            }
            wakeLock = null
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "release wakelock")
            }
        }
        wifiLock?.let {
            if (it.isHeld) {
                it.release()
            }
            wifiLock = null
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "release wifilock")
            }
        }
    }

    private fun play(context: Context, stationId: String) {
        val radioDroidApp = context.applicationContext as RadioDroidApp
        val httpClient = radioDroidApp.httpClient
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val isCustom = station?.isCustomStation() == true
                    var link: String? = if (isCustom) {
                        station?.streamUrl?.takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                    if (link == null && !isCustom) {
                        repeat(CONNECTION_WAIT_ATTEMPTS) {
                            link = Utils.getRealStationLink(httpClient, context, stationId)
                            if (link != null) {
                                return@repeat
                            }
                            delay(CONNECTION_POLL_DELAY_MS)
                        }
                    }
                    link
                }

                if (result != null) {
                    url = result

                    val sharedPref = PreferenceManager.getDefaultSharedPreferences(context)
                    val playExternal = sharedPref.getBoolean("alarm_external", false)
                    val packageName = sharedPref.getString("shareapp_package", null)
                    val activityName = sharedPref.getString("shareapp_activity", null)
                    timeout = sharedPref.getString("alarm_timeout", DEFAULT_TIMEOUT_MINUTES.toString())
                        ?.toIntOrNull() ?: DEFAULT_TIMEOUT_MINUTES

                    try {
                        if (playExternal && packageName != null && activityName != null) {
                            val share = Intent(Intent.ACTION_VIEW).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                setClassName(packageName, activityName)
                                setDataAndType(Uri.parse(url), "audio/*")
                            }
                            context.startActivity(share)
                            releaseLocks()
                        } else {
                            val anIntent = Intent(context, PlayerService::class.java)
                            context.applicationContext.bindService(anIntent, svcConn, Context.BIND_AUTO_CREATE)
                            context.applicationContext.startService(anIntent)
                        }
                    } catch (e: SecurityException) {
                        Log.e(TAG, "Error starting alarm intent $e")
                        playSystemAlarm(context)
                        releaseLocks()
                    } catch (e: IllegalStateException) {
                        Log.e(TAG, "Error starting alarm intent $e")
                        playSystemAlarm(context)
                        releaseLocks()
                    }
                } else {
                    Log.e(TAG, "Could not connect to radio station")
                    Toast.makeText(
                        context,
                        context.resources.getText(R.string.error_station_load),
                        Toast.LENGTH_SHORT
                    ).show()
                    playSystemAlarm(context)
                    releaseLocks()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun playSystemAlarm(context: Context) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Starting system alarm")
        }

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name: CharSequence = context.getString(R.string.alarm_backup)
            val description = context.getString(R.string.alarm_back_desc)
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(BACKUP_NOTIFICATION_NAME, name, importance).apply {
                this.description = description
                val audioAttributes = AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .build()
                setSound(soundUri, audioAttributes)
            }

            val notificationManager = context.getSystemService(NotificationManager::class.java)
            notificationManager?.createNotificationChannel(channel)
        }

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val builder = NotificationCompat.Builder(context, BACKUP_NOTIFICATION_NAME)
            .setSmallIcon(R.drawable.ic_access_alarms_black_24dp)
            .setContentTitle(context.getString(R.string.action_alarm))
            .setContentText(context.getString(R.string.alarm_fallback_info))
            .setDefaults(Notification.DEFAULT_SOUND)
            .setSound(soundUri)
            .setAutoCancel(true)

        notificationManager.notify(BACKUP_NOTIFICATION_ID, builder.build())
    }

    companion object {
        private const val TAG = "RECV"
        private const val DEFAULT_TIMEOUT_MINUTES = 10
        private const val SECONDS_PER_MINUTE = 60
        private const val MS_PER_SECOND = 1000L
        private const val WAKE_LOCK_TIMEOUT_MS = DEFAULT_TIMEOUT_MINUTES * SECONDS_PER_MINUTE * MS_PER_SECOND
        private const val CONNECTION_WAIT_ATTEMPTS = 20
        private const val CONNECTION_POLL_DELAY_MS = 500L
        @JvmField var BACKUP_NOTIFICATION_ID = 2
        @JvmField var BACKUP_NOTIFICATION_NAME = "backup-alarm"
    }
}
