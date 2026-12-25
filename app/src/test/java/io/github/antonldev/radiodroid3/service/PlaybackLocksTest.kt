package io.github.antonldev.radiodroid3.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlaybackLocksTest {

    private class FakeLock : PlaybackLocks.Lock {
        var acquisitions = 0
        override var isHeld = false
        override fun acquire() {
            acquisitions++
            isHeld = true
        }

        override fun release() {
            isHeld = false
        }
    }

    private val wakeLocks = mutableListOf<FakeLock>()
    private val wifiLocks = mutableListOf<FakeLock>()

    private fun locks(hasWifi: Boolean = true) = PlaybackLocks(
        newWakeLock = { FakeLock().also { wakeLocks.add(it) } },
        newWifiLock = { if (hasWifi) FakeLock().also { wifiLocks.add(it) } else null }
    )

    @Test
    fun acquire_holdsTheWakeAndWifiLocks() {
        locks().acquire()

        assertTrue(wakeLocks.single().isHeld)
        assertTrue(wifiLocks.single().isHeld)
    }

    @Test
    fun acquire_whileHeld_reusesTheLocks() {
        val locks = locks()

        locks.acquire()
        locks.acquire()

        assertEquals(1, wakeLocks.single().acquisitions)
        assertEquals(1, wifiLocks.single().acquisitions)
    }

    @Test
    fun release_letsGoOfBothLocks_andTheNextAcquireStartsFresh() {
        val locks = locks()
        locks.acquire()

        locks.release()
        assertFalse(wakeLocks[0].isHeld)
        assertFalse(wifiLocks[0].isHeld)

        locks.acquire()
        assertEquals(2, wakeLocks.size)
        assertTrue(wakeLocks[1].isHeld)
    }

    @Test
    fun withoutWifi_onlyTheWakeLockIsHeld() {
        val locks = locks(hasWifi = false)

        locks.acquire()
        locks.release()

        assertEquals(1, wakeLocks.single().acquisitions)
        assertTrue(wifiLocks.isEmpty())
    }

    @Test
    fun release_beforeAcquire_doesNothing() {
        locks().release()

        assertTrue(wakeLocks.isEmpty())
    }
}
