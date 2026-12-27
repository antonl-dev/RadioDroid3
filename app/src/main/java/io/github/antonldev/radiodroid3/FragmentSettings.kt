package io.github.antonldev.radiodroid3

import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.content.res.Configuration
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceScreen
import kotlinx.coroutines.launch
import com.bytehamster.lib.preferencesearch.SearchPreference
import com.mikepenz.iconics.typeface.library.community.material.CommunityMaterial
import com.mikepenz.iconics.typeface.library.googlematerial.GoogleMaterial
import io.github.antonldev.radiodroid3.ActivityMain.Companion.FRAGMENT_FROM_BACKSTACK
import io.github.antonldev.radiodroid3.interfaces.IApplicationSelected
import io.github.antonldev.radiodroid3.proxy.ProxySettingsDialog
import io.github.antonldev.radiodroid3.station.live.metadata.lastfm.KeyCheckResult
import io.github.antonldev.radiodroid3.station.live.metadata.lastfm.LfmApiKeyVerifier
import io.github.antonldev.radiodroid3.station.live.metadata.lastfm.LfmKeyStatusCache
import io.github.antonldev.radiodroid3.ui.components.showMaterialEditTextPreferenceDialog
import io.github.antonldev.radiodroid3.ui.components.showMaterialListPreferenceDialog
import io.github.antonldev.radiodroid3.views.LastFmApiKeyPreference
import okhttp3.Call
import io.github.antonldev.radiodroid3.utils.BackupManager
import io.github.antonldev.radiodroid3.utils.LocalCountryHelper
import android.text.method.LinkMovementMethod
import android.widget.TextView
import io.github.antonldev.radiodroid3.utils.DevicePerformance
import io.github.antonldev.radiodroid3.utils.SimpleMarkdown
import io.github.antonldev.radiodroid3.utils.UpdateChecker

class FragmentSettings : PreferenceFragmentCompat(),
    SharedPreferences.OnSharedPreferenceChangeListener,
    IApplicationSelected,
    PreferenceFragmentCompat.OnPreferenceStartScreenCallback {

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

    override fun onPreferenceStartScreen(
        preferenceFragmentCompat: PreferenceFragmentCompat,
        preferenceScreen: PreferenceScreen
    ): Boolean {
        openNewSettingsSubFragment(requireActivity() as ActivityMain, preferenceScreen.key)
        return true
    }

    override fun onDisplayPreferenceDialog(preference: Preference) {
        val ctx = context ?: return super.onDisplayPreferenceDialog(preference)
        when (preference) {
            is ListPreference -> showMaterialListPreferenceDialog(ctx, preference)
            is EditTextPreference -> showMaterialEditTextPreferenceDialog(ctx, preference)
            else -> super.onDisplayPreferenceDialog(preference)
        }
    }

    private fun isToplevel(): Boolean {
        return preferenceScreen == null || preferenceScreen.key == "pref_toplevel"
    }

    private fun refreshToplevelIcons() {
        val ctx = context ?: return
        val prefs = preferenceManager.sharedPreferences
        findPreference<Preference>("shareapp_package")?.summary = prefs?.getString("shareapp_package", "")
        findPreference<Preference>("pref_category_ui")?.icon =
            Utils.iconicsIcon(ctx, CommunityMaterial.Icon2.cmd_monitor)
        findPreference<Preference>("pref_category_startup")?.icon =
            Utils.iconicsIcon(ctx, GoogleMaterial.Icon.gmd_flight_takeoff)
        findPreference<Preference>("pref_category_interaction")?.icon =
            Utils.iconicsIcon(ctx, CommunityMaterial.Icon.cmd_gesture_tap)
        findPreference<Preference>("pref_category_player")?.icon =
            Utils.iconicsIcon(ctx, CommunityMaterial.Icon2.cmd_play)
        findPreference<Preference>("pref_category_alarm")?.icon =
            Utils.iconicsIcon(ctx, CommunityMaterial.Icon.cmd_clock_outline)
        findPreference<Preference>("pref_category_connectivity")?.icon =
            Utils.iconicsIcon(ctx, GoogleMaterial.Icon.gmd_import_export)
        findPreference<Preference>("pref_category_recordings")?.icon =
            Utils.iconicsIcon(ctx, CommunityMaterial.Icon2.cmd_record_rec)
        findPreference<Preference>("pref_category_mpd")?.icon =
            Utils.iconicsIcon(ctx, CommunityMaterial.Icon2.cmd_speaker_wireless)
        findPreference<Preference>("pref_category_other")?.icon =
            Utils.iconicsIcon(ctx, CommunityMaterial.Icon2.cmd_information_outline)
    }

    private fun refreshToolbar() {
        val activity = activity as? ActivityMain ?: return
        val myToolbar = activity.toolbar

        if (myToolbar == null || preferenceScreen == null) return

        myToolbar.title = preferenceScreen.title

        if (Utils.bottomNavigationEnabled(activity)) {
            // On Android TV, always keep the home button enabled for drawer access
            val isTV = activity.isRunningOnTV

            if (isToplevel() && !isTV) {
                activity.supportActionBar?.setDisplayHomeAsUpEnabled(false)
                activity.supportActionBar?.setDisplayShowHomeEnabled(false)
                @Suppress("DEPRECATION")
                myToolbar.setNavigationOnClickListener { activity.onBackPressed() }
            } else {
                activity.supportActionBar?.setDisplayHomeAsUpEnabled(true)
                activity.supportActionBar?.setDisplayShowHomeEnabled(true)

                // On Android TV, don't override the navigation click listener
                // Let the default drawer toggle behavior handle it
                if (!isTV) {
                    @Suppress("DEPRECATION")
                    myToolbar.setNavigationOnClickListener { activity.onBackPressed() }
                }
                // For TV, the ActivityMain's ActionBarDrawerToggle will handle navigation clicks
            }
        }
    }

    override fun onCreatePreferences(bundle: Bundle?, s: String?) {
        setPreferencesFromResource(R.xml.preferences, s)
        refreshToolbar()
        when (s) {
            null -> setupRootPreferences()
            "pref_category_player" -> setupPlayerPreferences()
            "pref_category_connectivity" -> setupConnectivityPreferences()
            "pref_category_mpd" -> setupMpdPreferences()
            "pref_category_other" -> setupOtherPreferences()
            "pref_category_ui" -> setupUiPreferences()
        }
        setupBatteryAndBackupPreferences()
    }

    private fun setupRootPreferences() {
        refreshToplevelIcons()
        val searchPreference = findPreference<SearchPreference>("searchPreference")
        val config = searchPreference?.searchConfiguration
        config?.setActivity(activity as AppCompatActivity)
        config?.index(R.xml.preferences)
    }

    private fun setupPlayerPreferences() {
        val externalPref = findPreference<Preference>("external_player_package")
        val refreshExternalPref: () -> Unit = {
            val ctx = context
            if (ctx != null && externalPref != null) {
                val selected = io.github.antonldev.radiodroid3.players.ExternalPlayerHelper
                    .resolveOrPickDefaultPlayer(ctx)
                if (selected != null) {
                    externalPref.summary = selected.label
                    externalPref.icon = io.github.antonldev.radiodroid3.players.ExternalPlayerHelper
                        .loadAppIcon(ctx, selected.packageName)
                } else {
                    externalPref.summary = "No compatible external audio player found"
                    externalPref.icon = null
                }
            }
        }
        refreshExternalPref()
        externalPref?.setOnPreferenceClickListener {
            val picker = ApplicationSelectorDialog()
            picker.setCallback(object : IApplicationSelected {
                override fun onAppSelected(packageName: String, activityName: String) {
                    context?.let { ctx ->
                        io.github.antonldev.radiodroid3.players.ExternalPlayerHelper
                            .saveSelectedPlayer(ctx, packageName, activityName)
                        refreshExternalPref()
                    }
                }
            })
            picker.show(requireActivity().supportFragmentManager, "externalPlayerPicker")
            true
        }

        findPreference<Preference>("equalizer")?.setOnPreferenceClickListener {
            val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
            val ctx = requireContext()
            if (ctx.packageManager.resolveActivity(intent, 0) == null) {
                Toast.makeText(ctx, R.string.error_no_equalizer_found, Toast.LENGTH_SHORT).show()
            } else {
                intent.putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                @Suppress("DEPRECATION")
                startActivityForResult(intent, ActivityMain.LAUNCH_EQUALIZER_REQUEST)
            }
            false
        }
    }

    private fun setupConnectivityPreferences() {
        findPreference<Preference>("settings_proxy")?.setOnPreferenceClickListener {
            val proxySettingsDialog = ProxySettingsDialog()
            proxySettingsDialog.isCancelable = true
            proxySettingsDialog.show(parentFragmentManager, "")
            false
        }

        // Hide Radio Browser server check preference on API <= 24
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.N) {
            findPreference<Preference>("settings_check_radio_browser_server")?.isVisible = false
        }

        val syncNowPref = findPreference<Preference>("directory_sync_now")
        val updateSyncSummary: (Boolean, Int) -> Unit = { syncing, progress ->
            syncNowPref?.summary = formatDirectorySyncSummary(syncing, progress)
        }
        updateSyncSummary(
            io.github.antonldev.radiodroid3.database.StationDirectorySyncManager.isSyncing.value,
            io.github.antonldev.radiodroid3.database.StationDirectorySyncManager.syncProgressCount.value
        )
        lifecycleScope.launch {
            repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                kotlinx.coroutines.flow.combine(
                    io.github.antonldev.radiodroid3.database.StationDirectorySyncManager.isSyncing,
                    io.github.antonldev.radiodroid3.database.StationDirectorySyncManager.syncProgressCount
                ) { syncing, progress -> syncing to progress }
                    .collect { (syncing, progress) ->
                        updateSyncSummary(syncing, progress)
                    }
            }
        }
        syncNowPref?.setOnPreferenceClickListener {
            val ctx = context ?: return@setOnPreferenceClickListener true
            io.github.antonldev.radiodroid3.database.StationDirectorySyncManager.syncIfNeededAsync(
                context = ctx,
                force = true
            ) { success, count ->
                activity?.runOnUiThread {
                    if (isAdded) {
                        updateSyncSummary(false, count)
                        val msg = if (success) "Synced $count stations" else "Directory sync failed"
                        android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
            true
        }
    }

    private fun formatDirectorySyncSummary(syncing: Boolean, progress: Int): String {
        val prefs = preferenceManager.sharedPreferences
        val count = prefs?.getInt(
            io.github.antonldev.radiodroid3.database.StationDirectorySyncManager.PREF_STATION_COUNT,
            0
        ) ?: 0
        val lastMs = prefs?.getLong(
            io.github.antonldev.radiodroid3.database.StationDirectorySyncManager.PREF_LAST_SYNC_MS,
            0L
        ) ?: 0L
        return when {
            syncing && count > 0 && progress > 0 -> {
                val pct = ((progress * PERCENT_MULTIPLIER) / count).coerceIn(0L, MAX_SYNC_PERCENT)
                "Syncing… $progress / $count ($pct%)"
            }
            syncing && progress > 0 -> "Syncing… $progress stations"
            syncing -> "Syncing…"
            count > 0 && lastMs > 0L -> {
                val rel = android.text.format.DateUtils.getRelativeTimeSpanString(
                    lastMs,
                    System.currentTimeMillis(),
                    android.text.format.DateUtils.MINUTE_IN_MILLIS
                )
                "$count stations • Updated $rel"
            }
            else -> "Not synced yet (using live API)"
        }
    }

    private fun setupMpdPreferences() {
        findPreference<Preference>("mpd_servers_viewer")?.setOnPreferenceClickListener {
            val radioDroidApp = requireActivity().application as RadioDroidApp
            Utils.showMpdServersDialog(radioDroidApp, requireActivity().supportFragmentManager, null)
            false
        }
    }

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var activeLastFmCall: Call? = null

    private fun setupOtherPreferences() {
        setupLastFmApiKeyPreference()
        findPreference<Preference>("show_statistics")?.setOnPreferenceClickListener {
            (requireActivity() as ActivityMain).toolbar?.setTitle(R.string.settings_statistics)
            val f = FragmentServerInfo()
            parentFragmentManager.beginTransaction()
                .replace(R.id.containerView, f)
                .addToBackStack(FRAGMENT_FROM_BACKSTACK.toString())
                .commit()
            false
        }

        findPreference<Preference>("check_for_updates")?.apply {
            isVisible = BuildConfig.FLAVOR != "play"
            setOnPreferenceClickListener {
                checkForAppUpdates()
                true
            }
        }

        findPreference<Preference>("show_about")?.setOnPreferenceClickListener {
            (requireActivity() as ActivityMain).toolbar?.setTitle(R.string.settings_about)
            val f = FragmentAbout()
            parentFragmentManager.beginTransaction()
                .replace(R.id.containerView, f)
                .addToBackStack(FRAGMENT_FROM_BACKSTACK.toString())
                .commit()
            false
        }
    }

    private fun setupLastFmApiKeyPreference() {
        val pref = findPreference<LastFmApiKeyPreference>("last_fm_api_key") ?: return
        val prefs = preferenceManager.sharedPreferences ?: return
        val currentKey = prefs.getString("last_fm_api_key", "")?.trim().orEmpty()

        if (currentKey.isEmpty()) {
            pref.verificationState = LastFmApiKeyPreference.VerificationState.Empty
        } else {
            val cached = LfmKeyStatusCache.load(prefs, currentKey)
            if (cached != null) {
                pref.verificationState = cached.toVerificationState()
            } else {
                verifyLastFmApiKey(pref, currentKey)
            }
        }

        pref.onRefreshClick = {
            val keyToCheck = preferenceManager.sharedPreferences
                ?.getString("last_fm_api_key", "")?.trim().orEmpty()
            if (keyToCheck.isEmpty()) {
                LfmKeyStatusCache.clear(prefs)
                pref.verificationState = LastFmApiKeyPreference.VerificationState.Empty
            } else {
                verifyLastFmApiKey(pref, keyToCheck)
            }
        }

        pref.setOnPreferenceChangeListener { _, newValue ->
            val newKey = (newValue as? String)?.trim().orEmpty()
            if (newKey.isEmpty()) {
                activeLastFmCall?.cancel()
                LfmKeyStatusCache.clear(prefs)
                pref.verificationState = LastFmApiKeyPreference.VerificationState.Empty
            } else {
                verifyLastFmApiKey(pref, newKey)
            }
            true
        }
    }

    private fun verifyLastFmApiKey(pref: LastFmApiKeyPreference, apiKey: String) {
        val app = requireActivity().application as? RadioDroidApp ?: return
        val prefs = preferenceManager.sharedPreferences ?: return
        activeLastFmCall?.cancel()
        pref.verificationState = LastFmApiKeyPreference.VerificationState.Checking
        activeLastFmCall = LfmApiKeyVerifier(app.httpClient).verifyAsync(apiKey) { result ->
            LfmKeyStatusCache.save(prefs, apiKey, result)
            handler.post {
                if (!isAdded) return@post
                pref.verificationState = result.toVerificationState()
            }
        }
    }

    private fun KeyCheckResult.toVerificationState(): LastFmApiKeyPreference.VerificationState =
        when (this) {
            KeyCheckResult.Valid -> LastFmApiKeyPreference.VerificationState.Valid
            is KeyCheckResult.Invalid -> LastFmApiKeyPreference.VerificationState.Error(message)
            is KeyCheckResult.NetworkError -> LastFmApiKeyPreference.VerificationState.Error(message)
        }

    private fun setupUiPreferences() {
        if (isRunningOnTV()) {
            findPreference<Preference>("bottom_navigation")?.isVisible = false
        }
        findPreference<ListPreference>(LocalCountryHelper.PREF_KEY)?.let { countryPref ->
            val (entries, values) = LocalCountryHelper.buildCountryOptions()
            countryPref.entries = entries
            countryPref.entryValues = values
            if (countryPref.value == null) {
                countryPref.value = LocalCountryHelper.VALUE_AUTO
            }
        }
        val shimmerPref =
            findPreference<androidx.preference.CheckBoxPreference>(DevicePerformance.PREF_SHIMMER_ENABLED)
        val fadePref =
            findPreference<androidx.preference.CheckBoxPreference>(DevicePerformance.PREF_FADE_ENABLED)
        context?.let { ctx ->
            shimmerPref?.isChecked = DevicePerformance.isShimmerEnabled(ctx)
            fadePref?.isChecked = DevicePerformance.isFadeEnabled(ctx)
        }
        findPreference<ListPreference>(DevicePerformance.PREF_VISUAL_QUALITY)?.let { qualityPref ->
            val ctx = context ?: return@let
            val autoLabel = if (DevicePerformance.isHardwareLowMemory(ctx)) {
                "Auto (Smooth detected)"
            } else {
                "Auto (Full quality detected)"
            }
            qualityPref.entries = arrayOf(autoLabel, "Smooth", "Full quality")
            qualityPref.entryValues = arrayOf(
                DevicePerformance.MODE_AUTO,
                DevicePerformance.MODE_SMOOTH,
                DevicePerformance.MODE_FULL
            )
            if (qualityPref.value == null) {
                qualityPref.value = DevicePerformance.MODE_AUTO
            }
            qualityPref.summary = DevicePerformance.describeMode(ctx, qualityPref.value)
            qualityPref.setOnPreferenceChangeListener { pref, newValue ->
                val mode = newValue as? String
                pref.summary = DevicePerformance.describeMode(ctx, mode)
                DevicePerformance.applyQualityPreset(ctx, mode)
                shimmerPref?.isChecked = DevicePerformance.isShimmerEnabled(ctx)
                fadePref?.isChecked = DevicePerformance.isFadeEnabled(ctx)
                true
            }
        }
        findPreference<Preference>("customize_stations_tabs")?.setOnPreferenceClickListener {
            val ctx = context ?: return@setOnPreferenceClickListener true
            val prefs = preferenceManager.sharedPreferences ?: return@setOnPreferenceClickListener true
            io.github.antonldev.radiodroid3.ui.components.showCustomizeTabsDialog(ctx, prefs) {
                val searchVm = androidx.lifecycle.ViewModelProvider(requireActivity())[
                    io.github.antonldev.radiodroid3.station.SearchViewModel::class.java
                ]
                searchVm.selectedTabIndex = -1
            }
            true
        }
    }

    private fun setupBatteryAndBackupPreferences() {
        val batPref = preferenceScreen?.findPreference<Preference>(getString(R.string.key_ignore_battery_optimization))
        if (batPref != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                updateBatteryPrefDescription(batPref)
                batPref.setOnPreferenceClickListener {
                    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    startActivity(intent)
                    updateBatteryPrefDescription(batPref)
                    true
                }
            } else {
                batPref.parent?.removePreference(batPref)
            }
        }

        findPreference<Preference>("backup_export")?.setOnPreferenceClickListener {
            exportBackupLauncher.launch("radiodroid-backup.json")
            true
        }
        findPreference<Preference>("backup_import")?.setOnPreferenceClickListener {
            importBackupLauncher.launch(arrayOf("application/json", "*/*"))
            true
        }
    }

    private fun isRunningOnTV(): Boolean {
        val uiModeManager = requireActivity().getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
        return uiModeManager.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    }

    override fun onResume() {
        super.onResume()
        preferenceManager.sharedPreferences?.registerOnSharedPreferenceChangeListener(this)

        refreshToolbar()

        if (isToplevel()) {
            refreshToplevelIcons()
        }

        findPreference<Preference>("shareapp_package")?.summary =
            preferenceManager.sharedPreferences?.getString("shareapp_package", "")

        val batPref = preferenceScreen?.findPreference<Preference>(getString(R.string.key_ignore_battery_optimization))
        if (batPref != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            updateBatteryPrefDescription(batPref)
        }
    }

    override fun onPause() {
        activeLastFmCall?.cancel()
        activeLastFmCall = null
        preferenceManager.sharedPreferences?.unregisterOnSharedPreferenceChangeListener(this)
        super.onPause()
    }

    @RequiresApi(23)
    private fun updateBatteryPrefDescription(batPref: Preference) {
        val ctx = requireContext()
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        if (pm.isIgnoringBatteryOptimizations(ctx.packageName)) {
            batPref.setSummary(R.string.settings_ignore_battery_optimization_summary_on)
        } else {
            batPref.setSummary(R.string.settings_ignore_battery_optimization_summary_off)
        }
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?) {
        if (BuildConfig.DEBUG) {
            Log.d("AAA", "changed key:$key")
        }
        if (key == "alarm_external") {
            val active = sharedPreferences.getBoolean(key, false)
            if (active) {
                val newFragment = ApplicationSelectorDialog()
                newFragment.setCallback(this)
                newFragment.show(requireActivity().supportFragmentManager, "appPicker")
            }
        }
        if (key in setOf("theme_name", "accent_color", "circular_icons", "bottom_navigation")) {
            if (key == "circular_icons") {
                (requireActivity().application as RadioDroidApp).favouriteManager.updateShortcuts()
            }
            requireActivity().recreate()
        }
    }

    override fun onAppSelected(packageName: String, activityName: String) {
        if (BuildConfig.DEBUG) {
            Log.d("SEL", "selected:$packageName/$activityName")
        }
        preferenceManager.sharedPreferences?.edit()?.apply {
            putString("shareapp_package", packageName)
            putString("shareapp_activity", activityName)
            apply()
        }

        findPreference<Preference>("shareapp_package")?.summary = packageName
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
        private const val PERCENT_MULTIPLIER = 100L
        private const val MAX_SYNC_PERCENT = 99L

        @JvmStatic
        fun openNewSettingsSubFragment(activity: ActivityMain, key: String?): FragmentSettings {
            val f = FragmentSettings()
            val args = Bundle()
            args.putString(ARG_PREFERENCE_ROOT, key)
            f.arguments = args
            val fragmentTransaction = activity.supportFragmentManager.beginTransaction()
            fragmentTransaction.replace(R.id.containerView, f)
                .addToBackStack(FRAGMENT_FROM_BACKSTACK.toString())
                .commit()
            return f
        }
    }
}
