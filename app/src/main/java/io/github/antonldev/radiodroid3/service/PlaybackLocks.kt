package io.github.antonldev.radiodroid3.service

import android.content.Context
import android.net.wifi.WifiManager
import android.os.PowerManager
import android.util.Log
import io.github.antonldev.radiodroid3.BuildConfig

/**
 * Keeps the CPU and Wi-Fi awake while a stream plays. Locks are created on first [acquire],
 * acquired once however often it is called, and dropped on [release].
 */
class PlaybackLocks(
    private val newWakeLock: () -> Lock,
    /** Returns null when the device has no Wi-Fi. */
    private val newWifiLock: () -> Lock?
) {

    interface Lock {
        val isHeld: Boolean
        fun acquire()
        fun release()
    }

    private var wakeLock: Lock? = null
    private var wifiLock: Lock? = null

    fun acquire() {
        if (BuildConfig.DEBUG) Log.d(TAG, "acquiring wake lock and wifi lock.")
        val wake = wakeLock ?: newWakeLock().also { wakeLock = it }
        if (!wake.isHeld) wake.acquire()

        val wifi = wifiLock ?: newWifiLock()?.also { wifiLock = it }
        if (wifi == null) {
            Log.e(TAG, "could not acquire wifi lock, WifiManager does not exist!")
        } else if (!wifi.isHeld) {
            wifi.acquire()
        }
    }

    fun release() {
        if (BuildConfig.DEBUG) Log.d(TAG, "releasing wake lock and wifi lock.")
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        wifiLock?.let { if (it.isHeld) it.release() }
        wifiLock = null
    }

    companion object {
        private const val TAG = "PlaybackLocks"

        /** Partial wake lock and high-performance Wi-Fi lock of this device. */
        fun of(context: Context): PlaybackLocks {
            val appContext = context.applicationContext
            return PlaybackLocks(
                newWakeLock = {
                    val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
                    val lock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PlayerService:")
                    object : Lock {
                        override val isHeld get() = lock.isHeld
                        // Held for the whole stream; released when playback pauses or stops.
                        @Suppress("WakelockTimeout")
                        override fun acquire() = lock.acquire()
                        override fun release() = lock.release()
                    }
                },
                newWifiLock = {
                    val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                    @Suppress("DEPRECATION")
                    wifiManager?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "PlayerService")?.let { lock ->
                        object : Lock {
                            override val isHeld get() = lock.isHeld
                            override fun acquire() = lock.acquire()
                            override fun release() = lock.release()
                        }
                    }
                }
            )
        }
    }
}
