package io.github.antonldev.radiodroid3

import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.format.DateUtils
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.PreferenceManager
import io.github.antonldev.radiodroid3.ActivityMain.Companion.FRAGMENT_FROM_BACKSTACK
import io.github.antonldev.radiodroid3.database.StationDirectorySyncManager
import io.github.antonldev.radiodroid3.interfaces.IApplicationSelected
import io.github.antonldev.radiodroid3.players.ExternalPlayerHelper
import io.github.antonldev.radiodroid3.proxy.ProxySettingsDialog
import io.github.antonldev.radiodroid3.station.SearchViewModel
import io.github.antonldev.radiodroid3.station.live.metadata.lastfm.LfmApiKeyVerifier
import io.github.antonldev.radiodroid3.station.live.metadata.lastfm.LfmKeyStatusCache
import io.github.antonldev.radiodroid3.ui.components.showCustomizeTabsDialog
import io.github.antonldev.radiodroid3.ui.settings.LastFmUiState
import io.github.antonldev.radiodroid3.ui.settings.SettingsEnvironment
import io.github.antonldev.radiodroid3.ui.settings.SettingsRuntimeState
import io.github.antonldev.radiodroid3.ui.settings.SettingsScreen
import io.github.antonldev.radiodroid3.ui.settings.buildSettingsCategories
import io.github.antonldev.radiodroid3.ui.theme.RadioDroidTheme
import io.github.antonldev.radiodroid3.utils.BackupManager
import io.github.antonldev.radiodroid3.utils.UpdateChecker
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import okhttp3.Call

class FragmentSettings : Fragment(),
    SharedPreferences.OnSharedPreferenceChangeListener,
    IApplicationSelected {

    private var initialCategoryKey: String? = null
    private var categoryKey by mutableStateOf<String?>(null)
    private var highlightKey: String? by mutableStateOf(null)
    private var runtimeState by mutableStateOf(
        SettingsRuntimeState(
            externalPlayerLabel = "No compatible external audio player found",
            externalPlayerPackage = null,
            alarmAppPackage = "",
            syncSummary = "Not synced yet (using live API)",
            isBatteryOptimizationIgnored = false,
            lastFmState = LastFmUiState.Empty
        )
    )
    private val handler = Handler(Looper.getMainLooper())
    private var activeLastFmCall: Call? = null

    private val exportBackupLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            val ctx = context ?: return@registerForActivityResult
            if (uri == null) return@registerForActivityResult
            BackupManager.exportBackup(ctx, uri)
                .onSuccess { (favs, hist) ->
                    Toast.makeText(
                        ctx,
                        "Exported $favs favorites and $hist history stations",
                        Toast.LENGTH_LONG
                    ).show()
                }
                .onFailure { err ->
                    Toast.makeText(ctx, "Export failed: ${err.message}", Toast.LENGTH_LONG).show()
                }
        }

    private val importBackupLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val ctx = context ?: return@registerForActivityResult
            if (uri == null) return@registerForActivityResult
            BackupManager.importBackup(ctx, uri)
                .onSuccess { (favs, hist) ->
                    Toast.makeText(
                        ctx,
                        "Imported $favs favorites and $hist history stations",
                        Toast.LENGTH_LONG
                    ).show()
                }
                .onFailure { err ->
                    Toast.makeText(ctx, "Restore failed: ${err.message}", Toast.LENGTH_LONG).show()
                }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initialCategoryKey = arguments?.getString(ARG_CATEGORY_KEY)
            ?: arguments?.getString(LEGACY_PREFERENCE_ROOT)
        categoryKey = savedInstanceState?.getString(ARG_CATEGORY_KEY) ?: initialCategoryKey
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        categoryKey?.let { outState.putString(ARG_CATEGORY_KEY, it) }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val prefs = PreferenceManager.getDefaultSharedPreferences(ctx)
        val env = SettingsEnvironment(
            isTv = isRunningOnTV(),
            isPlayFlavor = BuildConfig.FLAVOR == "play",
            sdkInt = Build.VERSION.SDK_INT
        )
        return ComposeView(ctx).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                RadioDroidTheme {
                    BackHandler(enabled = categoryKey != null && initialCategoryKey == null) {
                        navigateBackToRoot()
                    }
                    SettingsScreen(
                        categoryKey = categoryKey,
                        highlightKey = highlightKey,
                        prefs = prefs,
                        environment = env,
                        runtimeState = runtimeState,
                        onOpenCategory = { key ->
                            categoryKey = key
                            highlightKey = null
                            refreshToolbar()
                        },
                        onActionClick = ::handleActionClick,
                        onRefreshLastFmKey = ::refreshLastFmKey,
                        onLastFmKeyChanged = ::handleLastFmKeyChanged
                    )
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        refreshToolbar()
        refreshRuntimeState()
        observeSyncProgress()
    }

    override fun onResume() {
        super.onResume()
        val ctx = context ?: return
        PreferenceManager.getDefaultSharedPreferences(ctx)
            .registerOnSharedPreferenceChangeListener(this)
        refreshToolbar()
        refreshRuntimeState()
    }

    override fun onPause() {
        activeLastFmCall?.cancel()
        activeLastFmCall = null
        context?.let {
            PreferenceManager.getDefaultSharedPreferences(it)
                .unregisterOnSharedPreferenceChangeListener(this)
        }
        super.onPause()
    }

    fun scrollToPreference(key: String) {
        highlightKey = key
    }

    private fun isToplevel(): Boolean = categoryKey == null || categoryKey == "pref_toplevel"

    private fun navigateBackToRoot() {
        categoryKey = null
        highlightKey = null
        refreshToolbar()
    }

    private fun refreshToolbar() {
        val activity = activity as? ActivityMain ?: return
        val myToolbar = activity.toolbar ?: return
        val categoryTitle = categoryKey?.let { key ->
            buildSettingsCategories(activity).firstOrNull { it.key == key }?.title
        }
        myToolbar.title = categoryTitle ?: getString(R.string.nav_item_settings)

        if (Utils.bottomNavigationEnabled(activity)) {
            val isTv = activity.isRunningOnTV
            if (isToplevel() && !isTv) {
                activity.supportActionBar?.setDisplayHomeAsUpEnabled(false)
                activity.supportActionBar?.setDisplayShowHomeEnabled(false)
                @Suppress("DEPRECATION")
                myToolbar.setNavigationOnClickListener { activity.onBackPressed() }
            } else {
                activity.supportActionBar?.setDisplayHomeAsUpEnabled(true)
                activity.supportActionBar?.setDisplayShowHomeEnabled(true)
                if (!isTv) {
                    myToolbar.setNavigationOnClickListener {
                        if (categoryKey != null && initialCategoryKey == null) {
                            navigateBackToRoot()
                        } else {
                            @Suppress("DEPRECATION")
                            activity.onBackPressed()
                        }
                    }
                }
            }
        }
    }

    private fun observeSyncProgress() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    StationDirectorySyncManager.isSyncing,
                    StationDirectorySyncManager.syncProgressCount
                ) { syncing, progress -> syncing to progress }
                    .collect { (syncing, progress) ->
                        runtimeState = runtimeState.copy(
                            syncSummary = formatDirectorySyncSummary(syncing, progress)
                        )
                    }
            }
        }
    }

    private fun refreshRuntimeState() {
        val ctx = context ?: return
        val prefs = PreferenceManager.getDefaultSharedPreferences(ctx)
        val externalPlayer = ExternalPlayerHelper.resolveOrPickDefaultPlayer(ctx)
        val batteryIgnored = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            isBatteryOptimizationIgnored(ctx)
        } else {
            false
        }
        val currentKey = prefs.getString("last_fm_api_key", "")?.trim().orEmpty()
        val lastFmState = when {
            currentKey.isEmpty() -> LastFmUiState.Empty
            else -> {
                val cached = LfmKeyStatusCache.load(prefs, currentKey)
                if (cached != null) {
                    LastFmUiState.from(cached)
                } else {
                    verifyLastFmApiKey(currentKey)
                    LastFmUiState.Checking
                }
            }
        }
        runtimeState = SettingsRuntimeState(
            externalPlayerLabel = externalPlayer?.label ?: "No compatible external audio player found",
            externalPlayerPackage = externalPlayer?.packageName,
            alarmAppPackage = prefs.getString("shareapp_package", "").orEmpty(),
            syncSummary = formatDirectorySyncSummary(
                StationDirectorySyncManager.isSyncing.value,
                StationDirectorySyncManager.syncProgressCount.value
            ),
            isBatteryOptimizationIgnored = batteryIgnored,
            lastFmState = lastFmState
        )
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun isBatteryOptimizationIgnored(ctx: Context): Boolean {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(ctx.packageName)
    }

    private fun formatDirectorySyncSummary(syncing: Boolean, progress: Int): String {
        val ctx = context ?: return ""
        val prefs = PreferenceManager.getDefaultSharedPreferences(ctx)
        val count = prefs.getInt(StationDirectorySyncManager.PREF_STATION_COUNT, 0)
        val lastMs = prefs.getLong(StationDirectorySyncManager.PREF_LAST_SYNC_MS, 0L)
        return when {
            syncing && count > 0 && progress > 0 -> {
                val pct = ((progress * PERCENT_MULTIPLIER) / count).coerceIn(0L, MAX_SYNC_PERCENT)
                "Syncing… $progress / $count ($pct%)"
            }
            syncing && progress > 0 -> "Syncing… $progress stations"
            syncing -> "Syncing…"
            count > 0 && lastMs > 0L -> {
                val rel = DateUtils.getRelativeTimeSpanString(
                    lastMs,
                    System.currentTimeMillis(),
                    DateUtils.MINUTE_IN_MILLIS
                )
                "$count stations • Updated $rel"
            }
            else -> "Not synced yet (using live API)"
        }
    }

    private fun handleActionClick(key: String) {
        val ctx = context ?: return
        if (handleMediaAndNetworkAction(ctx, key)) return
        when (key) {
            "customize_stations_tabs" -> showCustomizeTabsDialog(
                ctx,
                PreferenceManager.getDefaultSharedPreferences(ctx)
            ) {
                ViewModelProvider(requireActivity())[SearchViewModel::class.java].selectedTabIndex = -1
            }
            getString(R.string.key_ignore_battery_optimization) -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            }
            "backup_export" -> exportBackupLauncher.launch("radiodroid-backup.json")
            "backup_import" -> importBackupLauncher.launch(arrayOf("application/json", "*/*"))
            "show_statistics" -> openSimpleFragment(FragmentServerInfo(), R.string.settings_statistics)
            "check_for_updates" -> checkForAppUpdates()
            "show_about" -> openSimpleFragment(FragmentAbout(), R.string.settings_about)
        }
    }

    private fun handleMediaAndNetworkAction(ctx: Context, key: String): Boolean {
        when (key) {
            "external_player_package" -> {
                val picker = ApplicationSelectorDialog()
                picker.setCallback(object : IApplicationSelected {
                    override fun onAppSelected(packageName: String, activityName: String) {
                        context?.let { currentCtx ->
                            ExternalPlayerHelper.saveSelectedPlayer(currentCtx, packageName, activityName)
                            refreshRuntimeState()
                        }
                    }
                })
                picker.show(requireActivity().supportFragmentManager, "externalPlayerPicker")
            }
            "equalizer" -> launchEqualizer(ctx)
            "settings_proxy" -> {
                ProxySettingsDialog().apply { isCancelable = true }.show(parentFragmentManager, "")
            }
            "directory_sync_now" -> triggerDirectorySync(ctx)
            "mpd_servers_viewer" -> {
                val app = requireActivity().application as RadioDroidApp
                Utils.showMpdServersDialog(app, requireActivity().supportFragmentManager, null)
            }
            else -> return false
        }
        return true
    }

    private fun triggerDirectorySync(ctx: Context) {
        StationDirectorySyncManager.syncIfNeededAsync(ctx, force = true) { success, count ->
            activity?.runOnUiThread {
                if (isAdded) {
                    runtimeState = runtimeState.copy(
                        syncSummary = formatDirectorySyncSummary(false, count)
                    )
                    val msg = if (success) "Synced $count stations" else "Directory sync failed"
                    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun launchEqualizer(ctx: Context) {
        val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
        if (ctx.packageManager.resolveActivity(intent, 0) == null) {
            Toast.makeText(ctx, R.string.error_no_equalizer_found, Toast.LENGTH_SHORT).show()
        } else {
            intent.putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            @Suppress("DEPRECATION")
            startActivityForResult(intent, ActivityMain.LAUNCH_EQUALIZER_REQUEST)
        }
    }

    private fun openSimpleFragment(fragment: Fragment, titleRes: Int) {
        val activity = requireActivity() as ActivityMain
        activity.toolbar?.setTitle(titleRes)
        parentFragmentManager.beginTransaction()
            .replace(R.id.containerView, fragment)
            .addToBackStack(FRAGMENT_FROM_BACKSTACK.toString())
            .commit()
    }

    private fun refreshLastFmKey() {
        val ctx = context ?: return
        val prefs = PreferenceManager.getDefaultSharedPreferences(ctx)
        val key = prefs.getString("last_fm_api_key", "")?.trim().orEmpty()
        if (key.isEmpty()) {
            LfmKeyStatusCache.clear(prefs)
            runtimeState = runtimeState.copy(lastFmState = LastFmUiState.Empty)
        } else {
            verifyLastFmApiKey(key)
        }
    }

    private fun handleLastFmKeyChanged(newKey: String) {
        val ctx = context ?: return
        val prefs = PreferenceManager.getDefaultSharedPreferences(ctx)
        if (newKey.isEmpty()) {
            activeLastFmCall?.cancel()
            LfmKeyStatusCache.clear(prefs)
            runtimeState = runtimeState.copy(lastFmState = LastFmUiState.Empty)
        } else {
            verifyLastFmApiKey(newKey)
        }
    }

    private fun verifyLastFmApiKey(apiKey: String) {
        val app = activity?.application as? RadioDroidApp ?: return
        val prefs = PreferenceManager.getDefaultSharedPreferences(app)
        activeLastFmCall?.cancel()
        runtimeState = runtimeState.copy(lastFmState = LastFmUiState.Checking)
        activeLastFmCall = LfmApiKeyVerifier(app.httpClient).verifyAsync(apiKey) { result ->
            LfmKeyStatusCache.save(prefs, apiKey, result)
            handler.post {
                if (!isAdded) return@post
                runtimeState = runtimeState.copy(lastFmState = LastFmUiState.from(result))
            }
        }
    }

    private fun isRunningOnTV(): Boolean {
        val uiModeManager = requireActivity().getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
        return uiModeManager.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?) {
        if (BuildConfig.DEBUG) {
            Log.d("AAA", "changed key:$key")
        }
        if (key == "alarm_external" && sharedPreferences.getBoolean(key, false)) {
            val newFragment = ApplicationSelectorDialog()
            newFragment.setCallback(this)
            newFragment.show(requireActivity().supportFragmentManager, "appPicker")
        }
        if (key in setOf("theme_name", "accent_color", "circular_icons", "bottom_navigation")) {
            if (key == "circular_icons") {
                (requireActivity().application as RadioDroidApp).favouriteManager.updateShortcuts()
            }
            requireActivity().recreate()
        }
    }

    override fun onAppSelected(packageName: String, activityName: String) {
        val ctx = context ?: return
        PreferenceManager.getDefaultSharedPreferences(ctx).edit()
            .putString("shareapp_package", packageName)
            .putString("shareapp_activity", activityName)
            .apply()
        runtimeState = runtimeState.copy(alarmAppPackage = packageName)
    }

    private fun checkForAppUpdates() {
        val ctx = context ?: return
        val app = requireActivity().application as? RadioDroidApp ?: return
        Toast.makeText(ctx, "Checking for updates…", Toast.LENGTH_SHORT).show()
        viewLifecycleOwner.lifecycleScope.launch {
            val release = try {
                UpdateChecker.fetchLatestRelease(app.httpClient)
            } catch (_: Exception) {
                null
            }
            val currentCtx = context ?: return@launch
            if (release == null) {
                Toast.makeText(currentCtx, "Unable to check for updates", Toast.LENGTH_SHORT).show()
                return@launch
            }
            if (!UpdateChecker.isNewerVersion(release.tagName, BuildConfig.VERSION_NAME)) {
                Toast.makeText(
                    currentCtx,
                    "You are on the latest version (${BuildConfig.VERSION_NAME})",
                    Toast.LENGTH_SHORT
                ).show()
                return@launch
            }
            UpdateChecker.showUpdateDialog(currentCtx, release, showDontShowAgain = false)
        }
    }

    companion object {
        private const val ARG_CATEGORY_KEY = "category_key"
        private const val LEGACY_PREFERENCE_ROOT = "androidx.preference.PreferenceFragmentCompat.PREFERENCE_ROOT"
        private const val PERCENT_MULTIPLIER = 100L
        private const val MAX_SYNC_PERCENT = 99L

        @JvmStatic
        fun openNewSettingsSubFragment(activity: ActivityMain, key: String?): FragmentSettings {
            val f = FragmentSettings()
            val args = Bundle()
            args.putString(ARG_CATEGORY_KEY, key)
            f.arguments = args
            activity.supportFragmentManager.beginTransaction()
                .replace(R.id.containerView, f)
                .addToBackStack(FRAGMENT_FROM_BACKSTACK.toString())
                .commit()
            return f
        }
    }
}
