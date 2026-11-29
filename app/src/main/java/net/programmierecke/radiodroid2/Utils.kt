package net.programmierecke.radiodroid2

import android.Manifest
import android.app.Activity
import android.app.UiModeManager
import android.content.ContentResolver
import android.content.Context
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
import net.programmierecke.radiodroid2.players.PlayStationTask
import net.programmierecke.radiodroid2.players.selector.PlayerSelectorDialog
import net.programmierecke.radiodroid2.players.selector.PlayerType
import net.programmierecke.radiodroid2.proxy.ProxySettings
import net.programmierecke.radiodroid2.service.ConnectivityChecker
import net.programmierecke.radiodroid2.service.PlayerServiceUtil
import net.programmierecke.radiodroid2.station.DataRadioStation
import net.programmierecke.radiodroid2.utils.Tls12SocketFactory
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
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

object Utils {
    private var loadIcons = -1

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
        val chaine = StringBuilder()
        try {
            var aFileName = theURI.lowercase(Locale.ROOT).replace("http://", "")
            aFileName = aFileName.replace("https://", "")
            aFileName = sanitizeName(aFileName)

            val file = File("${ctx.cacheDir.absolutePath}/$aFileName")
            val lastModDate = Date(file.lastModified())

            val now = Date()
            val millis = now.time - file.lastModified()
            val secs = millis / 1000
            val mins = secs / 60
            val hours = mins / 60

            if (BuildConfig.DEBUG) {
                Log.d("UTIL", "File last modified : $lastModDate secs=$secs  mins=$mins hours=$hours")
            }

            if (hours < 1) {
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
                return chaine.toString()
            }
            if (BuildConfig.DEBUG) {
                Log.d("UTIL", "do not use cache, because too old:$theURI")
            }
            return null
        } catch (e: Exception) {
            Log.e("UTIL", "getCacheFile() $e")
        }
        return null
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
        } catch (e: Exception) {
            Log.e("UTIL", "writeFileCache() could not write to cache file for:$theURI")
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

        try {
            val url = theURI.toHttpUrlOrNull() ?: return null
            val requestBuilder = Request.Builder().url(url)

            if (dictParams != null) {
                val jsonMediaType = "application/json; charset=utf-8".toMediaTypeOrNull()
                val gson = Gson()
                val json = gson.toJson(dictParams)
                val requestBody = json.toRequestBody(jsonMediaType)
                requestBuilder.post(requestBody)
            } else {
                requestBuilder.get()
            }

            val request = requestBuilder.build()
            val response = httpClient.newCall(request).execute()
            val responseStr = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                Log.e("UTIL", "Unsuccessful response: ${response.message}\n$responseStr")
                return null
            }

            writeFileCache(ctx, theURI, responseStr)
            if (BuildConfig.DEBUG) {
                Log.d("UTIL", "wrote cache file for:$theURI")
            }
            return responseStr
        } catch (e: Exception) {
            Log.e("UTIL", "downloadFeed() $e")
        }

        return null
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

        var endpoint = RadioBrowserServerManager.constructEndpoint(currentServer, theRelativeUri)
        var result = downloadFeed(httpClient, ctx, endpoint, forceUpdate, dictParams)
        if (result != null) {
            return result
        }

        val serverList = RadioBrowserServerManager.getServerList(false, httpClient, ctx)
        for (newServer in serverList) {
            if (newServer == currentServer) {
                continue
            }

            endpoint = RadioBrowserServerManager.constructEndpoint(newServer, theRelativeUri)
            result = downloadFeed(httpClient, ctx, endpoint, forceUpdate, dictParams)
            if (result != null) {
                RadioBrowserServerManager.setCurrentServer(newServer)
                return result
            }
        }

        return null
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
            } catch (e: Exception) {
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
            try {
                val list = DataRadioStation.DecodeJson(result)
                if (list != null) {
                    if (list.size == 1) {
                        return list[0]
                    }
                    Log.e("UTIL", "stations by id did have length:${list.size}")
                }
            } catch (e: Exception) {
                Log.e("UTIL", "getStationByid() $e")
            }
        }
        return null
    }

    @JvmStatic
    fun getStationByUuid(httpClient: OkHttpClient, ctx: Context, stationUuid: String): DataRadioStation? {
        Log.w("UTIL", "Search by uuid:$stationUuid")
        val result = downloadFeedRelative(httpClient, ctx, "json/stations/byuuid/$stationUuid", true, null)
        if (result != null) {
            try {
                val list = DataRadioStation.DecodeJson(result)
                if (list != null) {
                    if (list.size == 1) {
                        return list[0]
                    }
                    Log.e("UTIL", "stations by uuid did have length:${list.size}")
                }
            } catch (e: Exception) {
                Log.e("UTIL", "getStationByUuid() $e")
            }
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
            try {
                val list = DataRadioStation.DecodeJson(result)
                if (list != null) {
                    return list
                } else {
                    Log.e("UTIL", "stations by uuid was null")
                }
            } catch (e: Exception) {
                Log.e("UTIL", "getStationsByUuid() $e")
            }
        }
        return null
    }

    @JvmStatic
    fun getCurrentOrLastStation(ctx: Context): DataRadioStation? {
        var station = PlayerServiceUtil.getCurrentStation()
        if (station == null) {
            val radioDroidApp = ctx.applicationContext as RadioDroidApp
            val historyManager = radioDroidApp.historyManager
            station = historyManager.getFirst()
        }
        return station
    }

    @JvmStatic
    fun showMpdServersDialog(
        radioDroidApp: RadioDroidApp,
        fragmentManager: FragmentManager,
        station: DataRadioStation?
    ) {
        val oldFragment = fragmentManager.findFragmentByTag(PlayerSelectorDialog.FRAGMENT_TAG)
        if (oldFragment != null && oldFragment.isVisible) {
            return
        }

        if (station != null) {
            val playerSelectorDialogFragment =
                PlayerSelectorDialog(radioDroidApp.mpdClient, station)
            playerSelectorDialogFragment.show(fragmentManager, PlayerSelectorDialog.FRAGMENT_TAG)
        }
    }

    @JvmStatic
    fun showPlaySelection(
        radioDroidApp: RadioDroidApp,
        station: DataRadioStation,
        fragmentManager: FragmentManager
    ) {
        val sharedPref = PreferenceManager.getDefaultSharedPreferences(radioDroidApp)
        val externalAvailable = sharedPref.getBoolean("play_external", false)

        val castHandler = radioDroidApp.castHandler
        val castAvailable = castHandler.isCastSessionAvailable

        val mpdAvailable = radioDroidApp.mpdClient.isMpdEnabled

        if (castAvailable && !externalAvailable && !mpdAvailable) {
            PlayStationTask(
                station,
                radioDroidApp.applicationContext,
                { url -> castHandler.playRemote(station.Name, url, station.IconUrl) },
                null
            ).execute()
        } else if (externalAvailable || mpdAvailable) {
            showMpdServersDialog(radioDroidApp, fragmentManager, station)
        } else {
            playAndWarnIfMetered(radioDroidApp, station, PlayerType.RADIODROID) {
                play(radioDroidApp, station)
            }
        }
    }

    @JvmStatic
    fun playAndWarnIfMetered(
        radioDroidApp: RadioDroidApp,
        station: DataRadioStation,
        playerType: PlayerType,
        playFunc: Runnable
    ) {
        playAndWarnIfMetered(radioDroidApp, station, playerType, playFunc) { station1, playerType1 ->
            // Making sure that resuming from notification or some external event will actually resume
            // and not issue warning a second time.
            PlayerServiceUtil.setStation(station1)
            PlayerServiceUtil.warnAboutMeteredConnection(playerType1)
        }
    }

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
    ) {
        val sharedPref = PreferenceManager.getDefaultSharedPreferences(radioDroidApp)
        val warnOnMetered = sharedPref.getBoolean("warn_no_wifi", false)

        if (warnOnMetered && ConnectivityChecker.getCurrentConnectionType(radioDroidApp) == ConnectivityChecker.ConnectionType.METERED) {
            warningCallback.warn(station, playerType)
        } else {
            playFunc.run()
        }
    }

    @JvmStatic
    fun play(radioDroidApp: RadioDroidApp, station: DataRadioStation) {
        PlayerServiceUtil.play(station)
    }

    @JvmStatic
    fun shouldLoadIcons(context: Context): Boolean {
        when (loadIcons) {
            -1 -> {
                return if (PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
                        .getBoolean("load_icons", false)
                ) {
                    loadIcons = 1
                    true
                } else {
                    loadIcons = 0
                    true
                }
            }
            0 -> return false
            1 -> return true
        }
        return false
    }

    @JvmStatic
    fun getTheme(context: Context): String {
        val sharedPref = PreferenceManager.getDefaultSharedPreferences(context)
        return sharedPref.getString("theme_name", context.resources.getString(R.string.theme_light))
            ?: context.resources.getString(R.string.theme_light)
    }

    @JvmStatic
    fun getThemeResId(context: Context): Int {
        val selectedTheme = getTheme(context)
        return if (selectedTheme == context.resources.getString(R.string.theme_dark)) {
            R.style.MyMaterialTheme_Dark
        } else {
            R.style.MyMaterialTheme
        }
    }

    @JvmStatic
    fun isDarkTheme(context: Context): Boolean = getThemeResId(context) == R.style.MyMaterialTheme_Dark

    @JvmStatic
    fun getTimePickerThemeResId(context: Context): Int {
        return if (getThemeResId(context) == R.style.MyMaterialTheme_Dark) {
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
    fun verifyStoragePermissions(activity: Activity, request_id: Int): Boolean {
        val permission = ContextCompat.checkSelfPermission(activity, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        if (permission != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(activity, PERMISSIONS_STORAGE, request_id)
            return false
        }
        return true
    }

    @JvmStatic
    fun verifyStoragePermissions(fragment: Fragment, request_id: Int): Boolean {
        val permission = ContextCompat.checkSelfPermission(fragment.requireContext(), Manifest.permission.WRITE_EXTERNAL_STORAGE)
        if (permission != PackageManager.PERMISSION_GRANTED) {
            @Suppress("DEPRECATION")
            fragment.requestPermissions(PERMISSIONS_STORAGE, request_id)
            return false
        }
        return true
    }

    @JvmStatic
    fun getReadableBytes(bytes: Double): String {
        var b = bytes
        val str = arrayOf("B", "KB", "MB", "GB", "TB")
        for (aStr in str) {
            if (b < 1024) {
                return String.format(Locale.getDefault(), "%1$,.1f %2\$s", b, aStr)
            }
            b /= 1024
        }
        return String.format(Locale.getDefault(), "%1$,.1f %2\$s", b * 1024, str[str.size - 1])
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
        if (TextUtils.isEmpty(proxySettings.host)) {
            return false
        }
        if (proxySettings.port < 1 || proxySettings.port > 65535) {
            return false
        }
        val proxyAddress = InetSocketAddress.createUnresolved(proxySettings.host, proxySettings.port)
        val proxy = Proxy(proxySettings.type, proxyAddress)
        builder.proxy(proxy)

        if (!proxySettings.login.isNullOrEmpty()) {
            val login = proxySettings.login ?: ""
            val password = proxySettings.password ?: ""
            val proxyAuthenticator = Authenticator { _, response ->
                val credential = Credentials.basic(login, password)
                response.request.newBuilder()
                    .header("Proxy-Authorization", credential)
                    .build()
            }
            builder.authenticator(proxyAuthenticator)
        }

        return true
    }

    @JvmStatic
    fun resourceToUri(resources: Resources, resID: Int): Uri {
        return Uri.parse(
            "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${resources.getResourcePackageName(resID)}/${resources.getResourceTypeName(resID)}/${resources.getResourceEntryName(resID)}"
        )
    }

    @JvmStatic
    fun IconicsIcon(context: Context, icon: IIcon): IconicsDrawable {
        val drawable = IconicsDrawable(context, icon)
        val density = context.resources.displayMetrics.density
        drawable.sizeXPx = (24 * density).toInt()
        drawable.sizeYPx = (24 * density).toInt()
        drawable.paddingPx = (4 * density).toInt()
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
        if (Build.VERSION.SDK_INT in 16..21) {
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
            } catch (exc: Exception) {
                Log.e("OkHttpTLSCompat", "Error while setting TLS 1.2", exc)
            }
        }

        if (Build.VERSION.SDK_INT < 27) {
            try {
                Log.i("OkHttpSSLCompat", "Configuring lenient SSL for API < 27")
                configureLenientSSL(client)
            } catch (exc: Exception) {
                Log.e("OkHttpSSLCompat", "Error while configuring lenient SSL", exc)
            }
        }

        return client
    }

    private fun configureLenientSSL(client: OkHttpClient.Builder) {
        val trustAllCerts = arrayOf<TrustManager>(
            object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
            }
        )

        val sslContext = SSLContext.getInstance("SSL")
        sslContext.init(null, trustAllCerts, SecureRandom())
        val sslSocketFactory = sslContext.socketFactory

        client.sslSocketFactory(sslSocketFactory, trustAllCerts[0] as X509TrustManager)
        client.hostnameVerifier { _, _ -> true }
    }
}
