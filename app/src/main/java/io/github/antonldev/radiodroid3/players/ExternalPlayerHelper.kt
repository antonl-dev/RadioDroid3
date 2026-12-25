package io.github.antonldev.radiodroid3.players

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import androidx.preference.PreferenceManager

data class ExternalPlayerApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val isRecommended: Boolean = false
)

object ExternalPlayerHelper {
    const val PREF_EXTERNAL_PACKAGE = "external_player_package"
    const val PREF_EXTERNAL_ACTIVITY = "external_player_activity"

    private val recommendedPackages = setOf(
        "org.videolan.vlc",
        "is.xyz.mpv",
        "com.maxmpz.audioplayer",
        "com.aimp.player",
        "in.krosbits.musicolet",
        "com.foobar2000.foobar2000",
        "com.mxtech.videoplayer.ad",
        "com.mxtech.videoplayer.pro",
        "org.xbmc.kodi",
        "app.symfonik.music.player",
        "com.rhmsoft.pulsar",
        "com.rhmsoft.pulsar.pro",
        "code.name.monkey.retromusic",
        "com.piyush.music",
        "org.oxygene.audioprobe"
    )

    private val excludedPackagePrefixes = listOf(
        "com.android.chrome",
        "com.chrome.",
        "org.mozilla.",
        "com.sec.android.app.sbrowser",
        "com.opera.",
        "com.brave.",
        "com.microsoft.emmx",
        "com.duckduckgo.",
        "com.UCMobile",
        "com.kiwibrowser",
        "com.vivaldi.browser",
        "com.android.htmlviewer",
        "com.google.android.apps.docs",
        "com.google.android.webview",
        "com.android.providers."
    )

    @JvmStatic
    fun queryViablePlayers(context: Context): List<ExternalPlayerApp> {
        val pm = context.packageManager
        val probeIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse("http://example.com/stream.mp3"), "audio/*")
        }
        val resolveInfos = pm.queryIntentActivities(probeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        val seenPackages = HashSet<String>()
        val result = ArrayList<ExternalPlayerApp>()

        for (info in resolveInfos) {
            toExternalPlayerApp(context, pm, info, seenPackages)?.let(result::add)
        }

        return result.sortedWith(
            compareByDescending<ExternalPlayerApp> { it.isRecommended }
                .thenBy { it.label.lowercase() }
        )
    }

    private fun toExternalPlayerApp(
        context: Context,
        pm: PackageManager,
        info: android.content.pm.ResolveInfo,
        seenPackages: MutableSet<String>
    ): ExternalPlayerApp? {
        val activityInfo = info.activityInfo
        val appInfo = activityInfo?.applicationInfo
        val pkg = appInfo?.packageName
        if (activityInfo == null || appInfo == null || pkg == null) return null

        val isAudioOrVideoCategory = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            (appInfo.category == ApplicationInfo.CATEGORY_AUDIO ||
                appInfo.category == ApplicationInfo.CATEGORY_VIDEO)
        val isEligible = pkg != context.packageName &&
            seenPackages.add(pkg) &&
            (isAudioOrVideoCategory || excludedPackagePrefixes.none { pkg.startsWith(it) })

        return if (isEligible) {
            val label = pm.getApplicationLabel(appInfo).toString().ifBlank { pkg }
            val recommended = pkg in recommendedPackages || isAudioOrVideoCategory
            ExternalPlayerApp(
                packageName = pkg,
                activityName = activityInfo.name,
                label = label,
                isRecommended = recommended
            )
        } else {
            null
        }
    }

    @JvmStatic
    fun resolveOrPickDefaultPlayer(context: Context): ExternalPlayerApp? {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val savedPkg = prefs.getString(PREF_EXTERNAL_PACKAGE, null)
        val savedAct = prefs.getString(PREF_EXTERNAL_ACTIVITY, null)
        val viable = queryViablePlayers(context)

        val savedMatch = if (!savedPkg.isNullOrEmpty()) {
            viable.firstOrNull {
                it.packageName == savedPkg && (savedAct.isNullOrEmpty() || it.activityName == savedAct)
            } ?: viable.firstOrNull { it.packageName == savedPkg }
        } else {
            null
        }
        if (savedMatch != null) return savedMatch

        val defaultPlayer = viable.firstOrNull()
        if (defaultPlayer != null) {
            saveSelectedPlayer(context, defaultPlayer.packageName, defaultPlayer.activityName)
        }
        return defaultPlayer
    }

    @JvmStatic
    fun saveSelectedPlayer(context: Context, packageName: String, activityName: String) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putString(PREF_EXTERNAL_PACKAGE, packageName)
            .putString(PREF_EXTERNAL_ACTIVITY, activityName)
            .apply()
    }

    @JvmStatic
    fun loadAppIcon(context: Context, packageName: String): Drawable? = try {
        context.packageManager.getApplicationIcon(packageName)
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    @JvmStatic
    fun launchStream(context: Context, url: String) {
        val player = resolveOrPickDefaultPlayer(context)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(url), "audio/*")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (player != null) {
                setClassName(player.packageName, player.activityName)
            }
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(url), "audio/*")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
    }
}
