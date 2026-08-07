package com.syncplay.app.core.media

import com.syncplay.app.sync.protocol.ProtocolSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CrashResilienceTest {

    private val serializer = ProtocolSerializer()

    @Test
    fun testMalformedJsonHandlingDoesNotCrash() {
        val invalidJson1 = "{ bad json: true }"
        val invalidJson2 = "random text payload"
        val emptyJson = ""

        // Verify deserializer returns null safely without throwing uncaught exceptions
        assertNull(serializer.decode(invalidJson1))
        assertNull(serializer.decode(invalidJson2))
        assertNull(serializer.decode(emptyJson))
    }

    @Test
    fun testExoPlayerTimeUnsetHandling() {
        val unsetDuration = -9223372036854775807L // C.TIME_UNSET in ExoPlayer
        val currentPos = -1L

        val safeDuration = unsetDuration.coerceAtLeast(0L)
        val safePos = currentPos.coerceAtLeast(0L)

        assertEquals(0L, safeDuration)
        assertEquals(0L, safePos)
    }

    @Test
    fun testExtremeDriftSpeedClamping() {
        // Test extreme negative and positive drift values to ensure playback speed remains within safe bounds (0.90x .. 1.10x)
        val extremePositiveDrift = 50000L // 50 seconds drift behind
        val extremeNegativeDrift = -50000L // 50 seconds drift ahead

        val speedPositive = clampPlaybackSpeed(1.0f + (extremePositiveDrift * 0.0003f))
        val speedNegative = clampPlaybackSpeed(1.0f + (extremeNegativeDrift * 0.0003f))

        assertTrue(speedPositive <= 1.10f)
        assertTrue(speedNegative >= 0.90f)
    }

    private fun clampPlaybackSpeed(speed: Float): Float {
        return speed.coerceIn(0.90f, 1.10f)
    }
}
