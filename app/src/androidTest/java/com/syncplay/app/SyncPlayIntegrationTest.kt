package com.syncplay.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.syncplay.app.sync.clock.ClockSyncManager
import com.syncplay.app.sync.coordinator.SyncCoordinator
import com.syncplay.app.sync.protocol.SyncMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyncPlayIntegrationTest {

    private lateinit var clockSyncManager: ClockSyncManager

    @Before
    fun setUp() {
        clockSyncManager = ClockSyncManager()
    }

    @Test
    fun testMonotonicClockOffsetAndRttExchange() {
        val t1 = 1_000_000_000L
        val t2 = 1_060_000_000L // Remote receive (60ms ahead)
        val t3 = 1_062_000_000L // Remote send
        val t4 = 1_022_000_000L // Local receive

        clockSyncManager.processSyncPong(t1, t2, t3, t4)

        val offsetMs = clockSyncManager.clockOffsetNano.value / 1_000_000L
        val rttMs = clockSyncManager.roundTripTimeNano.value / 1_000_000L

        assertEquals(50L, offsetMs)
        assertEquals(20L, rttMs)
        assertTrue(clockSyncManager.isSynchronized.value)
    }
}
