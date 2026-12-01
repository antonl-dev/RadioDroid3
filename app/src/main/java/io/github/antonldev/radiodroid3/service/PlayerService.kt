package io.github.antonldev.radiodroid3.service

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothHeadset
import android.content.Context
import android.content.Intent
import android.content.Intent.ACTION_MEDIA_BUTTON
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.media.audiofx.AudioEffect
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcelable
import android.os.PowerManager
import android.os.RemoteException
import android.os.SystemClock
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.KeyEvent
import android.widget.Toast
import androidx.core.app.JobIntentService
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.IntentCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.media.app.NotificationCompat.MediaStyle
import androidx.media.session.MediaButtonReceiver
import androidx.media3.common.util.UnstableApi
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.ActivityMain
import io.github.antonldev.radiodroid3.BuildConfig
import io.github.antonldev.radiodroid3.IPlayerService
import io.github.antonldev.radiodroid3.R
import io.github.antonldev.radiodroid3.RadioDroidApp
import io.github.antonldev.radiodroid3.Utils
import io.github.antonldev.radiodroid3.history.TrackHistoryEntry
import io.github.antonldev.radiodroid3.history.TrackHistoryRepository
import io.github.antonldev.radiodroid3.players.EqualizerManager
import io.github.antonldev.radiodroid3.players.PlayState
import io.github.antonldev.radiodroid3.widget.RadioWidgetProvider
import io.github.antonldev.radiodroid3.players.RadioPlayer
import io.github.antonldev.radiodroid3.players.selector.PlayerType
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.station.live.ShoutcastInfo
import io.github.antonldev.radiodroid3.station.live.StreamLiveInfo
import io.github.antonldev.radiodroid3.utils.ImageLoader
import java.util.Calendar
import java.util.Date

@UnstableApi
@Suppress("DEPRECATION")
class PlayerService : JobIntentService(), RadioPlayer.PlayerListener {

    private lateinit var sharedPref: SharedPreferences
    private lateinit var trackHistoryRepository: TrackHistoryRepository
    private lateinit var itsContext: Context
    private lateinit var handler: Handler

    private var currentStation: DataRadioStation? = null
    private var radioIcon: BitmapDrawable? = null
    private var radioPlayer: RadioPlayer? = null

    private lateinit var audioManager: AudioManager
    private var mediaSession: MediaSessionCompat? = null
    private lateinit var powerManager: PowerManager
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private val becomingNoisyReceiver = BecomingNoisyReceiver()
    private val headsetConnectionReceiver = HeadsetConnectionReceiver()
    private val connectivityChecker = ConnectivityChecker()

    private var pauseReason = PauseReason.NONE
    private var lastErrorFromPlayer = -1
    private var lastMeteredConnectionWarningTime: Long = 0

    private var toneGenerator: ToneGenerator? = null
    private var toneGeneratorStopRunnable: Runnable? = null

    @Volatile
    private var timerEndElapsedRealtimeMs: Long = 0L
    @Volatile
    private var seconds: Long = 0L

    private val sleepTimerTickRunnable = object : Runnable {
        override fun run() {
            val endMs = timerEndElapsedRealtimeMs
            if (endMs <= 0L) return
            val remaining = SleepTimerMath.computeRemainingSeconds(endMs, SystemClock.elapsedRealtime())
            seconds = remaining
            if (BuildConfig.DEBUG) Log.d(TAG, "$seconds")
            sendBroadCast(PLAYER_SERVICE_TIMER_UPDATE)
            if (remaining <= 0L) {
                stop()
            } else {
                handler.postDelayed(this, 1000L)
            }
        }
    }

    private var liveInfo = StreamLiveInfo(null)
    private var streamInfo: ShoutcastInfo? = null
    private var isHls = false
    private var lastPlayStartTime: Long = 0
    private var notificationIsActive = false

    private val pendingIntentFlag: Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0

    private var mediaSessionCallback: MediaSessionCompat.Callback? = null

    internal fun sendBroadCast(action: String) {
        val local = Intent().apply { this.action = action }
        LocalBroadcastManager.getInstance(itsContext).sendBroadcast(local)
    }

    private val itsBinder = object : IPlayerService.Stub() {
        override fun SetStation(station: DataRadioStation?) {
            this@PlayerService.setStation(station)
        }

        @Throws(RemoteException::class)
        override fun SkipToNext() {
            this@PlayerService.next()
        }

        @Throws(RemoteException::class)
        override fun SkipToPrevious() {
            this@PlayerService.previous()
        }

        @Throws(RemoteException::class)
        override fun SeekBackward(ms: Long) {
            radioPlayer?.let {
                it.seekBackward(ms)
                refreshRewindControlsSoon()
            }
        }

        @Throws(RemoteException::class)
        override fun canSeekBackward(): Boolean = radioPlayer?.canSeekBackward() == true

        @Throws(RemoteException::class)
        override fun SeekToLive() {
            radioPlayer?.let {
                it.seekToLive()
                refreshRewindControlsSoon()
            }
        }

        @Throws(RemoteException::class)
        override fun isBehindLive(): Boolean = radioPlayer?.isBehindLive() == true

        @Throws(RemoteException::class)
        override fun Play(isAlarm: Boolean) {
            this@PlayerService.playCurrentStation(isAlarm)
        }

        @Throws(RemoteException::class)
        override fun Pause(pauseReason: PauseReason) {
            this@PlayerService.pause(pauseReason)
        }

        @Throws(RemoteException::class)
        override fun Resume() {
            this@PlayerService.resume()
        }

        @Throws(RemoteException::class)
        override fun Stop() {
            this@PlayerService.stop()
        }

        @Throws(RemoteException::class)
        override fun addTimer(secondsAdd: Int) {
            this@PlayerService.addTimer(secondsAdd)
        }

        @Throws(RemoteException::class)
        override fun clearTimer() {
            this@PlayerService.clearTimer()
        }

        @Throws(RemoteException::class)
        override fun getTimerSeconds(): Long = this@PlayerService.getTimerSeconds()

        @Throws(RemoteException::class)
        override fun getCurrentStationID(): String? = this@PlayerService.currentStation?.StationUuid

        @Throws(RemoteException::class)
        override fun getCurrentStation(): DataRadioStation? = this@PlayerService.currentStation

        @Throws(RemoteException::class)
        override fun getMetadataLive(): StreamLiveInfo = this@PlayerService.liveInfo

        @Throws(RemoteException::class)
        override fun getShoutcastInfo(): ShoutcastInfo? = streamInfo

        @Throws(RemoteException::class)
        override fun getMediaSessionToken(): MediaSessionCompat.Token? =
            mediaSession?.sessionToken

        @Throws(RemoteException::class)
        override fun getIsHls(): Boolean = isHls

        @Throws(RemoteException::class)
        override fun isPlaying(): Boolean = radioPlayer?.isPlaying() == true

        @Throws(RemoteException::class)
        override fun getPlayerState(): PlayState = radioPlayer?.getPlayState() ?: PlayState.Idle

        @Throws(RemoteException::class)
        override fun startRecording() {
            radioPlayer?.let { player ->
                val radioDroidApp = application as RadioDroidApp
                radioDroidApp.recordingsManager.record(this@PlayerService, player)
                sendBroadCast(PLAYER_SERVICE_META_UPDATE)
            }
        }

        @Throws(RemoteException::class)
        override fun stopRecording() {
            radioPlayer?.let { player ->
                val radioDroidApp = application as RadioDroidApp
                radioDroidApp.recordingsManager.stopRecording(player)
                sendBroadCast(PLAYER_SERVICE_META_UPDATE)
            }
        }

        @Throws(RemoteException::class)
        override fun isRecording(): Boolean = radioPlayer?.isRecording() == true

        @Throws(RemoteException::class)
        override fun getCurrentRecordFileName(): String? {
            val player = radioPlayer ?: return null
            val radioDroidApp = application as RadioDroidApp
            return radioDroidApp.recordingsManager.getRecordingInfo(player)?.fileName
        }

        @Throws(RemoteException::class)
        override fun getTransferredBytes(): Long =
            radioPlayer?.getCurrentPlaybackTransferredBytes() ?: 0

        @Throws(RemoteException::class)
        override fun getBufferedSeconds(): Long = radioPlayer?.getBufferedSeconds() ?: 0

        @Throws(RemoteException::class)
        override fun getLastPlayStartTime(): Long = this@PlayerService.lastPlayStartTime

        @Throws(RemoteException::class)
        override fun getPauseReason(): PauseReason = this@PlayerService.pauseReason

        @Throws(RemoteException::class)
        override fun enableMPD(hostname: String?, port: Int) {
        }

        @Throws(RemoteException::class)
        override fun disableMPD() {
        }

        @Throws(RemoteException::class)
        override fun warnAboutMeteredConnection(playerType: PlayerType) {
            this@PlayerService.warnAboutMeteredConnection(playerType)
        }

        @Throws(RemoteException::class)
        override fun isNotificationActive(): Boolean = this@PlayerService.notificationIsActive
    }

    private val afChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        val player = radioPlayer ?: return@OnAudioFocusChangeListener
        if (!player.isLocal()) {
            return@OnAudioFocusChangeListener
        }

        when (focusChange) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (BuildConfig.DEBUG) Log.d(TAG, "audio focus gain")
                if (pauseReason == PauseReason.FOCUS_LOSS_TRANSIENT) {
                    enableMediaSession()
                    resume()
                }
                player.setVolume(FULL_VOLUME)
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                if (BuildConfig.DEBUG) Log.d(TAG, "audio focus loss")
                if (player.isPlaying()) {
                    pause(PauseReason.FOCUS_LOSS)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (BuildConfig.DEBUG) Log.d(TAG, "audio focus loss transient")
                if (player.isPlaying()) {
                    pause(PauseReason.FOCUS_LOSS_TRANSIENT)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (BuildConfig.DEBUG) Log.d(TAG, "audio focus loss transient can duck")
                player.setVolume(DUCK_VOLUME)
            }
        }
    }

    private val connectivityCallback =
        ConnectivityChecker.ConnectivityCallback { _, connectionType ->
            if (connectionType == ConnectivityChecker.ConnectionType.METERED &&
                sharedPref.getBoolean(METERED_CONNECTION_WARNING_KEY, false)
            ) {
                warnAboutMeteredConnection(PlayerType.RADIODROID)
            }
        }

    private fun getTimerSeconds(): Long {
        val endMs = timerEndElapsedRealtimeMs
        return if (endMs > 0L) {
            SleepTimerMath.computeRemainingSeconds(endMs, SystemClock.elapsedRealtime())
        } else {
            0L
        }
    }

    private fun sleepTimerPendingIntent(): PendingIntent {
        val intent = Intent(this, PlayerService::class.java).apply {
            action = ACTION_SLEEP_TIMER_EXPIRED
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or pendingIntentFlag
        return PendingIntent.getService(this, REQUEST_CODE_SLEEP_TIMER, intent, flags)
    }

    private fun cancelSleepTimerAlarm() {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(sleepTimerPendingIntent())
    }

    private fun scheduleSleepTimerAlarm(endElapsedMs: Long) {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = sleepTimerPendingIntent()
        alarmManager.cancel(pi)
        // setAndAllowWhileIdle wakes the foreground service in Doze without requiring exact-alarm permission.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, endElapsedMs, pi)
        } else {
            alarmManager.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, endElapsedMs, pi)
        }
    }

    private fun clearTimer() {
        if (Looper.myLooper() != mainLooper) {
            handler.post { clearTimer() }
            return
        }
        handler.removeCallbacks(sleepTimerTickRunnable)
        cancelSleepTimerAlarm()
        timerEndElapsedRealtimeMs = 0L
        seconds = 0L
        sendBroadCast(PLAYER_SERVICE_TIMER_UPDATE)
    }

    private fun addTimer(secondsAdd: Int) {
        if (secondsAdd <= 0) return
        if (Looper.myLooper() != mainLooper) {
            handler.post { addTimer(secondsAdd) }
            return
        }
        handler.removeCallbacks(sleepTimerTickRunnable)
        val nowMs = SystemClock.elapsedRealtime()
        val newEndMs = SleepTimerMath.computeNewEndElapsedMs(timerEndElapsedRealtimeMs, nowMs, secondsAdd)
        timerEndElapsedRealtimeMs = newEndMs
        seconds = SleepTimerMath.computeRemainingSeconds(newEndMs, nowMs)
        scheduleSleepTimerAlarm(newEndMs)
        sendBroadCast(PLAYER_SERVICE_TIMER_UPDATE)
        handler.postDelayed(sleepTimerTickRunnable, 1000L)
    }

    override fun onBind(arg0: Intent): IBinder = itsBinder

    override fun onCreate() {
        super.onCreate()

        sharedPref = PreferenceManager.getDefaultSharedPreferences(this)
        handler = Handler(mainLooper)
        itsContext = this
        timerEndElapsedRealtimeMs = 0L
        powerManager = itsContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        audioManager = itsContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        radioIcon = ResourcesCompat.getDrawable(resources, R.drawable.ic_launcher, null) as? BitmapDrawable

        radioPlayer = RadioPlayer(this).also {
            it.setPlayerListener(this)
        }

        mediaSessionCallback = MediaSessionCallback(this, itsBinder)
        mediaSession = MediaSessionCompat(baseContext, baseContext.packageName).apply {
            setCallback(mediaSessionCallback)
            val startActivityIntent = Intent(itsContext.applicationContext, ActivityMain::class.java)
            setSessionActivity(
                PendingIntent.getActivity(
                    itsContext.applicationContext,
                    0,
                    startActivityIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or pendingIntentFlag
                )
            )
        }

        setMediaPlaybackState(PlaybackStateCompat.STATE_NONE)
        val radioDroidApp = application as RadioDroidApp
        trackHistoryRepository = radioDroidApp.trackHistoryRepository

        val headsetConnectionFilter = IntentFilter().apply {
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
        }
        registerReceiver(headsetConnectionReceiver, headsetConnectionFilter)

        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationChannel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "RadioDroid2 Player",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Channel description"
                enableLights(false)
                enableVibration(false)
            }
            notificationManager.createNotificationChannel(notificationChannel)
        }
    }

    override fun onDestroy() {
        if (BuildConfig.DEBUG) Log.d(TAG, "PlayService should be destroyed.")
        stop()
        EqualizerManager.release()
        mediaSession?.release()
        radioPlayer?.destroy()
        unregisterReceiver(headsetConnectionReceiver)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        PlayerServiceUtil.bindService(itsContext.applicationContext)

        if (currentStation == null) {
            val radioDroidApp = application as RadioDroidApp
            currentStation = radioDroidApp.historyManager.getFirst()
        }

        if (currentStation == null) {
            val radioDroidApp = application as RadioDroidApp
            currentStation = radioDroidApp.favouriteManager.getFirst()
        }

        var showNotification = true

        if (intent != null) {
            when (intent.action) {
                ACTION_SKIP_TO_PREVIOUS -> previous()
                ACTION_SKIP_TO_NEXT -> next()
                ACTION_STOP -> {
                    stop()
                    return START_NOT_STICKY
                }
                ACTION_SLEEP_TIMER_EXPIRED -> {
                    if (timerEndElapsedRealtimeMs > 0L &&
                        SystemClock.elapsedRealtime() >= timerEndElapsedRealtimeMs - 1000L
                    ) {
                        stop()
                    }
                    return START_NOT_STICKY
                }
                ACTION_PAUSE -> pause(PauseReason.USER)
                ACTION_RESUME -> resume()
                ACTION_REWIND -> radioPlayer?.seekBackward(NOTIFICATION_REWIND_STEP_MS)
                ACTION_MEDIA_BUTTON -> {
                    val key = IntentCompat.getParcelableExtra(
                        intent,
                        Intent.EXTRA_KEY_EVENT,
                        KeyEvent::class.java
                    )
                    if (key != null && key.action == KeyEvent.ACTION_UP) {
                        when (key.keyCode) {
                            KeyEvent.KEYCODE_MEDIA_PLAY -> resume()
                            KeyEvent.KEYCODE_MEDIA_NEXT -> next()
                            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> previous()
                        }
                    }
                }
            }

            mediaSession?.let { MediaButtonReceiver.handleIntent(it, intent) }
            showNotification = !intent.getBooleanExtra(PLAYER_SERVICE_NO_NOTIFICATION_EXTRA, false)
        }

        if (showNotification && !notificationIsActive) {
            if (currentStation == null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val channel = NotificationChannel(
                        NOTIFICATION_CHANNEL_ID,
                        "Temporary",
                        NotificationManager.IMPORTANCE_DEFAULT
                    )
                    (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                        .createNotificationChannel(channel)
                    val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
                        .setContentTitle("")
                        .setContentText("")
                        .build()
                    startForeground(NOTIFY_ID, notification)
                    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                } else {
                    stopSelf()
                    return START_NOT_STICKY
                }
            } else {
                updateNotification(PlayState.Paused)
            }
        }

        return super.onStartCommand(intent, flags, startId)
    }

    private fun playWithoutWarnings(station: DataRadioStation) {
        setStation(station)
        playCurrentStation(false)
    }

    private fun playAndWarnIfMetered(station: DataRadioStation) {
        val radioDroidApp = application as RadioDroidApp
        Utils.playAndWarnIfMetered(
            radioDroidApp,
            station,
            PlayerType.RADIODROID,
            { playWithoutWarnings(station) },
            { station1, playerType ->
                setStation(station1)
                warnAboutMeteredConnection(playerType)
            }
        )
    }

    fun setStation(station: DataRadioStation?) {
        this.currentStation = station
    }

    private var volumeAnimator: ValueAnimator? = null
    private var shouldFadeInNextPlay = false
    private var nextPlayFadeDurationMs = NORMAL_FADE_IN_DURATION_MS

    private fun isSmoothFadeEnabled(): Boolean =
        PreferenceManager.getDefaultSharedPreferences(itsContext)
            .getBoolean("smooth_station_fade", true)

    private fun isAlarmIncreasingVolumeEnabled(): Boolean =
        PreferenceManager.getDefaultSharedPreferences(itsContext)
            .getBoolean("alarm_increasing_volume", true)

    private fun cancelVolumeFade() {
        volumeAnimator?.cancel()
        volumeAnimator = null
    }

    private fun animatePlayerVolume(from: Float, to: Float, durationMs: Long, onEnd: (() -> Unit)? = null) {
        cancelVolumeFade()
        val player = radioPlayer
        if (player == null) {
            onEnd?.invoke()
            return
        }
        player.setVolume(from)
        volumeAnimator = ValueAnimator.ofFloat(from, to).apply {
            duration = durationMs
            addUpdateListener { anim ->
                radioPlayer?.setVolume(anim.animatedValue as Float)
            }
            if (onEnd != null) {
                addListener(object : AnimatorListenerAdapter() {
                    private var canceled = false
                    override fun onAnimationCancel(animation: Animator) {
                        canceled = true
                    }
                    override fun onAnimationEnd(animation: Animator) {
                        if (!canceled) onEnd()
                    }
                })
            }
            start()
        }
    }

    fun playCurrentStation(isAlarm: Boolean) {
        val station = currentStation ?: return
        cancelVolumeFade()
        val useAlarmFade = isAlarm && isAlarmIncreasingVolumeEnabled()
        if (useAlarmFade || isSmoothFadeEnabled()) {
            shouldFadeInNextPlay = true
            nextPlayFadeDurationMs = if (useAlarmFade) ALARM_FADE_IN_DURATION_MS else NORMAL_FADE_IN_DURATION_MS
            if (radioPlayer?.isPlaying() == true) {
                animatePlayerVolume(FULL_VOLUME, 0f, 220L) {
                    startStationPlayback(station, isAlarm)
                }
                return
            }
            radioPlayer?.setVolume(0f)
        } else {
            shouldFadeInNextPlay = false
            nextPlayFadeDurationMs = NORMAL_FADE_IN_DURATION_MS
            radioPlayer?.setVolume(FULL_VOLUME)
        }
        startStationPlayback(station, isAlarm)
    }

    private fun startStationPlayback(station: DataRadioStation, isAlarm: Boolean) {
        if (Utils.shouldLoadIcons(itsContext)) {
            downloadRadioIcon()
        }

        val result = acquireAudioFocus()
        if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            enableMediaSession()
            liveInfo = StreamLiveInfo(null)
            streamInfo = null
            acquireWakeLockAndWifiLock()
            radioPlayer?.play(station, isAlarm)
        }
    }

    fun pause(pauseReason: PauseReason) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, String.format("pausing playback, reason %s", pauseReason.toString()))
        }

        this.pauseReason = pauseReason
        cancelVolumeFade()
        shouldFadeInNextPlay = false
        forceStopAudioWarning()

        if (pauseReason == PauseReason.METERED_CONNECTION) {
            lastMeteredConnectionWarningTime = System.currentTimeMillis()
        }

        releaseWakeLockAndWifiLock()

        if (pauseReason != PauseReason.FOCUS_LOSS_TRANSIENT) {
            releaseAudioFocus()
        }

        radioPlayer?.pause()
    }

    fun next() {
        val current = currentStation ?: return
        setMediaPlaybackState(PlaybackStateCompat.STATE_SKIPPING_TO_NEXT)
        val station = current.queue?.getNextById(current.StationUuid) ?: return
        if (radioPlayer?.isPlaying() == true) {
            playWithoutWarnings(station)
        } else {
            playAndWarnIfMetered(station)
        }
    }

    fun previous() {
        val current = currentStation ?: return
        val station = current.queue?.getPreviousById(current.StationUuid) ?: return
        if (radioPlayer?.isPlaying() == true) {
            playWithoutWarnings(station)
        } else {
            playAndWarnIfMetered(station)
        }
    }

    fun resume() {
        if (BuildConfig.DEBUG) Log.d(TAG, "resuming playback.")
        forceStopAudioWarning()

        var bypassMeteredConnectionWarning = false
        if (pauseReason == PauseReason.METERED_CONNECTION) {
            val delta = System.currentTimeMillis() - lastMeteredConnectionWarningTime
            bypassMeteredConnectionWarning = delta in 1 until METERED_CONNECTION_WARNING_COOLDOWN
        }

        this.pauseReason = PauseReason.NONE
        this.lastMeteredConnectionWarningTime = 0

        if (radioPlayer?.isPlaying() != true) {
            val radioDroidApp = application as RadioDroidApp
            val station = currentStation ?: radioDroidApp.historyManager.getFirst()

            if (station != null) {
                if (bypassMeteredConnectionWarning) {
                    startMeteredConnectionListener()
                    acquireAudioFocus()
                    playWithoutWarnings(station)
                } else {
                    playAndWarnIfMetered(station)
                }
            }
        }
    }

    fun stop() {
        if (BuildConfig.DEBUG) Log.d(TAG, "stopping playback.")

        this.pauseReason = PauseReason.NONE
        this.lastMeteredConnectionWarningTime = 0
        this.notificationIsActive = false
        cancelVolumeFade()
        shouldFadeInNextPlay = false

        liveInfo = StreamLiveInfo(null)
        streamInfo = null

        forceStopAudioWarning()
        releaseAudioFocus()
        disableMediaSession()
        radioPlayer?.stop()
        releaseWakeLockAndWifiLock()
        clearTimer()

        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopMeteredConnectionListener()
    }

    private fun setMediaPlaybackState(state: Int) {
        val session = mediaSession ?: return

        var actions = PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
            PlaybackStateCompat.ACTION_STOP or
            PlaybackStateCompat.ACTION_PLAY_FROM_MEDIA_ID or
            PlaybackStateCompat.ACTION_PLAY_FROM_SEARCH or
            PlaybackStateCompat.ACTION_PLAY_PAUSE

        actions = if (state == PlaybackStateCompat.STATE_BUFFERING ||
            state == PlaybackStateCompat.STATE_PLAYING
        ) {
            actions or PlaybackStateCompat.ACTION_PAUSE
        } else {
            actions or PlaybackStateCompat.ACTION_PLAY
        }

        val playbackStateBuilder = PlaybackStateCompat.Builder().setActions(actions)

        val player = radioPlayer
        val rewindAvailable = player != null && (player.canSeekBackward() || player.isBehindLive())
        if (rewindAvailable &&
            (state == PlaybackStateCompat.STATE_PLAYING || state == PlaybackStateCompat.STATE_BUFFERING)
        ) {
            if (player.isBehindLive()) {
                playbackStateBuilder.addCustomAction(
                    PlaybackStateCompat.CustomAction.Builder(
                        CUSTOM_ACTION_GO_LIVE,
                        getString(R.string.description_btn_go_live),
                        R.drawable.ic_skip_to_live_white_24dp
                    ).build()
                )
            } else {
                playbackStateBuilder.addCustomAction(
                    PlaybackStateCompat.CustomAction.Builder(
                        CUSTOM_ACTION_REWIND,
                        getString(R.string.description_btn_rewind),
                        R.drawable.ic_replay_15_white_24dp
                    ).build()
                )
            }
        }

        if (state == PlaybackStateCompat.STATE_ERROR) {
            var error = ""
            val currentPlayerState = player?.getPlayState()
            if ((currentPlayerState == PlayState.Paused || currentPlayerState == PlayState.Idle) &&
                pauseReason == PauseReason.METERED_CONNECTION
            ) {
                error = itsContext.resources.getString(R.string.notify_metered_connection)
            } else {
                try {
                    error = itsContext.resources.getString(lastErrorFromPlayer)
                } catch (ex: Resources.NotFoundException) {
                    Log.e(TAG, String.format("Unknown play error: %d", lastErrorFromPlayer), ex)
                }
            }
            playbackStateBuilder.setErrorMessage(PlaybackStateCompat.ERROR_CODE_ACTION_ABORTED, error)
        }

        playbackStateBuilder.setState(state, PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, 1.0f)
        session.setPlaybackState(playbackStateBuilder.build())
    }

    private fun enableMediaSession() {
        val session = mediaSession ?: return
        if (!session.isActive) {
            if (BuildConfig.DEBUG) Log.d(TAG, "enabling media session.")
            val becomingNoisyFilter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            registerReceiver(becomingNoisyReceiver, becomingNoisyFilter)
            session.isActive = true
            setMediaPlaybackState(PlaybackStateCompat.STATE_NONE)
        }
    }

    private fun disableMediaSession() {
        val session = mediaSession ?: return
        if (session.isActive) {
            if (BuildConfig.DEBUG) Log.d(TAG, "disabling media session.")
            session.isActive = false
            unregisterReceiver(becomingNoisyReceiver)
        }
    }

    private fun acquireAudioFocus(): Int {
        if (BuildConfig.DEBUG) Log.d(TAG, "acquiring audio focus.")
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setOnAudioFocusChangeListener(afChangeListener)
                .build()
                .also { audioFocusRequest = it }
            audioManager.requestAudioFocus(req)
        } else {
            audioManager.requestAudioFocus(
                afChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
        }

        if (result != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            Log.e(TAG, "acquiring audio focus failed!")
            toastOnUi(R.string.error_grant_audiofocus)
        }

        return result
    }

    private fun releaseAudioFocus() {
        if (BuildConfig.DEBUG) Log.d(TAG, "releasing audio focus.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            audioManager.abandonAudioFocus(afChangeListener)
        }
    }

    internal fun acquireWakeLockAndWifiLock() {
        if (BuildConfig.DEBUG) Log.d(TAG, "acquiring wake lock and wifi lock.")

        val wl = wakeLock ?: powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "PlayerService:"
        ).also { wakeLock = it }

        if (!wl.isHeld) {
            wl.acquire()
        } else {
            if (BuildConfig.DEBUG) Log.d(TAG, "wake lock is already acquired.")
        }

        val wm = itsContext.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wm != null) {
            val wfl = wifiLock ?: wm.createWifiLock(
                WifiManager.WIFI_MODE_FULL_HIGH_PERF,
                "PlayerService"
            ).also { wifiLock = it }

            if (!wfl.isHeld) {
                wfl.acquire()
            } else {
                if (BuildConfig.DEBUG) Log.d(TAG, "wifi lock is already acquired.")
            }
        } else {
            Log.e(TAG, "could not acquire wifi lock, WifiManager does not exist!")
        }
    }

    private fun releaseWakeLockAndWifiLock() {
        if (BuildConfig.DEBUG) Log.d(TAG, "releasing wake lock and wifi lock.")

        wakeLock?.let {
            if (it.isHeld) it.release()
            wakeLock = null
        }

        wifiLock?.let {
            if (it.isHeld) it.release()
            wifiLock = null
        }
    }

    private fun sendMessage(theTitle: String?, initialMessage: String?, theTicker: String?) {
        val station = currentStation ?: return
        var theMessage = initialMessage

        val currentPlayerState = radioPlayer?.getPlayState() ?: PlayState.Idle

        if ((currentPlayerState == PlayState.Paused || currentPlayerState == PlayState.Idle) &&
            pauseReason == PauseReason.METERED_CONNECTION
        ) {
            theMessage = itsContext.resources.getString(R.string.notify_metered_connection)
        } else if (lastErrorFromPlayer != -1) {
            try {
                theMessage = itsContext.resources.getString(lastErrorFromPlayer)
            } catch (ex: Resources.NotFoundException) {
                Log.e(TAG, String.format("Unknown play error: %d", lastErrorFromPlayer), ex)
            }
        }

        val notification = PlayerNotificationHelper.buildPlaybackNotification(
            context = itsContext,
            channelId = NOTIFICATION_CHANNEL_ID,
            pendingIntentFlag = pendingIntentFlag,
            stationUuid = station.StationUuid,
            title = theTitle,
            message = theMessage,
            ticker = theTicker,
            largeIcon = radioIcon?.bitmap,
            playState = currentPlayerState,
            isHls = isHls,
            mediaSessionToken = mediaSession?.sessionToken
        )
        startForeground(NOTIFY_ID, notification)
        notificationIsActive = true

        if (currentPlayerState == PlayState.Paused || currentPlayerState == PlayState.Idle) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        }
    }

    private fun toastOnUi(messageId: Int) {
        handler.post {
            Toast.makeText(itsContext, itsContext.resources.getString(messageId), Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateNotification() {
        updateNotification(radioPlayer?.getPlayState() ?: PlayState.Idle)
    }

    private fun refreshRewindControlsSoon() {
        handler.postDelayed({
            if (radioPlayer?.isPlaying() == true) {
                setMediaPlaybackState(PlaybackStateCompat.STATE_PLAYING)
                if (notificationIsActive) {
                    updateNotification()
                }
            }
        }, 300)
    }

    private fun updateNotification(playState: PlayState) {
        val station = currentStation
        when (playState) {
            PlayState.Idle -> {
                NotificationManagerCompat.from(this).cancel(NOTIFY_ID)
                setMediaPlaybackState(PlaybackStateCompat.STATE_NONE)
            }
            PlayState.PrePlaying -> {
                if (station != null) {
                    val prePlay = itsContext.resources.getString(R.string.notify_pre_play)
                    sendMessage(station.Name, prePlay, prePlay)
                }
                setMediaPlaybackState(PlaybackStateCompat.STATE_BUFFERING)
            }
            PlayState.Playing -> {
                if (station != null) {
                    val title = liveInfo.title
                    if (!TextUtils.isEmpty(title)) {
                        if (BuildConfig.DEBUG) Log.d(TAG, "update message:$title")
                        sendMessage(station.Name, title, title)
                    } else {
                        sendMessage(
                            station.Name,
                            itsContext.resources.getString(R.string.notify_play),
                            station.Name
                        )
                    }

                    mediaSession?.let { session ->
                        val builder = MediaMetadataCompat.Builder()
                            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, -1)
                            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, station.Name)
                            .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_DESCRIPTION, station.Name)
                            .putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, radioIcon?.bitmap)
                            .putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, radioIcon?.bitmap)

                        if (liveInfo.hasArtistAndTrack()) {
                            builder.putString(MediaMetadataCompat.METADATA_KEY_ARTIST, liveInfo.artist)
                            builder.putString(MediaMetadataCompat.METADATA_KEY_TITLE, liveInfo.track)
                            builder.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE, liveInfo.track)
                            builder.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE, liveInfo.artist)
                        } else {
                            val titleText = liveInfo.title.takeIf { it.isNotBlank() } ?: station.Name
                            builder.putString(MediaMetadataCompat.METADATA_KEY_TITLE, titleText)
                            builder.putString(MediaMetadataCompat.METADATA_KEY_ARTIST, station.Name)
                            builder.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE, titleText)
                            builder.putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE, station.Name)
                        }
                        session.setMetadata(builder.build())
                    }
                }
                setMediaPlaybackState(PlaybackStateCompat.STATE_PLAYING)
            }
            PlayState.Paused -> {
                if (station != null) {
                    sendMessage(
                        station.Name,
                        itsContext.resources.getString(R.string.notify_paused),
                        station.Name
                    )
                }
                if (lastErrorFromPlayer != -1) {
                    setMediaPlaybackState(PlaybackStateCompat.STATE_ERROR)
                } else {
                    setMediaPlaybackState(PlaybackStateCompat.STATE_PAUSED)
                }
            }
        }
    }

    private fun downloadRadioIcon() {
        val station = currentStation ?: return
        val px = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            70f,
            resources.displayMetrics
        )

        if (!station.hasIcon()) {
            radioIcon = ResourcesCompat.getDrawable(resources, R.drawable.ic_launcher, null) as? BitmapDrawable
            updateNotification()
            return
        }

        ImageLoader.loadStationIconForBrowser(
            this,
            station.IconUrl,
            px.toInt(),
            Utils.useCircularIcons(itsContext),
            object : ImageLoader.BitmapTarget {
                override fun onBitmapLoaded(bitmap: Bitmap) {
                    val useCircularIcons = Utils.useCircularIcons(itsContext)
                    radioIcon = if (!useCircularIcons) {
                        BitmapDrawable(resources, bitmap)
                    } else {
                        val rb = RoundedBitmapDrawableFactory.create(resources, bitmap)
                        rb.isCircular = true
                        BitmapDrawable(resources, rb.bitmap)
                    }
                    updateNotification()
                }

                override fun onBitmapFailed(errorDrawable: Drawable?) {
                }

                override fun onPrepareLoad(placeHolderDrawable: Drawable?) {
                }
            }
        )
    }

    private fun warnAboutMeteredConnection(playerType: PlayerType) {
        stopMeteredConnectionListener()
        pause(PauseReason.METERED_CONNECTION)

        handler.post {
            setMediaPlaybackState(PlaybackStateCompat.STATE_PLAYING)
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 100)
            toneGenerator = tg
            tg.startTone(ToneGenerator.TONE_SUP_RADIO_NOTAVAIL, AUDIO_WARNING_DURATION)
        }

        val stopRunnable = Runnable {
            toneGenerator?.let {
                it.stopTone()
                it.release()
                toneGenerator = null
            }
            toneGeneratorStopRunnable = null
            setMediaPlaybackState(PlaybackStateCompat.STATE_ERROR)
        }
        toneGeneratorStopRunnable = stopRunnable
        handler.postDelayed(stopRunnable, AUDIO_WARNING_DURATION.toLong())

        val broadcast = Intent().apply {
            action = PLAYER_SERVICE_METERED_CONNECTION
            putExtra(PLAYER_SERVICE_METERED_CONNECTION_PLAYER_TYPE, playerType as Parcelable)
        }
        LocalBroadcastManager.getInstance(itsContext).sendBroadcast(broadcast)

        updateNotification(PlayState.Paused)
    }

    private fun forceStopAudioWarning() {
        if (toneGenerator != null) {
            toneGeneratorStopRunnable?.let { handler.removeCallbacks(it) }
            toneGeneratorStopRunnable = null

            handler.post {
                toneGenerator?.let {
                    it.stopTone()
                    it.release()
                    toneGenerator = null
                }
            }
        }
    }

    private fun startMeteredConnectionListener() {
        if (sharedPref.getBoolean(METERED_CONNECTION_WARNING_KEY, false)) {
            connectivityChecker.startListening(this, connectivityCallback)
        }
    }

    private fun stopMeteredConnectionListener() {
        connectivityChecker.stopListening(this)
    }

    override fun onStateChanged(status: PlayState, audioSessionId: Int) {
        handler.post {
            lastErrorFromPlayer = -1

            when (status) {
                PlayState.Paused -> {
                }
                PlayState.Playing -> {
                    enableMediaSession()
                    EqualizerManager.attachToSession(itsContext, audioSessionId)
                    if (shouldFadeInNextPlay) {
                        shouldFadeInNextPlay = false
                        animatePlayerVolume(0f, FULL_VOLUME, nextPlayFadeDurationMs)
                    } else {
                        radioPlayer?.setVolume(FULL_VOLUME)
                    }
                    if (BuildConfig.DEBUG) {
                        Log.d(TAG, "Open audio effect control session, session id=$audioSessionId")
                    }
                    lastPlayStartTime = System.currentTimeMillis()
                    val i = Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                        putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
                        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                    }
                    itsContext.sendBroadcast(i)
                }
                else -> {
                    if (status != PlayState.PrePlaying) {
                        disableMediaSession()
                    }
                    if (audioSessionId > 0) {
                        if (BuildConfig.DEBUG) {
                            Log.d(TAG, "Close audio effect control session, session id=$audioSessionId")
                        }
                        val i = Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
                            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                        }
                        itsContext.sendBroadcast(i)
                    }
                    if (status == PlayState.Idle) {
                        stop()
                    }
                }
            }

            if (status != PlayState.Paused && status != PlayState.Idle) {
                startMeteredConnectionListener()
            } else {
                stopMeteredConnectionListener()
            }

            updateNotification(status)
            RadioWidgetProvider.updateAllWidgets(itsContext)

            val intent = Intent().apply {
                action = PLAYER_SERVICE_STATE_CHANGE
                putExtra(PLAYER_SERVICE_STATE_EXTRA_KEY, status as Parcelable)
            }
            LocalBroadcastManager.getInstance(itsContext).sendBroadcast(intent)
        }
    }

    override fun onPlayerWarning(messageId: Int) {
        onPlayerError(messageId)
    }

    override fun onPlayerError(messageId: Int) {
        handler.post {
            lastErrorFromPlayer = messageId
            toastOnUi(messageId)
            updateNotification()
        }
    }

    override fun onBufferedTimeUpdate(bufferedMs: Long) {
    }

    override fun foundShoutcastStream(bitrate: ShoutcastInfo?, isHls: Boolean) {
        this.streamInfo = bitrate
        this.isHls = isHls
        if (bitrate != null && BuildConfig.DEBUG) {
            Log.d(TAG, "Metadata offset:${bitrate.metadataOffset}")
            Log.d(TAG, "Bitrate:${bitrate.bitrate}")
            Log.d(TAG, "Name:${bitrate.audioName}")
            Log.d(TAG, "Hls:$isHls")
            Log.d(TAG, "Server:${bitrate.serverName}")
            Log.d(TAG, "AudioInfo:${bitrate.audioInfo}")
        }
        sendBroadCast(PLAYER_SERVICE_META_UPDATE)

        if (notificationIsActive) {
            if (radioPlayer?.isPlaying() == true) {
                setMediaPlaybackState(PlaybackStateCompat.STATE_PLAYING)
            }
            updateNotification()
        }
    }

    override fun foundLiveStreamInfo(liveInfo: StreamLiveInfo?) {
        val info = liveInfo ?: return
        val oldLiveInfo = this.liveInfo
        this.liveInfo = info

        if (BuildConfig.DEBUG) {
            info.rawMetadata?.forEach { (key, value) ->
                Log.i(TAG, "INFO:$key=$value")
            }
        }

        if (oldLiveInfo.title != info.title) {
            sendBroadCast(PLAYER_SERVICE_META_UPDATE)
            updateNotification()

            val currentTime = Calendar.getInstance().time
            val station = currentStation

            trackHistoryRepository.getLastInsertedHistoryItem { trackHistoryEntry, dao ->
                if (trackHistoryEntry != null && trackHistoryEntry.title == info.title) {
                    trackHistoryEntry.endTime = Date(0)
                    dao.update(trackHistoryEntry)
                } else if (station != null) {
                    dao.setCurrentPlayingTrackEndTime(currentTime)

                    val newTrackHistoryEntry = TrackHistoryEntry().apply {
                        stationUuid = station.StationUuid
                        artist = info.artist
                        title = info.title
                        track = info.track
                        stationIconUrl = station.IconUrl
                        startTime = currentTime
                        endTime = Date(0)
                    }
                    trackHistoryRepository.insert(newTrackHistoryEntry)
                }
            }
        }
    }

    override fun onHandleWork(intent: Intent) {
        Log.d(TAG, "onHandleWork called with intent: $intent")
    }

    companion object {
        const val NOTIFY_ID = 1
        private const val NOTIFICATION_CHANNEL_ID = "default"

        const val METERED_CONNECTION_WARNING_KEY = "warn_no_wifi"
        const val PLAYER_SERVICE_NO_NOTIFICATION_EXTRA = "no_notification"
        const val PLAYER_SERVICE_TIMER_UPDATE = "io.github.antonldev.radiodroid3.timerupdate"
        const val PLAYER_SERVICE_META_UPDATE = "io.github.antonldev.radiodroid3.metaupdate"
        const val PLAYER_SERVICE_STATE_CHANGE = "io.github.antonldev.radiodroid3.statechange"
        const val PLAYER_SERVICE_STATE_EXTRA_KEY = "state"
        const val PLAYER_SERVICE_METERED_CONNECTION = "io.github.antonldev.radiodroid3.metered_connection"
        const val PLAYER_SERVICE_METERED_CONNECTION_PLAYER_TYPE = "PLAYER_TYPE"
        const val PLAYER_SERVICE_BOUND = "io.github.antonldev.radiodroid3.playerservicebound"

        private const val TAG = "PLAY"
        internal const val ACTION_PAUSE = "pause"
        internal const val ACTION_RESUME = "resume"
        internal const val ACTION_SKIP_TO_NEXT = "next"
        internal const val ACTION_SKIP_TO_PREVIOUS = "previous"
        internal const val ACTION_REWIND = "rewind"
        private const val NOTIFICATION_REWIND_STEP_MS: Long = 15000
        const val CUSTOM_ACTION_REWIND = "io.github.antonldev.radiodroid3.CUSTOM_REWIND"
        const val CUSTOM_ACTION_GO_LIVE = "io.github.antonldev.radiodroid3.CUSTOM_GO_LIVE"
        internal const val ACTION_STOP = "stop"
        internal const val ACTION_SLEEP_TIMER_EXPIRED = "sleep_timer_expired"
        private const val REQUEST_CODE_SLEEP_TIMER = 1002

        private const val FULL_VOLUME = 100f
        private const val DUCK_VOLUME = 40f
        private const val METERED_CONNECTION_WARNING_COOLDOWN = 20 * 1000
        private const val AUDIO_WARNING_DURATION = 2000
        private const val NORMAL_FADE_IN_DURATION_MS = 350L
        private const val ALARM_FADE_IN_DURATION_MS = 15_000L
    }
}
