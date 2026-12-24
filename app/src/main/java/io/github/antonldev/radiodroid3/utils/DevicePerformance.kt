package io.github.antonldev.radiodroid3.utils

import android.app.ActivityManager
import android.content.Context
import androidx.preference.PreferenceManager

object DevicePerformance {
    const val LOW_MEMORY_THRESHOLD_BYTES = 3L * 1024 * 1024 * 1024
    const val PREF_VISUAL_QUALITY = "visual_quality_mode"
    const val PREF_SHIMMER_ENABLED = "ui_shimmer_enabled"
    const val PREF_FADE_ENABLED = "ui_fade_enabled"
    const val MODE_AUTO = "auto"
    const val MODE_SMOOTH = "smooth"
    const val MODE_FULL = "full"

    @Volatile
    private var cachedHardwareLowMemory: Boolean? = null

    fun isLowMemoryThresholdsMet(isLowRamDevice: Boolean, totalMemBytes: Long): Boolean =
        isLowRamDevice || (totalMemBytes in 1L..LOW_MEMORY_THRESHOLD_BYTES)

    fun isHardwareLowMemory(context: Context): Boolean {
        cachedHardwareLowMemory?.let { return it }
        val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val result = if (am == null) {
            false
        } else {
            val memInfo = ActivityManager.MemoryInfo()
            am.getMemoryInfo(memInfo)
            isLowMemoryThresholdsMet(am.isLowRamDevice, memInfo.totalMem)
        }
        cachedHardwareLowMemory = result
        return result
    }

    fun isLowMemoryDevice(context: Context): Boolean {
        val mode = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
            .getString(PREF_VISUAL_QUALITY, MODE_AUTO)
        return when (mode) {
            MODE_SMOOTH -> true
            MODE_FULL -> false
            else -> isHardwareLowMemory(context)
        }
    }

    fun isShimmerEnabled(context: Context): Boolean {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
        return if (prefs.contains(PREF_SHIMMER_ENABLED)) {
            prefs.getBoolean(PREF_SHIMMER_ENABLED, false)
        } else {
            !isLowMemoryDevice(context)
        }
    }

    fun isFadeEnabled(context: Context): Boolean =
        PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
            .getBoolean(PREF_FADE_ENABLED, true)

    fun applyQualityPreset(context: Context, mode: String?) {
        val shimmerDefault = when (mode) {
            MODE_FULL -> true
            MODE_SMOOTH -> false
            else -> !isHardwareLowMemory(context)
        }
        PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
            .edit()
            .putBoolean(PREF_SHIMMER_ENABLED, shimmerDefault)
            .putBoolean(PREF_FADE_ENABLED, true)
            .apply()
    }

    fun describeMode(context: Context, mode: String?): String = when (mode) {
        MODE_SMOOTH -> "Smooth (reduced shimmer & shadows)"
        MODE_FULL -> "Full quality (all shimmer & shadows)"
        else -> if (isHardwareLowMemory(context)) {
            "Auto (Smooth detected)"
        } else {
            "Auto (Full quality detected)"
        }
    }
}
