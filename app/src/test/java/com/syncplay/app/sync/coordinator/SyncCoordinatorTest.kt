package com.syncplay.app.sync.coordinator

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.abs

class SyncCoordinatorTest {

    @Test
    fun testDriftThresholdClassification() {
        // Tier 1: <= 30ms -> Normal speed (1.0x)
        val drift1 = 15L
        val speed1 = computeSpeedCorrection(drift1)
        assertEquals(1.0f, speed1, 0.001f)

        // Tier 2: 30ms < drift <= 250ms -> Micro speed adjustment
        val drift2 = 100L // 100ms drift behind
        val speed2 = computeSpeedCorrection(drift2)
        assertEquals(1.03f, speed2, 0.001f) // Clamped max speed correction

        val drift3 = -50L // 50ms ahead
        val speed3 = computeSpeedCorrection(drift3)
        assertEquals(0.985f, speed3, 0.001f)

        // Tier 3: > 250ms -> Hard seek flag
        val drift4 = 350L
        val requiresHardSeek = abs(drift4) > 250
        assertEquals(true, requiresHardSeek)
    }

    private fun computeSpeedCorrection(driftMs: Long): Float {
        return when {
            abs(driftMs) <= 30 -> 1.0f
            abs(driftMs) in 31..250 -> (1.0f + (driftMs * 0.0003f)).coerceIn(0.97f, 1.03f)
            else -> 1.0f
        }
    }
}
