package io.github.antonldev.radiodroid3.utils

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DevicePerformanceTest {

    @Test
    fun isLowMemoryThresholdsMet_detectsLowRamAndUpTo3GbDevices() {
        val twoGb = 2L * 1024 * 1024 * 1024
        val threeGb = 3L * 1024 * 1024 * 1024
        val fourGb = 4L * 1024 * 1024 * 1024

        assertTrue(DevicePerformance.isLowMemoryThresholdsMet(isLowRamDevice = true, totalMemBytes = fourGb))
        assertTrue(DevicePerformance.isLowMemoryThresholdsMet(isLowRamDevice = false, totalMemBytes = twoGb))
        assertTrue(DevicePerformance.isLowMemoryThresholdsMet(isLowRamDevice = false, totalMemBytes = threeGb))

        assertFalse(DevicePerformance.isLowMemoryThresholdsMet(isLowRamDevice = false, totalMemBytes = fourGb))
        assertFalse(DevicePerformance.isLowMemoryThresholdsMet(isLowRamDevice = false, totalMemBytes = 0L))
    }
}
