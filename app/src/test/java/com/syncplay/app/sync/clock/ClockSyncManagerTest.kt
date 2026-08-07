package com.syncplay.app.sync.clock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ClockSyncManagerTest {

    private lateinit var clockSyncManager: ClockSyncManager

    @Before
    fun setUp() {
        clockSyncManager = ClockSyncManager()
    }

    @Test
    fun testNtpOffsetAndRttCalculation() {
        // Simulated scenario:
        // Remote clock is ahead by exactly 50ms (50,000,000 ns)
        // Network RTT is 10ms (10,000,000 ns) each way -> 20ms total
        val t1 = 1_000_000_000L                   // Local send
        val t2 = t1 + 50_000_000L + 10_000_000L   // Remote receive = 1,060,000,000
        val t3 = t2 + 2_000_000L                  // Remote send = 1,062,000,000
        val t4 = t1 + 20_000_000L + 2_000_000L    // Local receive = 1,022,000,000

        // Process 3 samples to achieve synchronized state threshold (sampleCount >= 3)
        for (i in 0 until 3) {
            clockSyncManager.processSyncPong(t1 + (i * 1000), t2 + (i * 1000), t3 + (i * 1000), t4 + (i * 1000))
        }

        val expectedOffsetMs = 50L
        val actualOffsetMs = clockSyncManager.clockOffsetNano.value / 1_000_000L

        assertEquals(expectedOffsetMs, actualOffsetMs)
        assertTrue(clockSyncManager.isSynchronized.value)
    }

    @Test
    fun testMonotonicTimeConversions() {
        val t1 = 100_000_000L
        val t2 = 150_000_000L
        val t3 = 152_000_000L
        val t4 = 104_000_000L

        clockSyncManager.processSyncPong(t1, t2, t3, t4)

        val localTime = 500_000_000L
        val remoteEstimated = clockSyncManager.localToRemoteNano(localTime)
        val convertedBackLocal = clockSyncManager.remoteToLocalNano(remoteEstimated)

        assertEquals(localTime, convertedBackLocal)
    }
}
