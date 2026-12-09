package io.github.antonldev.radiodroid3.utils

import android.app.ActivityManager
import android.content.Context

object DevicePerformance {
    const val LOW_MEMORY_THRESHOLD_BYTES = 3L * 1024 * 1024 * 1024

    @Volatile
    private var cachedIsLowMemory: Boolean? = null

    fun isLowMemoryThresholdsMet(isLowRamDevice: Boolean, totalMemBytes: Long): Boolean =
        isLowRamDevice || (totalMemBytes in 1L..LOW_MEMORY_THRESHOLD_BYTES)

    fun isLowMemoryDevice(context: Context): Boolean {
        cachedIsLowMemory?.let { return it }
        val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val result = if (am == null) {
            false
        } else {
            val memInfo = ActivityManager.MemoryInfo()
            am.getMemoryInfo(memInfo)
            isLowMemoryThresholdsMet(am.isLowRamDevice, memInfo.totalMem)
        }
        cachedIsLowMemory = result
        return result
    }
}
