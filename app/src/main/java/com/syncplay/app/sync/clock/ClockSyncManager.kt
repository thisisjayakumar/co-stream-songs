package com.syncplay.app.sync.clock

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class ClockSyncManager @Inject constructor() {

    private val _clockOffsetNano = MutableStateFlow(0L)
    val clockOffsetNano: StateFlow<Long> = _clockOffsetNano.asStateFlow()

    private val _roundTripTimeNano = MutableStateFlow(0L)
    val roundTripTimeNano: StateFlow<Long> = _roundTripTimeNano.asStateFlow()

    private val _isSynchronized = MutableStateFlow(false)
    val isSynchronized: StateFlow<Boolean> = _isSynchronized.asStateFlow()

    // Exponential Moving Average weight (alpha=0.3 gives good noise dampening)
    private val alpha = 0.3f
    private var sampleCount = 0

    /**
     * System.nanoTime() is monotonic, making it immune to system wall-clock / NTP adjustments.
     */
    fun getLocalMonotonicNano(): Long = System.nanoTime()

    /**
     * Converts local monotonic time to estimated remote device monotonic time.
     * remoteNano = localNano + clockOffset
     */
    fun localToRemoteNano(localNano: Long): Long {
        return localNano + _clockOffsetNano.value
    }

    /**
     * Converts remote device monotonic time to local monotonic time.
     * localNano = remoteNano - clockOffset
     */
    fun remoteToLocalNano(remoteNano: Long): Long {
        return remoteNano - _clockOffsetNano.value
    }

    /**
     * Process 4-timestamp NTP-style exchange packet:
     * t1: local send time
     * t2: remote receive time
     * t3: remote transmit time
     * t4: local receive time
     */
    fun processSyncPong(t1Nano: Long, t2Nano: Long, t3Nano: Long, t4Nano: Long) {
        val rtt = (t4Nano - t1Nano) - (t3Nano - t2Nano)
        val sampleOffset = ((t2Nano - t1Nano) + (t3Nano - t4Nano)) / 2

        // Reject obvious outlier spikes (e.g. RTT > 500ms)
        if (sampleCount > 5 && rtt > 500_000_000L) {
            Timber.w("Sync sample rejected: High RTT spike (${rtt / 1_000_000} ms)")
            return
        }

        if (sampleCount == 0) {
            _clockOffsetNano.value = sampleOffset
            _roundTripTimeNano.value = rtt
        } else {
            val prevOffset = _clockOffsetNano.value
            val prevRtt = _roundTripTimeNano.value
            _clockOffsetNano.value = (prevOffset + alpha * (sampleOffset - prevOffset)).toLong()
            _roundTripTimeNano.value = (prevRtt + alpha * (rtt - prevRtt)).toLong()
        }

        sampleCount++
        _isSynchronized.value = sampleCount >= 3

        Timber.d(
            "Clock sync sample #$sampleCount: Offset=${_clockOffsetNano.value / 1_000_000}ms, " +
                    "RTT=${_roundTripTimeNano.value / 1_000_000}ms (SampleOffset=${sampleOffset / 1_000_000}ms)"
        )
    }

    fun reset() {
        _clockOffsetNano.value = 0L
        _roundTripTimeNano.value = 0L
        _isSynchronized.value = false
        sampleCount = 0
    }
}
