package io.github.antonldev.radiodroid3

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.preference.PreferenceManager
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.Random

object RadioBrowserServerManager {
    @JvmField
    var currentServer: String? = null
    @JvmField
    var serverList: Array<String>? = null

    private fun isServerAvailable(serverName: String, httpClient: OkHttpClient, context: Context?): Boolean {
        if (context != null) {
            val sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)
            val checkRadioBrowserServer = sharedPreferences.getBoolean("settings_check_radio_browser_server", false)
            if (!checkRadioBrowserServer) {
                Log.i(
                    "DNS",
                    "Radio Browser server checking disabled in preferences, skipping check for $serverName"
                )
                return true
            }
        } else {
            Log.w("DNS", "Context is null, skipping server availability check for $serverName")
            return true
        }

        if (Build.VERSION.SDK_INT <= 24) {
            Log.i("DNS", "API level <= 24: Skipping server availability check for $serverName")
            return true
        }

        return try {
            val request = Request.Builder()
                .url("https://$serverName/")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                response.isSuccessful
            }
        } catch (e: IOException) {
            Log.w("DNS", "Server $serverName is not available: ${e.message}")
            false
        }
    }

    private fun doDnsServerListing(httpClient: OkHttpClient, context: Context?): Array<String> {
        Log.d("DNS", "doDnsServerListing()")
        val listResult = ArrayList<String>()
        try {
            val list = InetAddress.getAllByName("all.api.radio-browser.info")
            for (item in list) {
                val currentHostAddress = item.hostAddress
                val newItem = InetAddress.getByName(currentHostAddress)
                Log.i("DNS", "Found: $newItem -> ${newItem.canonicalHostName}")
                val name = item.canonicalHostName
                if (name != "all.api.radio-browser.info" &&
                    name != currentHostAddress &&
                    name.endsWith(".radio-browser.info")
                ) {
                    if (isServerAvailable(name, httpClient, context)) {
                        Log.i("DNS", "Added entry: '$name'")
                        listResult.add(name)
                    } else {
                        Log.i("DNS", "Skipping unavailable server: '$name'")
                    }
                }
            }
        } catch (e: UnknownHostException) {
            Log.w("DNS", "DNS lookup failed for all.api.radio-browser.info", e)
        }

        if (listResult.isEmpty()) {
            Log.w("DNS", "Fallback to all.api.radio-browser.info because dns call did not work.")
            if (isServerAvailable("all.api.radio-browser.info", httpClient, context)) {
                listResult.add("all.api.radio-browser.info")
            } else {
                Log.e("DNS", "Fallback server is also unavailable!")
            }
        }
        Log.d("DNS", "doDnsServerListing() Found servers: ${listResult.size}")
        return listResult.toTypedArray()
    }

    @JvmStatic
    fun getServerList(forceRefresh: Boolean, httpClient: OkHttpClient, context: Context?): Array<String> {
        val currentList = serverList
        if (currentList == null || currentList.isEmpty() || forceRefresh) {
            serverList = doDnsServerListing(httpClient, context)
        }
        return serverList ?: emptyArray()
    }

    @Deprecated("Use getServerList(boolean, OkHttpClient, Context) instead")
    @JvmStatic
    fun getServerList(forceRefresh: Boolean): Array<String> {
        return getServerList(forceRefresh, HttpClient.instance, null)
    }

    @Deprecated("Use getServerList(boolean, OkHttpClient, Context) instead")
    @JvmStatic
    fun getServerList(forceRefresh: Boolean, httpClient: OkHttpClient): Array<String> {
        return getServerList(forceRefresh, httpClient, null)
    }

    @JvmStatic
    fun getCurrentServer(httpClient: OkHttpClient, context: Context?): String? {
        if (currentServer == null) {
            val list = getServerList(false, httpClient, context)
            if (list.isNotEmpty()) {
                val rand = Random()
                currentServer = list[rand.nextInt(list.size)]
                Log.d("SRV", "Selected new default server: $currentServer")
            } else {
                Log.e("SRV", "no servers found")
            }
        }
        return currentServer
    }

    @Deprecated("Use getCurrentServer(OkHttpClient, Context) instead")
    @JvmStatic
    fun getCurrentServer(): String? {
        return getCurrentServer(HttpClient.instance, null)
    }

    @Deprecated("Use getCurrentServer(OkHttpClient, Context) instead")
    @JvmStatic
    fun getCurrentServer(httpClient: OkHttpClient): String? {
        return getCurrentServer(httpClient, null)
    }

    @JvmStatic
    fun setCurrentServer(newServer: String?) {
        currentServer = newServer
    }

    @JvmStatic
    fun constructEndpoint(server: String, path: String): String {
        return "https://$server/$path"
    }
}
