package io.github.antonldev.radiodroid3.service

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
import android.media.AudioManager
import android.media.ToneGenerator
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcelable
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
import io.github.antonldev.radiodroid3.alarm.AlarmBuzzer
import io.github.antonldev.radiodroid3.alarm.AlarmRinging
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
    private var radioPlayer: RadioPlayer? = null

    private lateinit var audioFocus: AudioFocus
    private var mediaSession: MediaSessionCompat? = null
    private lateinit var playbackLocks: PlaybackLocks

    private val becomingNoisyReceiver = BecomingNoisyReceiver()
    private val headsetConnectionReceiver = HeadsetConnectionReceiver()
    private lateinit var meteredConnectionHandler: MeteredConnectionHandler

    private var pauseReason = PauseReason.NONE
    private var lastErrorFromPlayer = -1
    private val meteredWarningBypass = MeteredWarningBypass()

    private lateinit var sleepTimer: SleepTimer
    private lateinit var alarmWatchdog: AlarmWatchdog

    private var liveInfo = StreamLiveInfo(null)
    private var streamInfo: ShoutcastInfo? = null
    private var isHls = false
    private var lastPlayStartTime: Long = 0

    private val pendingIntentFlag: Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0

    private lateinit var notificationController: PlayerNotificationController

    private var mediaSessionCallback: MediaSessionCompat.Callback? = null

    internal fun sendBroadCast(action: String) {
        if (action == PLAYER_SERVICE_META_UPDATE || action == PLAYER_SERVICE_STATE_CHANGE) {
            PlayerServiceUtil.updateCurrentStationUuid(currentStation?.stationUuid)
        }
        when (action) {
            PLAYER_SERVICE_META_UPDATE -> PlayerEvents.notifyMetaUpdate()
            PLAYER_SERVICE_STATE_CHANGE -> PlayerEvents.notifyStateChange()
            PLAYER_SERVICE_TIMER_UPDATE -> PlayerEvents.notifyTimerUpdate()
        }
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
            // An alarm starts the watch; any other play request comes from the user.
            onMainThread { if (isAlarm) alarmWatchdog.arm() else alarmWatchdog.disarm() }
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
        override fun getCurrentStationID(): String? = this@PlayerService.currentStation?.stationUuid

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
            // No-op: legacy AIDL stub
        }

        @Throws(RemoteException::class)
        override fun disableMPD() {
            // No-op: legacy AIDL stub
        }

        @Throws(RemoteException::class)
        override fun warnAboutMeteredConnection(playerType: PlayerType) {
            meteredConnectionHandler.warn(playerType)
        }

        @Throws(RemoteException::class)
        override fun isNotificationActive(): Boolean = notificationController.isActive
    }

    private val afChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        val player = radioPlayer?.takeIf { it.isLocal() } ?: return@OnAudioFocusChangeListener
        if (BuildConfig.DEBUG) Log.d(TAG, "audio focus change: $focusChange")
        val reaction = AudioFocusPolicy.react(focusChange, pauseReason, player.isPlaying())
        if (reaction.resume) {
            enableMediaSession()
            resume()
        }
        reaction.pauseFor?.let { pause(it) }
        reaction.volume?.let { player.setVolume(it) }
    }

    private fun getTimerSeconds(): Long = sleepTimer.remainingSeconds()

    private fun addTimer(secondsAdd: Int) = onMainThread { sleepTimer.add(secondsAdd) }

    private fun clearTimer() = onMainThread { sleepTimer.clear() }

    /** Binder calls arrive on binder threads; the sleep timer runs on the main thread. */
    private fun onMainThread(action: () -> Unit) {
        if (Looper.myLooper() == mainLooper) action() else handler.post(action)
    }

    private fun createSleepTimer() = SleepTimer(
        clock = SystemClock::elapsedRealtime,
        ticker = object : SleepTimer.Ticker {
            override fun schedule(delayMs: Long, tick: Runnable) {
                handler.postDelayed(tick, delayMs)
            }

            override fun cancel(tick: Runnable) = handler.removeCallbacks(tick)
        },
        alarm = object : SleepTimer.WakeUpAlarm {
            override fun set(atElapsedMs: Long) = scheduleSleepTimerAlarm(atElapsedMs)
            override fun cancel() = cancelSleepTimerAlarm()
        },
        onChange = { sendBroadCast(PLAYER_SERVICE_TIMER_UPDATE) },
        onExpired = ::onSleepTimerExpired
    )

    private fun createAlarmWatchdog() = AlarmWatchdog(
        graceMs = ALARM_PLAYBACK_GRACE_MS,
        scheduler = object : AlarmWatchdog.Scheduler {
            override fun schedule(delayMs: Long, task: Runnable) {
                handler.postDelayed(task, delayMs)
            }

            override fun cancel(task: Runnable) = handler.removeCallbacks(task)
        },
        // Posted so the fallback never runs in the middle of pause() or a state change.
        onFallback = { handler.post(::onAlarmNotHeard) }
    )

    private fun onAlarmNotHeard() {
        if (radioPlayer?.getPlayState() == PlayState.Playing) {
            return
        }
        Log.w(TAG, "Alarm station is not playing, switching to the fallback alarm sound")
        stop()
        AlarmBuzzer.ring(itsContext)
    }

    private fun onSleepTimerExpired() {
        stop()
        Toast.makeText(itsContext, R.string.notify_sleep_timer_stopped, Toast.LENGTH_SHORT).show()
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

    override fun onBind(arg0: Intent): IBinder = itsBinder

    override fun onCreate() {
        super.onCreate()

        sharedPref = PreferenceManager.getDefaultSharedPreferences(this)
        handler = Handler(mainLooper)
        itsContext = this
        sleepTimer = createSleepTimer()
        alarmWatchdog = createAlarmWatchdog()
        meteredConnectionHandler = MeteredConnectionHandler(
            context = this,
            handler = handler,
            sharedPref = sharedPref,
            onPauseForMetered = { pause(PauseReason.METERED_CONNECTION) },
            onPlaybackState = { state -> setMediaPlaybackState(state) },
            onNotificationPaused = { updateNotification(PlayState.Paused) }
        )
        playbackLocks = PlaybackLocks.of(this)
        audioFocus = AudioFocus(itsContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager, afChangeListener)
        notificationController = PlayerNotificationController(
            service = this,
            pendingIntentFlag = pendingIntentFlag,
            onPlaybackState = ::setMediaPlaybackState
        )

        radioPlayer = RadioPlayer(this).also {
            it.setPlayerListener(this)
        }

        mediaSessionCallback = MediaSessionCallback(this, itsBinder, ::reportPlayRequestFailed)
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
        notificationController.ensureChannel()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(this)
        val stopOnTaskRemoved = prefs.getBoolean("stop_on_task_removed", true)
        val isPlaying = radioPlayer?.isPlaying() == true
        if (stopOnTaskRemoved || !isPlaying) {
            stop()
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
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

        val radioDroidApp = application as RadioDroidApp
        if (currentStation == null) {
            currentStation = radioDroidApp.historyManager.getFirst() ?: radioDroidApp.favouriteManager.getFirst()
        }

        var showNotification = true
        var stopAfterAction = false
        if (intent != null) {
            showNotification = !intent.getBooleanExtra(PLAYER_SERVICE_NO_NOTIFICATION_EXTRA, false)
            stopAfterAction = handleStartAction(intent)
            if (!stopAfterAction) {
                mediaSession?.let { MediaButtonReceiver.handleIntent(it, intent) }
            }
        }

        if ((showNotification || stopAfterAction) && !notificationController.isForeground) {
            notificationController.ensureNotificationForStart(if (stopAfterAction) null else currentStation) {
                updateNotification(PlayState.Paused)
            }
        }

        return START_NOT_STICKY
    }

    private fun handleStartAction(intent: Intent): Boolean {
        var handled = false
        when (intent.action) {
            ACTION_SKIP_TO_PREVIOUS -> previous()
            ACTION_SKIP_TO_NEXT -> next()
            ACTION_STOP -> {
                stop()
                handled = true
            }
            ACTION_SLEEP_TIMER_EXPIRED -> {
                sleepTimer.onAlarm()
                handled = true
            }
            ACTION_PAUSE -> pause(PauseReason.USER)
            ACTION_RESUME -> resume()
            ACTION_REWIND -> radioPlayer?.seekBackward(NOTIFICATION_REWIND_STEP_MS)
            ACTION_MEDIA_BUTTON -> handleStartMediaButton(intent)
        }
        return handled
    }

    private fun handleStartMediaButton(intent: Intent) {
        val key = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
            ?: return
        if (key.action != KeyEvent.ACTION_UP) return
        when (key.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY -> resume()
            KeyEvent.KEYCODE_MEDIA_NEXT -> next()
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> previous()
        }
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
                meteredConnectionHandler.warn(playerType)
            }
        )
    }

    fun setStation(station: DataRadioStation?) {
        this.currentStation = station
    }

    private val volumeFader = VolumeFader.animating { radioPlayer?.setVolume(it) }

    private fun isSmoothFadeEnabled(): Boolean =
        PreferenceManager.getDefaultSharedPreferences(itsContext)
            .getBoolean("smooth_station_fade", true)

    private fun isAlarmIncreasingVolumeEnabled(): Boolean =
        PreferenceManager.getDefaultSharedPreferences(itsContext)
            .getBoolean("alarm_increasing_volume", true)

    fun playCurrentStation(isAlarm: Boolean) {
        val station = currentStation ?: return
        volumeFader.cancel()
        val fadeInMs = VolumeFader.fadeInDurationMs(isAlarm, isAlarmIncreasingVolumeEnabled(), isSmoothFadeEnabled())
        if (fadeInMs == null) {
            radioPlayer?.setVolume(FULL_VOLUME)
            startStationPlayback(station, isAlarm)
            return
        }
        volumeFader.planFadeIn(fadeInMs)
        if (radioPlayer?.isPlaying() == true) {
            volumeFader.fade(FULL_VOLUME, 0f, VOLUME_FADE_OUT_DURATION_MS) {
                startStationPlayback(station, isAlarm)
            }
        } else {
            radioPlayer?.setVolume(0f)
            startStationPlayback(station, isAlarm)
        }
    }

    private fun startStationPlayback(station: DataRadioStation, isAlarm: Boolean) {
        if (Utils.shouldLoadIcons(itsContext)) {
            notificationController.downloadIcon(currentStation) { updateNotification() }
        }

        // Recent Android versions refuse media audio focus to an app woken in the background,
        // so an alarm asks with the alarm usage, and plays even if focus is still refused:
        // the alarm watchdog then checks that the station is really heard.
        if (acquireAudioFocus(forAlarm = isAlarm) || isAlarm) {
            enableMediaSession()
            liveInfo = StreamLiveInfo(null)
            streamInfo = null
            playbackLocks.acquire()
            radioPlayer?.play(station, isAlarm)
        }
    }

    fun pause(pauseReason: PauseReason) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "pausing playback, reason $pauseReason")
        }

        onMainThread { alarmWatchdog.onPaused(pauseReason) }
        this.pauseReason = pauseReason
        volumeFader.cancel()
        meteredConnectionHandler.forceStopAudioWarning()

        if (pauseReason == PauseReason.METERED_CONNECTION) {
            meteredWarningBypass.onWarned()
        }

        playbackLocks.release()

        if (pauseReason != PauseReason.FOCUS_LOSS_TRANSIENT) {
            releaseAudioFocus()
        }

        radioPlayer?.pause()
    }

    fun next() {
        onMainThread { alarmWatchdog.disarm() }
        val current = currentStation ?: return
        setMediaPlaybackState(PlaybackStateCompat.STATE_SKIPPING_TO_NEXT)
        val station = current.queue?.getNextById(current.stationUuid) ?: return
        if (radioPlayer?.isPlaying() == true) {
            playWithoutWarnings(station)
        } else {
            playAndWarnIfMetered(station)
        }
    }

    fun previous() {
        onMainThread { alarmWatchdog.disarm() }
        val current = currentStation ?: return
        val station = current.queue?.getPreviousById(current.stationUuid) ?: return
        if (radioPlayer?.isPlaying() == true) {
            playWithoutWarnings(station)
        } else {
            playAndWarnIfMetered(station)
        }
    }

    fun resume() {
        if (BuildConfig.DEBUG) Log.d(TAG, "resuming playback.")
        meteredConnectionHandler.forceStopAudioWarning()

        val bypassMeteredConnectionWarning =
            meteredWarningBypass.consume() && pauseReason == PauseReason.METERED_CONNECTION
        this.pauseReason = PauseReason.NONE

        if (radioPlayer?.isPlaying() != true) {
            val radioDroidApp = application as RadioDroidApp
            val station = currentStation ?: radioDroidApp.historyManager.getFirst()

            if (station != null) {
                if (bypassMeteredConnectionWarning) {
                    meteredConnectionHandler.startListening()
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
        onMainThread {
            // Stopping the station of a ringing alarm (user, or end of the alarm duration) ends the alarm.
            if (alarmWatchdog.isArmed) AlarmRinging.dismiss(itsContext)
            alarmWatchdog.disarm()
        }

        this.pauseReason = PauseReason.NONE
        meteredWarningBypass.reset()
        notificationController.isActive = false
        volumeFader.cancel()

        liveInfo = StreamLiveInfo(null)
        streamInfo = null

        meteredConnectionHandler.forceStopAudioWarning()
        releaseAudioFocus()
        disableMediaSession()
        radioPlayer?.stop()
        playbackLocks.release()
        clearTimer()

        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        meteredConnectionHandler.stopListening()
    }

    private fun setMediaPlaybackState(state: Int, playRequestError: Int = -1) {
        val session = mediaSession ?: return
        session.setPlaybackState(
            PlayerMediaSessionHelper.buildPlaybackState(
                context = itsContext,
                state = state,
                player = radioPlayer,
                pauseReason = pauseReason,
                lastErrorFromPlayer = lastErrorFromPlayer,
                playRequestError = playRequestError
            )
        )
    }

    /**
     * Reports a play request from a media controller (e.g. Android Auto) that could not start.
     * A station that is already playing keeps playing and the reason is shown alongside it;
     * otherwise the session goes to the error state so the controller stops waiting.
     */
    fun reportPlayRequestFailed(messageId: Int) {
        handler.post {
            if (radioPlayer?.isPlaying() == true) {
                setMediaPlaybackState(PlaybackStateCompat.STATE_PLAYING, playRequestError = messageId)
            } else {
                lastErrorFromPlayer = messageId
                setMediaPlaybackState(PlaybackStateCompat.STATE_ERROR)
            }
        }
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

    private fun acquireAudioFocus(forAlarm: Boolean = false): Boolean {
        if (BuildConfig.DEBUG) Log.d(TAG, "acquiring audio focus.")
        val granted = audioFocus.request(forAlarm)
        if (!granted) {
            Log.e(TAG, "acquiring audio focus failed!")
            if (!forAlarm) toastOnUi(R.string.error_grant_audiofocus)
        }
        return granted
    }

    private fun releaseAudioFocus() {
        if (BuildConfig.DEBUG) Log.d(TAG, "releasing audio focus.")
        audioFocus.abandon()
    }

    private fun toastOnUi(messageId: Int) {
        handler.post {
            Toast.makeText(itsContext, itsContext.resources.getString(messageId), Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateNotification(playState: PlayState = radioPlayer?.getPlayState() ?: PlayState.Idle) {
        notificationController.update(
            PlayerNotificationController.PlaybackContext(
                station = currentStation,
                playState = playState,
                liveInfo = liveInfo,
                pauseReason = pauseReason,
                lastErrorFromPlayer = lastErrorFromPlayer,
                isHls = isHls,
                mediaSession = mediaSession
            )
        )
    }

    private fun refreshRewindControlsSoon() {
        handler.postDelayed({
            if (radioPlayer?.isPlaying() == true) {
                setMediaPlaybackState(PlaybackStateCompat.STATE_PLAYING)
                if (notificationController.isActive) {
                    updateNotification()
                }
            }
        }, REPLAY_RESUME_DELAY_MS)
    }

    override fun onStateChanged(status: PlayState, audioSessionId: Int) {
        handler.post {
            lastErrorFromPlayer = -1

            when (status) {
                PlayState.Paused -> {
                }
                PlayState.Playing -> {
                    alarmWatchdog.onPlaying()
                    enableMediaSession()
                    EqualizerManager.attachToSession(itsContext, audioSessionId)
                    if (!volumeFader.fadeInIfPlanned(FULL_VOLUME)) {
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
                    if (status == PlayState.PrePlaying) {
                        alarmWatchdog.onBuffering()
                    } else {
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
                        alarmWatchdog.onPlaybackFailed()
                        stop()
                    }
                }
            }

            if (status != PlayState.Paused && status != PlayState.Idle) {
                meteredConnectionHandler.startListening()
            } else {
                meteredConnectionHandler.stopListening()
            }

            updateNotification(status)
            RadioWidgetProvider.updateAllWidgets(itsContext)

            PlayerEvents.notifyStateChange()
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
        // No-op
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

        if (notificationController.isActive) {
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
                        stationUuid = station.stationUuid
                        artist = info.artist
                        title = info.title
                        track = info.track
                        stationIconUrl = station.iconUrl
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

        private const val FULL_VOLUME = AudioFocusPolicy.FULL_VOLUME
        private const val VOLUME_FADE_OUT_DURATION_MS = 220L
        private const val REPLAY_RESUME_DELAY_MS = 300L

        /** How long an alarm station may take to start, or stay silent, before the fallback sound rings. */
        private const val ALARM_PLAYBACK_GRACE_MS = 30_000L
    }
}
