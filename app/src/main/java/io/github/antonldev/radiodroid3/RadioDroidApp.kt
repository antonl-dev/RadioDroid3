package io.github.antonldev.radiodroid3

import android.app.Application
import android.app.UiModeManager
import android.content.res.Configuration
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.preference.PreferenceManager
import com.bumptech.glide.Glide
import com.bumptech.glide.MemoryCategory
import com.bumptech.glide.integration.okhttp3.OkHttpUrlLoader
import com.bumptech.glide.load.model.GlideUrl
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.DynamicColorsOptions
import io.github.antonldev.radiodroid3.ui.theme.AccentColorConfig
import io.github.antonldev.radiodroid3.utils.DevicePerformance
import io.github.antonldev.radiodroid3.alarm.RadioAlarmManager
import io.github.antonldev.radiodroid3.history.TrackHistoryRepository
import io.github.antonldev.radiodroid3.players.mpd.MPDClient
import io.github.antonldev.radiodroid3.proxy.ProxySettings
import io.github.antonldev.radiodroid3.recording.RecordingsManager
import io.github.antonldev.radiodroid3.station.live.metadata.TrackMetadataSearcher
import io.github.antonldev.radiodroid3.utils.TvChannelManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit

class RadioDroidApp : Application() {

    lateinit var historyManager: HistoryManager
        private set
    lateinit var favouriteManager: FavouriteManager
        private set
    lateinit var favouriteFolders: FavouriteFolders
        private set
    lateinit var recordingsManager: RecordingsManager
        private set
    lateinit var fallbackStationsManager: FallbackStationsManager
        private set
    lateinit var alarmManager: RadioAlarmManager
        private set
    private var tvChannelManager: TvChannelManager? = null

    lateinit var trackHistoryRepository: TrackHistoryRepository
        private set

    lateinit var mpdClient: MPDClient
        private set

    lateinit var castHandler: CastHandler
        private set

    lateinit var trackMetadataSearcher: TrackMetadataSearcher
        private set

    private lateinit var connectionPool: ConnectionPool
    lateinit var httpClient: OkHttpClient
        private set

    private var testsInterceptor: Interceptor? = null

    inner class UserAgentInterceptor(private val userAgent: String) : Interceptor {
        @Throws(IOException::class)
        override fun intercept(chain: Interceptor.Chain): Response {
            val originalRequest = chain.request()
            val requestWithUserAgent = originalRequest.newBuilder()
                .header("User-Agent", userAgent)
                .build()
            return chain.proceed(requestWithUserAgent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        DynamicColors.applyToActivitiesIfAvailable(
            this,
            DynamicColorsOptions.Builder()
                .setPrecondition { activity, _ -> AccentColorConfig.isSystemDynamic(activity) }
                .build()
        )

        GoogleProviderHelper.use(baseContext)

        connectionPool = ConnectionPool()

        rebuildHttpClient()

        // Configure Glide with custom OkHttp client
        Glide.get(this).registry.replace(
            GlideUrl::class.java,
            InputStream::class.java,
            OkHttpUrlLoader.Factory(newHttpClientForGlide())
        )
        if (DevicePerformance.isLowMemoryDevice(this)) {
            Glide.get(this).setMemoryCategory(MemoryCategory.LOW)
        }

        CountryCodeDictionary.instance.load(this)
        CountryFlagsLoader.instance

        historyManager = HistoryManager(this)
        favouriteManager = FavouriteManager(this)
        favouriteFolders = FavouriteFolders(this)
        fallbackStationsManager = FallbackStationsManager(this)
        recordingsManager = RecordingsManager(this)
        alarmManager = RadioAlarmManager(this)

        val uiModeManager = getSystemService(UI_MODE_SERVICE) as? UiModeManager
        if (uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) {
            val tvManager = TvChannelManager(this)
            tvChannelManager = tvManager
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
                favouriteManager.stationsFlow.drop(1).collect {
                    tvManager.publishStarred()
                }
            }
        }

        trackHistoryRepository = TrackHistoryRepository(this)
        mpdClient = MPDClient(this)
        castHandler = CastHandler()
        trackMetadataSearcher = TrackMetadataSearcher(httpClient)

        recordingsManager.updateRecordingsList()
    }

    fun setTestsInterceptor(testsInterceptor: Interceptor?) {
        this.testsInterceptor = testsInterceptor
    }

    fun rebuildHttpClient() {
        val builder = newHttpClient()
            .connectTimeout(HTTP_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(HTTP_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(HTTP_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .addInterceptor(UserAgentInterceptor("RadioDroid2/${BuildConfig.VERSION_NAME}"))

        httpClient = builder.build()
    }

    fun newHttpClient(): OkHttpClient.Builder {
        val builder = OkHttpClient.Builder().connectionPool(connectionPool)

        testsInterceptor?.let { builder.addInterceptor(it) }

        if (!setCurrentOkHttpProxy(builder)) {
            Toast.makeText(
                this,
                resources.getString(R.string.ignore_proxy_settings_invalid),
                Toast.LENGTH_SHORT
            ).show()
        }
        return Utils.enableTls12OnPreLollipop(builder)
    }

    fun newHttpClientWithoutProxy(): OkHttpClient.Builder {
        val builder = OkHttpClient.Builder().connectionPool(connectionPool)

        testsInterceptor?.let { builder.addInterceptor(it) }

        return Utils.enableTls12OnPreLollipop(builder)
    }

    fun setCurrentOkHttpProxy(builder: OkHttpClient.Builder): Boolean {
        val sharedPref = PreferenceManager.getDefaultSharedPreferences(this)
        val proxySettings = ProxySettings.fromPreferences(sharedPref)
        if (proxySettings != null) {
            return Utils.setOkHttpProxy(builder, proxySettings)
        }
        return true
    }

    private fun newHttpClientForGlide(): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .addInterceptor(UserAgentInterceptor("RadioDroid2/${BuildConfig.VERSION_NAME}"))

        testsInterceptor?.let { builder.addInterceptor(it) }

        setCurrentOkHttpProxy(builder)

        return builder.build()
    }

    companion object {
        private const val HTTP_TIMEOUT_SECONDS = 10L

        init {
            AppCompatDelegate.setCompatVectorFromResourcesEnabled(true)
        }
    }
}
