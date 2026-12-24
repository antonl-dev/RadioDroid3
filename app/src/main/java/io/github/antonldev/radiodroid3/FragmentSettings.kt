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
import io.github.antonldev.radiodroid3.ui.components.showMaterialEditTextPreferenceDialog
import io.github.antonldev.radiodroid3.ui.components.showMaterialListPreferenceDialog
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
            Utils.IconicsIcon(ctx, CommunityMaterial.Icon2.cmd_monitor)
        findPreference<Preference>("pref_category_startup")?.icon =
            Utils.IconicsIcon(ctx, GoogleMaterial.Icon.gmd_flight_takeoff)
        findPreference<Preference>("pref_category_interaction")?.icon =
            Utils.IconicsIcon(ctx, CommunityMaterial.Icon.cmd_gesture_tap)
        findPreference<Preference>("pref_category_player")?.icon =
            Utils.IconicsIcon(ctx, CommunityMaterial.Icon2.cmd_play)
        findPreference<Preference>("pref_category_alarm")?.icon =
            Utils.IconicsIcon(ctx, CommunityMaterial.Icon.cmd_clock_outline)
        findPreference<Preference>("pref_category_connectivity")?.icon =
            Utils.IconicsIcon(ctx, GoogleMaterial.Icon.gmd_import_export)
        findPreference<Preference>("pref_category_recordings")?.icon =
            Utils.IconicsIcon(ctx, CommunityMaterial.Icon2.cmd_record_rec)
        findPreference<Preference>("pref_category_mpd")?.icon =
            Utils.IconicsIcon(ctx, CommunityMaterial.Icon2.cmd_speaker_wireless)
        findPreference<Preference>("pref_category_other")?.icon =
            Utils.IconicsIcon(ctx, CommunityMaterial.Icon2.cmd_information_outline)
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
            null -> {
                refreshToplevelIcons()
                val searchPreference = findPreference<SearchPreference>("searchPreference")
                val config = searchPreference?.searchConfiguration
                config?.setActivity(activity as AppCompatActivity)
                config?.index(R.xml.preferences)
            }
            "pref_category_player" -> {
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
            "pref_category_connectivity" -> {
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
                    val prefs = preferenceManager.sharedPreferences
                    val count = prefs?.getInt(
                        io.github.antonldev.radiodroid3.database.StationDirectorySyncManager.PREF_STATION_COUNT,
                        0
                    ) ?: 0
                    val lastMs = prefs?.getLong(
                        io.github.antonldev.radiodroid3.database.StationDirectorySyncManager.PREF_LAST_SYNC_MS,
                        0L
                    ) ?: 0L
                    syncNowPref?.summary = if (syncing) {
                        if (count > 0 && progress > 0) {
                            val pct = ((progress * 100L) / count).coerceIn(0, 99)
                            "Syncing… $progress / $count ($pct%)"
                        } else if (progress > 0) {
                            "Syncing… $progress stations"
                        } else {
                            "Syncing…"
                        }
                    } else if (count > 0 && lastMs > 0L) {
                        val rel = android.text.format.DateUtils.getRelativeTimeSpanString(
                            lastMs,
                            System.currentTimeMillis(),
                            android.text.format.DateUtils.MINUTE_IN_MILLIS
                        )
                        "$count stations • Updated $rel"
                    } else {
                        "Not synced yet (using live API)"
                    }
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
            "pref_category_mpd" -> {
                findPreference<Preference>("mpd_servers_viewer")?.setOnPreferenceClickListener {
                    val radioDroidApp = requireActivity().application as RadioDroidApp
                    Utils.showMpdServersDialog(radioDroidApp, requireActivity().supportFragmentManager, null)
                    false
                }
            }
            "pref_category_other" -> {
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
            "pref_category_ui" -> {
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
        }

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
            val rawMessage = if (release.notes.isNotEmpty()) {
                "New version ${release.tagName} is available.\n\n${release.notes}"
            } else {
                "New version ${release.tagName} is available."
            }
            val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(currentCtx)
                .setTitle("Update available")
                .setMessage(SimpleMarkdown.toSpanned(rawMessage))
                .setPositiveButton("Open release") { _, _ ->
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)))
                }
                .setNegativeButton(R.string.action_cancel, null)
                .show()
            dialog.findViewById<TextView>(android.R.id.message)?.movementMethod =
                LinkMovementMethod.getInstance()
        }
    }

    companion object {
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
