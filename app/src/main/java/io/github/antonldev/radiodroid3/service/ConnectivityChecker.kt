package io.github.antonldev.radiodroid3.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import androidx.core.net.ConnectivityManagerCompat

class ConnectivityChecker {

    enum class ConnectionType {
        NOT_METERED,
        METERED
    }

    fun interface ConnectivityCallback {
        fun onConnectivityChanged(connected: Boolean, connectionType: ConnectionType)
    }

    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var networkBroadcastReceiver: BroadcastReceiver? = null
    private var connectivityCallback: ConnectivityCallback? = null
    private var lastConnectionType: ConnectionType? = null

    fun startListening(context: Context, connectivityCallback: ConnectivityCallback) {
        this.connectivityCallback = connectivityCallback

        if (networkCallback != null || networkBroadcastReceiver != null) {
            return
        }

        lastConnectionType = getCurrentConnectionType(context)
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        connectivityManager = cm

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            networkCallback = object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    val connected = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    val metered = !networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                    val type = if (metered) ConnectionType.METERED else ConnectionType.NOT_METERED
                    onConnectivityChanged(connected, type)
                }
            }
            cm.registerNetworkCallback(NetworkRequest.Builder().build(), networkCallback!!)
        } else {
            networkBroadcastReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val connected = !intent.hasExtra(ConnectivityManager.EXTRA_NO_CONNECTIVITY)
                    val metered = ConnectivityManagerCompat.isActiveNetworkMetered(cm)
                    val type = if (metered) ConnectionType.METERED else ConnectionType.NOT_METERED
                    onConnectivityChanged(connected, type)
                }
            }
            context.registerReceiver(networkBroadcastReceiver, IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION))
        }
    }

    fun stopListening(context: Context) {
        this.connectivityCallback = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && networkCallback != null) {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.unregisterNetworkCallback(networkCallback!!)
            networkCallback = null
        } else if (networkBroadcastReceiver != null) {
            context.unregisterReceiver(networkBroadcastReceiver)
            networkBroadcastReceiver = null
        }
    }

    private fun onConnectivityChanged(connected: Boolean, connectionType: ConnectionType) {
        if (lastConnectionType == connectionType) {
            return
        } else {
            lastConnectionType = connectionType
        }

        connectivityCallback?.onConnectivityChanged(connected, connectionType)
    }

    companion object {
        @JvmStatic
        fun getCurrentConnectionType(context: Context): ConnectionType {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            return if (ConnectivityManagerCompat.isActiveNetworkMetered(cm)) {
                ConnectionType.METERED
            } else {
                ConnectionType.NOT_METERED
            }
        }

        @JvmStatic
        fun isDataSaverActive(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            return cm.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        }
    }
}
