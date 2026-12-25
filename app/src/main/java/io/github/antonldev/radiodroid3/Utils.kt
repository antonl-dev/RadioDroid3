package io.github.antonldev.radiodroid3

import android.Manifest
import android.app.Activity
import android.app.UiModeManager
import android.content.ContentResolver
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.webkit.MimeTypeMap
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.PermissionChecker
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.preference.PreferenceManager
import com.google.gson.Gson
import com.mikepenz.iconics.IconicsDrawable
import com.mikepenz.iconics.typeface.IIcon
import io.github.antonldev.radiodroid3.players.PlayStationTask
import io.github.antonldev.radiodroid3.players.selector.PlayerSelectorDialog
import io.github.antonldev.radiodroid3.players.selector.PlayerType
import io.github.antonldev.radiodroid3.proxy.ProxySettings
import io.github.antonldev.radiodroid3.service.ConnectivityChecker
import io.github.antonldev.radiodroid3.service.PlayerServiceUtil
import io.github.antonldev.radiodroid3.station.DataRadioStation
import io.github.antonldev.radiodroid3.utils.Tls12SocketFactory
import okhttp3.Authenticator
import okhttp3.ConnectionSpec
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import okhttp3.TlsVersion
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Proxy
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

object Utils {
    private const val MS_PER_SECOND = 1000
    private const val SECONDS_PER_MINUTE = 60
    private const val MINUTES_PER_HOUR = 60
    private const val BYTES_PER_KIB = 1024
    private const val MAX_PORT = 65535
    private const val ICON_SIZE_DP = 24
    private const val ICON_PADDING_DP = 4

    /**
     * Check if the app is running on Android TV
     */
    @JvmStatic
    fun isRunningOnTV(context: Context): Boolean {
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        return uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    }

    /**
     * Check if the app has a specific permission
     */
    @JvmStatic
    fun hasPermission(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PermissionChecker.PERMISSION_GRANTED
    }

    @JvmStatic
    fun parseIntWithDefault(number: String?, defaultVal: Int): Int {
        if (number == null) return defaultVal
        return try {
            number.toInt()
        } catch (e: NumberFormatException) {
            defaultVal
        }
    }

    @JvmStatic
    fun getCacheFile(ctx: Context, theURI: String): String? {
        var cached: String? = null
        try {
            var aFileName = theURI.lowercase(Locale.ROOT).replace("http://", "")
            aFileName = aFileName.replace("https://", "")
            aFileName = sanitizeName(aFileName)

            val file = File("${ctx.cacheDir.absolutePath}/$aFileName")
            val lastModDate = Date(file.lastModified())

            val now = Date()
            val millis = now.time - file.lastModified()
            val secs = millis / MS_PER_SECOND
            val mins = secs / SECONDS_PER_MINUTE
            val hours = mins / MINUTES_PER_HOUR

            if (BuildConfig.DEBUG) {
                Log.d("UTIL", "File last modified : $lastModDate secs=$secs  mins=$mins hours=$hours")
            }

            if (hours < 1) {
                val chaine = StringBuilder()
                val aStream = FileInputStream(file)
                val rd = BufferedReader(InputStreamReader(aStream))
                var line: String?
                while (rd.readLine().also { line = it } != null) {
                    chaine.append(line)
                }
                rd.close()
                if (BuildConfig.DEBUG) {
                    Log.d("UTIL", "used cache for:$theURI")
                }
                cached = chaine.toString()
            } else if (BuildConfig.DEBUG) {
                Log.d("UTIL", "do not use cache, because too old:$theURI")
            }
        } catch (e: IOException) {
            Log.e("UTIL", "getCacheFile() $e")
        }
        return cached
    }

    @JvmStatic
    fun writeFileCache(ctx: Context, theURI: String, content: String) {
        try {
            var aFileName = theURI.lowercase(Locale.ROOT).replace("http://", "")
            aFileName = aFileName.replace("https://", "")
            aFileName = sanitizeName(aFileName)

            val f = File("${ctx.cacheDir}/$aFileName")
            val aStream = FileOutputStream(f)
            aStream.write(content.toByteArray(StandardCharsets.UTF_8))
            aStream.close()
        } catch (e: IOException) {
            Log.e("UTIL", "writeFileCache() could not write to cache file for:$theURI", e)
        }
    }

    private fun downloadFeed(
        httpClient: OkHttpClient,
        ctx: Context,
        theURI: String,
        forceUpdate: Boolean,
        dictParams: Map<String, String>?
    ): String? {
        Log.i("DOWN", "Url=$theURI")
        if (!forceUpdate) {
            val cache = getCacheFile(ctx, theURI)
            if (cache != null) {
                return cache
            }
        }
        Log.i("DOWN", "Url=$theURI (not cached)")

        return executeFeedRequest(httpClient, ctx, theURI, dictParams)
    }

    private fun executeFeedRequest(
        httpClient: OkHttpClient,
        ctx: Context,
        theURI: String,
        dictParams: Map<String, String>?
    ): String? {
        val url = theURI.toHttpUrlOrNull() ?: return null
        var result: String? = null
        try {
            val requestBuilder = Request.Builder().url(url)
            if (dictParams != null) {
                val jsonMediaType = "application/json; charset=utf-8".toMediaTypeOrNull()
                val json = Gson().toJson(dictParams)
                requestBuilder.post(json.toRequestBody(jsonMediaType))
            } else {
                requestBuilder.get()
            }

            val response = httpClient.newCall(requestBuilder.build()).execute()
            val responseStr = response.body.string()
            if (response.isSuccessful) {
                writeFileCache(ctx, theURI, responseStr)
                if (BuildConfig.DEBUG) {
                    Log.d("UTIL", "wrote cache file for:$theURI")
                }
                result = responseStr
            } else {
                Log.e("UTIL", "Unsuccessful response: ${response.message}\n$responseStr")
            }
        } catch (e: IOException) {
            Log.e("UTIL", "downloadFeed() $e")
        }
        return result
    }

    @JvmStatic
    fun downloadFeedRelative(
        httpClient: OkHttpClient,
        ctx: Context,
        theRelativeUri: String,
        forceUpdate: Boolean,
        dictParams: Map<String, String>?
    ): String? {
        val currentServer = RadioBrowserServerManager.getCurrentServer(httpClient, ctx) ?: return null

        val endpoint = RadioBrowserServerManager.constructEndpoint(currentServer, theRelativeUri)
        var result = downloadFeed(httpClient, ctx, endpoint, forceUpdate, dictParams)
        if (result == null) {
            val serverList = RadioBrowserServerManager.getServerList(false, httpClient, ctx)
            val fallback = serverList
                .asSequence()
                .filter { it != currentServer }
                .mapNotNull { newServer ->
                    val candidateEndpoint = RadioBrowserServerManager.constructEndpoint(newServer, theRelativeUri)
                    downloadFeed(httpClient, ctx, candidateEndpoint, forceUpdate, dictParams)?.let { newServer to it }
                }
                .firstOrNull()
            if (fallback != null) {
                RadioBrowserServerManager.setCurrentServer(fallback.first)
                result = fallback.second
            }
        }

        return result
    }

    @JvmStatic
    fun resolvePlayableStreamUrl(httpClient: OkHttpClient, ctx: Context, station: DataRadioStation): String? {
        return when {
            station.isCustomStation() -> station.StreamUrl.takeIf { it.isNotBlank() }
            PreferenceManager.getDefaultSharedPreferences(ctx)
                .getBoolean("disable_click_count", false) && station.StreamUrl.isNotBlank() -> station.StreamUrl
            else -> getRealStationLink(httpClient, ctx, station.StationUuid)
        }
    }

    @JvmStatic
    fun getRealStationLink(httpClient: OkHttpClient, ctx: Context, stationId: String): String? {
        Log.i("UTIL", "StationUUID:$stationId")
        val result = downloadFeedRelative(httpClient, ctx, "json/url/$stationId", true, null)
        if (result != null) {
            Log.i("UTIL", result)
            try {
                val jsonObj = JSONObject(result)
                return jsonObj.getString("url")
            } catch (e: JSONException) {
                Log.e("UTIL", "getRealStationLink() $e")
            }
        }
        return null
    }

    @Deprecated("Use getStationByUuid instead")
    @JvmStatic
    fun getStationById(httpClient: OkHttpClient, ctx: Context, stationId: String): DataRadioStation? {
        Log.w("UTIL", "Search by id:$stationId")
        val result = downloadFeed(httpClient, ctx, "json/stations/byid/$stationId", true, null)
        if (result != null) {
            val list = DataRadioStation.DecodeJson(result)
            if (list.size == 1) {
                return list[0]
            }
            Log.e("UTIL", "stations by id did have length:${list.size}")
        }
        return null
    }

    @JvmStatic
    fun getStationByUuid(httpClient: OkHttpClient, ctx: Context, stationUuid: String): DataRadioStation? {
        Log.w("UTIL", "Search by uuid:$stationUuid")
        val result = downloadFeedRelative(httpClient, ctx, "json/stations/byuuid/$stationUuid", true, null)
        if (result != null) {
            val list = DataRadioStation.DecodeJson(result)
            if (list.size == 1) {
                return list[0]
            }
            Log.e("UTIL", "stations by uuid did have length:${list.size}")
        }
        return null
    }

    @JvmStatic
    fun getStationsByUuid(
        httpClient: OkHttpClient,
        ctx: Context,
        listUUids: Iterable<String>
    ): List<DataRadioStation>? {
        val uuids = TextUtils.join(",", listUUids)
        Log.d("UTIL", "Search by uuid for items")
        val p = hashMapOf("uuids" to uuids)
        val result = downloadFeedRelative(httpClient, ctx, "json/stations/byuuid", true, p)
        if (result != null) {
            return DataRadioStation.DecodeJson(result)
        }
        return null
    }

    @JvmStatic
    fun getCurrentOrLastStation(ctx: Context): DataRadioStation? =
        PlaybackHelper.getCurrentOrLastStation(ctx)

    @JvmStatic
    fun showMpdServersDialog(
        radioDroidApp: RadioDroidApp,
        fragmentManager: FragmentManager,
        station: DataRadioStation?
    ) = PlaybackHelper.showMpdServersDialog(radioDroidApp, fragmentManager, station)

    @JvmStatic
    fun showPlaySelection(
        radioDroidApp: RadioDroidApp,
        station: DataRadioStation,
        fragmentManager: FragmentManager
    ) = PlaybackHelper.showPlaySelection(radioDroidApp, station, fragmentManager)

    @JvmStatic
    fun playAndWarnIfMetered(
        radioDroidApp: RadioDroidApp,
        station: DataRadioStation,
        playerType: PlayerType,
        playFunc: Runnable
    ) = PlaybackHelper.playAndWarnIfMetered(radioDroidApp, station, playerType, playFunc)

    @JvmStatic
    fun urlIndicatesHlsStream(streamUrl: String): Boolean {
        val p = Pattern.compile(".*\\.m3u8([#?\\s].*)?$")
        return p.matcher(streamUrl).matches()
    }

    fun interface MeteredWarningCallback {
        fun warn(station: DataRadioStation, playerType: PlayerType)
    }

    @JvmStatic
    fun playAndWarnIfMetered(
        radioDroidApp: RadioDroidApp,
        station: DataRadioStation,
        playerType: PlayerType,
        playFunc: Runnable,
        warningCallback: MeteredWarningCallback
    ) = PlaybackHelper.playAndWarnIfMetered(radioDroidApp, station, playerType, playFunc, warningCallback)

    @JvmStatic
    fun play(radioDroidApp: RadioDroidApp, station: DataRadioStation) =
        PlaybackHelper.play(radioDroidApp, station)

    /** Whether station icons should be shown, per the "Show station icons" setting. */
    @JvmStatic
    fun shouldLoadIcons(context: Context): Boolean =
        shouldLoadIcons(PreferenceManager.getDefaultSharedPreferences(context.applicationContext))

    // Read on every call: the setting must apply as soon as it changes. The default matches
    // preferences.xml for code that runs before the settings defaults are written.
    @JvmStatic
    fun shouldLoadIcons(prefs: SharedPreferences): Boolean = prefs.getBoolean("load_icons", true)

    @JvmStatic
    fun getTheme(context: Context): String {
        val sharedPref = PreferenceManager.getDefaultSharedPreferences(context)
        val defaultTheme = context.resources.getString(R.string.theme_system)
        return sharedPref.getString("theme_name", defaultTheme) ?: defaultTheme
    }

    @JvmStatic
    fun isDarkTheme(context: Context): Boolean {
        val selectedTheme = getTheme(context)
        return when (selectedTheme) {
            context.resources.getString(R.string.theme_dark) -> true
            context.resources.getString(R.string.theme_light) -> false
            else -> {
                val nightMask = context.resources.configuration.uiMode and
                    android.content.res.Configuration.UI_MODE_NIGHT_MASK
                nightMask == android.content.res.Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    @JvmStatic
    fun getThemeResId(context: Context): Int {
        return if (isDarkTheme(context)) {
            R.style.MyMaterialTheme_Dark
        } else {
            R.style.MyMaterialTheme
        }
    }

    @JvmStatic
    fun getTimePickerThemeResId(context: Context): Int {
        return if (isDarkTheme(context)) {
            R.style.DialogTheme_Dark
        } else {
            R.style.DialogTheme
        }
    }

    @JvmStatic
    fun useCircularIcons(context: Context): Boolean {
        val sharedPref = PreferenceManager.getDefaultSharedPreferences(context)
        return sharedPref.getBoolean("circular_icons", false)
    }

    private val PERMISSIONS_STORAGE = arrayOf(
        Manifest.permission.WRITE_EXTERNAL_STORAGE
    )

    @JvmStatic
    fun verifyStoragePermissions(activity: Activity, requestId: Int): Boolean {
        val permission = ContextCompat.checkSelfPermission(activity, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        if (permission != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(activity, PERMISSIONS_STORAGE, requestId)
            return false
        }
        return true
    }

    @JvmStatic
    fun verifyStoragePermissions(fragment: Fragment, requestId: Int): Boolean {
        val permission = ContextCompat.checkSelfPermission(
            fragment.requireContext(),
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        )
        if (permission != PackageManager.PERMISSION_GRANTED) {
            @Suppress("DEPRECATION")
            fragment.requestPermissions(PERMISSIONS_STORAGE, requestId)
            return false
        }
        return true
    }

    @JvmStatic
    fun getReadableBytes(bytes: Double): String {
        var b = bytes
        val str = arrayOf("B", "KB", "MB", "GB", "TB")
        for (aStr in str) {
            if (b < BYTES_PER_KIB) {
                return String.format(Locale.getDefault(), "%1$,.1f %2\$s", b, aStr)
            }
            b /= BYTES_PER_KIB
        }
        return String.format(Locale.getDefault(), "%1$,.1f %2\$s", b * BYTES_PER_KIB, str[str.size - 1])
    }

    @JvmStatic
    fun sanitizeName(str: String): String {
        return str.replace("\\W+".toRegex(), "_")
            .replace("^_+".toRegex(), "")
            .replace("_+$".toRegex(), "")
    }

    @JvmStatic
    fun hasWifiConnection(context: Context): Boolean {
        val connManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        @Suppress("DEPRECATION")
        val mWifi = connManager?.getNetworkInfo(ConnectivityManager.TYPE_WIFI)
        return mWifi?.isConnected == true
    }

    @JvmStatic
    fun hasAnyConnection(context: Context): Boolean {
        val connManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        @Suppress("DEPRECATION")
        val netInfo = connManager?.activeNetworkInfo
        return netInfo != null && netInfo.isConnected
    }

    @JvmStatic
    fun bottomNavigationEnabled(context: Context): Boolean {
        val sharedPref = PreferenceManager.getDefaultSharedPreferences(context)
        return sharedPref.getBoolean("bottom_navigation", true)
    }

    @JvmStatic
    fun formatStringWithNamedArgs(format: String, args: Map<String, String>): String {
        val builder = java.lang.StringBuilder(format)
        for ((key1, value) in args) {
            val key = "\${$key1}"
            var startIdx = 0
            while (true) {
                val keyIdx = builder.indexOf(key, startIdx)
                if (keyIdx == -1) break
                builder.replace(keyIdx, keyIdx + key.length, value)
                startIdx = keyIdx + value.length
            }
        }
        return builder.toString()
    }

    @JvmStatic
    fun themeAttributeToColor(themeAttributeId: Int, context: Context, fallbackColorId: Int): Int {
        val outValue = TypedValue()
        val theme = context.theme
        val wasResolved = theme.resolveAttribute(themeAttributeId, outValue, true)
        return if (wasResolved) {
            if (outValue.resourceId == 0) outValue.data else ContextCompat.getColor(context, outValue.resourceId)
        } else {
            fallbackColorId
        }
    }

    @JvmStatic
    fun getIconColor(context: Context): Int {
        return themeAttributeToColor(R.attr.menuTextColorDefault, context, Color.LTGRAY)
    }

    @JvmStatic
    fun getAccentColor(context: Context): Int {
        return themeAttributeToColor(R.attr.colorAccent, context, Color.LTGRAY)
    }

    @JvmStatic
    fun setOkHttpProxy(builder: OkHttpClient.Builder, proxySettings: ProxySettings): Boolean {
        if (proxySettings.type == Proxy.Type.DIRECT) {
            return true
        }
        val isValid = !TextUtils.isEmpty(proxySettings.host) &&
            proxySettings.port in 1..MAX_PORT
        if (isValid) {
            val proxyAddress = InetSocketAddress.createUnresolved(proxySettings.host, proxySettings.port)
            val proxy = Proxy(proxySettings.type, proxyAddress)
            builder.proxy(proxy)

            if (!proxySettings.login.isNullOrEmpty()) {
                val login = proxySettings.login ?: ""
                val password = proxySettings.password ?: ""
                val proxyAuthenticator = Authenticator { _, response ->
                    if (response.request.header("Proxy-Authorization") != null) {
                        null
                    } else {
                        val credential = Credentials.basic(login, password)
                        response.request.newBuilder()
                            .header("Proxy-Authorization", credential)
                            .build()
                    }
                }
                builder.proxyAuthenticator(proxyAuthenticator)
            }
        }

        return isValid
    }

    @JvmStatic
    fun resourceToUri(resources: Resources, resID: Int): Uri {
        return Uri.parse(
            "${ContentResolver.SCHEME_ANDROID_RESOURCE}://" +
                "${resources.getResourcePackageName(resID)}/" +
                "${resources.getResourceTypeName(resID)}/" +
                resources.getResourceEntryName(resID)
        )
    }

    @JvmStatic
    fun iconicsIcon(context: Context, icon: IIcon): IconicsDrawable {
        val drawable = IconicsDrawable(context, icon)
        val density = context.resources.displayMetrics.density
        drawable.sizeXPx = (ICON_SIZE_DP * density).toInt()
        drawable.sizeYPx = (ICON_SIZE_DP * density).toInt()
        drawable.paddingPx = (ICON_PADDING_DP * density).toInt()
        val colorList = ColorStateList.valueOf(getIconColor(context))
        drawable.colorList = colorList
        return drawable
    }

    @JvmStatic
    fun getMimeType(url: String, defaultMimeType: String): String {
        var type = defaultMimeType
        val extension = MimeTypeMap.getFileExtensionFromUrl(url)
        if (extension != null) {
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            if (mime != null) {
                type = mime
            }
        }
        return type
    }

    @JvmStatic
    fun enableTls12OnPreLollipop(client: OkHttpClient.Builder): OkHttpClient.Builder {
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.JELLY_BEAN..Build.VERSION_CODES.LOLLIPOP) {
            try {
                val trustManagerFactory =
                    TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
                trustManagerFactory.init(null as KeyStore?)
                val tmList = trustManagerFactory.trustManagers
                Log.i("OkHttpTLSCompat", "Found trustmanagers:${tmList.size}")
                val tm = tmList[0] as X509TrustManager

                val sc = SSLContext.getInstance("TLSv1.2")
                sc.init(null, null, null)
                client.sslSocketFactory(Tls12SocketFactory(sc.socketFactory), tm)

                val cs = ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
                    .tlsVersions(TlsVersion.TLS_1_2)
                    .build()

                val specs = ArrayList<ConnectionSpec>()
                specs.add(cs)
                specs.add(ConnectionSpec.COMPATIBLE_TLS)
                specs.add(ConnectionSpec.CLEARTEXT)
                client.connectionSpecs(specs)
            } catch (exc: GeneralSecurityException) {
                Log.e("OkHttpTLSCompat", "Error while setting TLS 1.2", exc)
            }
        }

        return client
    }
}
