package io.github.antonldev.radiodroid3.players.mpd

import android.content.Context
import android.os.Handler
import android.util.Log
import androidx.lifecycle.LiveData
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

class MPDClient(context: Context) {
    val mpdServersRepository: MPDServersRepository = MPDServersRepository(context)
    private val mpdServers: LiveData<List<MPDServerData>> = mpdServersRepository.allServers
    private val mainThreadHandler: Handler = Handler(context.mainLooper)

    private var userTaskThreadPool: ScheduledExecutorService? = null
    private var connectionCheckerThreadPool: ScheduledExecutorService? = null

    private val serverChangesQueue = ConcurrentLinkedQueue<MPDServerData>()

    private val aliveMpdServers = HashSet<MPDServerData>()
    private val deadMpdServers = HashSet<MPDServerData>()
    private val serversLock = Any()

    private val quickMPDStatusChecker = QuickMPDStatusChecker()
    private var quickCheckFuture: Future<*>? = null
    private val quickFutureLock = Any()

    private val aliveMPDStatusChecker = AliveMPDStatusChecker()
    private var aliveCheckFuture: Future<*>? = null
    private val aliveFutureLock = Any()

    private val deadMPDStatusChecker = DeadMPDStatusChecker()
    private var deadCheckFuture: Future<*>? = null
    private val deadFutureLock = Any()

    var isMpdEnabled: Boolean = false
        private set

    private var autoUpdateEnabled: Boolean = false

    fun enqueueTask(server: MPDServerData, task: MPDAsyncTask) {
        if (!isMpdEnabled) {
            Log.e(TAG, "Trying to enqueue task when mpd is not enabled!")
            return
        }

        task.setTimeout(getTimeout(server.hostname).toLong())
        task.setParams(this, server)

        userTaskThreadPool?.submit(task)
    }

    fun enableAutoUpdate() {
        if (!isMpdEnabled) {
            setMPDEnabled(true)
            Log.w(TAG, "enableAutoUpdate called with mpd disabled, enabling mpd")
        }

        autoUpdateEnabled = true

        mpdServersRepository.resetAllConnectionStatus()

        synchronized(quickFutureLock) {
            quickMPDStatusChecker.setServers(ArrayList(mpdServers.value ?: emptyList()))
            quickCheckFuture = connectionCheckerThreadPool?.submit(quickMPDStatusChecker)
        }
    }

    fun disableAutoUpdate() {
        autoUpdateEnabled = false
        cancelCheckFutures()
    }

    fun launchQuickCheck() {
        if (!autoUpdateEnabled) {
            Log.e(TAG, "Trying to launch quick servers check while autoUpdateEnabled = false!")
            return
        }

        cancelCheckFutures()

        synchronized(quickFutureLock) {
            quickMPDStatusChecker.setServers(ArrayList(mpdServers.value ?: emptyList()))
            quickCheckFuture = connectionCheckerThreadPool?.submit(quickMPDStatusChecker)
        }
    }

    private fun cancelCheckFutures() {
        synchronized(quickFutureLock) {
            quickCheckFuture?.cancel(true)
            quickCheckFuture = null
        }

        synchronized(aliveFutureLock) {
            aliveCheckFuture?.cancel(true)
            aliveCheckFuture = null
        }

        synchronized(deadFutureLock) {
            deadCheckFuture?.cancel(true)
            deadCheckFuture = null
        }

        synchronized(serversLock) {
            aliveMpdServers.clear()
            deadMpdServers.clear()
        }
    }

    fun setMPDEnabled(enabled: Boolean) {
        if (enabled != isMpdEnabled) {
            if (enabled) {
                enableThreadPools()
            } else {
                disableAutoUpdate()
            }
            isMpdEnabled = enabled
        }
    }

    internal fun notifyServerUpdate(mpdServerData: MPDServerData) {
        serverChangesQueue.add(mpdServerData)

        mainThreadHandler.post {
            var changedData = serverChangesQueue.poll()
            while (changedData != null) {
                mpdServersRepository.updateRuntimeData(changedData)
                changedData = serverChangesQueue.poll()
            }
        }
    }

    private fun enableThreadPools() {
        if (userTaskThreadPool == null) {
            userTaskThreadPool = Executors.newScheduledThreadPool(1)
        }

        if (connectionCheckerThreadPool == null) {
            connectionCheckerThreadPool = Executors.newScheduledThreadPool(2)
        }
    }

    private fun checkServers(servers: Iterable<MPDServerData>, timeoutFunc: (MPDServerData) -> Int) {
        for (mpdServerData in servers) {
            val task = MPDAsyncTask()
            task.setStages(
                arrayOf(
                    MPDAsyncTask.okReadStage(),
                    MPDAsyncTask.statusReadStage(false)
                ),
                arrayOf(MPDAsyncTask.statusWriteStage()),
                MPDAsyncTask.FailureCallback { task13 ->
                    if (task13.getMpdServerData().connected) {
                        task13.getMpdServerData().connected = false
                        task13.notifyServerUpdated()
                    }
                }
            )

            task.setTimeout(timeoutFunc(mpdServerData).toLong())
            task.setParams(this, mpdServerData)

            task.run()

            synchronized(serversLock) {
                if (mpdServerData.connected) {
                    aliveMpdServers.add(mpdServerData)
                    deadMpdServers.remove(mpdServerData)
                } else {
                    aliveMpdServers.remove(mpdServerData)
                    deadMpdServers.add(mpdServerData)
                }
            }
        }
    }

    private inner class QuickMPDStatusChecker : Runnable {
        private var servers: List<MPDServerData> = emptyList()

        fun setServers(servers: List<MPDServerData>) {
            this.servers = servers
        }

        override fun run() {
            checkServers(servers) { QUICK_REFRESH_TIMEOUT }

            synchronized(aliveFutureLock) {
                aliveCheckFuture = connectionCheckerThreadPool?.schedule(aliveMPDStatusChecker, 2, TimeUnit.SECONDS)
            }

            synchronized(deadFutureLock) {
                deadCheckFuture = connectionCheckerThreadPool?.schedule(deadMPDStatusChecker, 0, TimeUnit.SECONDS)
            }
        }
    }

    private inner class AliveMPDStatusChecker : Runnable {
        override fun run() {
            val aliveServers: Collection<MPDServerData>
            synchronized(serversLock) {
                aliveServers = ArrayList(aliveMpdServers)
            }

            checkServers(aliveServers) { ALIVE_REFRESH_TIMEOUT }

            if (autoUpdateEnabled) {
                synchronized(aliveFutureLock) {
                    aliveCheckFuture = connectionCheckerThreadPool?.schedule(aliveMPDStatusChecker, 2, TimeUnit.SECONDS)
                }
            }
        }
    }

    private inner class DeadMPDStatusChecker : Runnable {
        override fun run() {
            val deadServers: Collection<MPDServerData>
            synchronized(serversLock) {
                deadServers = ArrayList(deadMpdServers)
            }

            checkServers(deadServers) { DEAD_REFRESH_TIMEOUT }

            if (autoUpdateEnabled) {
                synchronized(deadFutureLock) {
                    deadCheckFuture = connectionCheckerThreadPool?.schedule(
                        deadMPDStatusChecker,
                        DEAD_CHECK_INTERVAL_SECONDS,
                        TimeUnit.SECONDS
                    )
                }
            }
        }
    }

    companion object {
        private const val TAG = "MPDClient"
        private const val QUICK_REFRESH_TIMEOUT = 150
        private const val ALIVE_REFRESH_TIMEOUT = 1000
        private const val DEAD_REFRESH_TIMEOUT = 1000
        private const val DEAD_CHECK_INTERVAL_SECONDS = 8L
        private const val LOCAL_DISCOVERY_TIMEOUT_MS = 300
        private const val REMOTE_DISCOVERY_TIMEOUT_MS = 2000

        private val LOCAL_HOST_PREFIXES = listOf("192.168.", "127.0.", "localhost", "10.")

        private fun isLocalHost(hostname: String): Boolean =
            LOCAL_HOST_PREFIXES.any { hostname.startsWith(it) } || hostname.contains(".local")

        private fun getTimeout(hostname: String): Int =
            if (isLocalHost(hostname)) LOCAL_DISCOVERY_TIMEOUT_MS else REMOTE_DISCOVERY_TIMEOUT_MS
    }
}
