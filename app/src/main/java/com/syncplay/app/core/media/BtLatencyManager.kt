package com.syncplay.app.core.media

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BtLatencyManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _manualLatencyOffsetMs = MutableStateFlow(0L)
    val manualLatencyOffsetMs: StateFlow<Long> = _manualLatencyOffsetMs

    /**
     * Estimates default hardware/codec latency based on current connected audio output device.
     * Bluetooth A2DP typically adds 120-250ms of audio buffer latency.
     */
    fun getEstimatedOutputDeviceLatencyMs(): Long {
        var baseLatency = 0L
        try {
            val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            for (device in devices) {
                when (device.type) {
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    AudioDeviceInfo.TYPE_BLE_HEADSET,
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> {
                        baseLatency = 160L // Reasonable default baseline for A2DP
                        Timber.d("Bluetooth output device detected: ${device.productName}, applying baseline $baseLatency ms")
                    }
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                    AudioDeviceInfo.TYPE_USB_HEADSET -> {
                        baseLatency = 20L
                    }
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> {
                        baseLatency = 10L
                    }
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Error estimating audio output latency")
        }
        return baseLatency + _manualLatencyOffsetMs.value
    }

    fun setManualLatencyOffsetMs(offsetMs: Long) {
        _manualLatencyOffsetMs.value = offsetMs
        Timber.i("Manual BT latency calibration updated: ${offsetMs}ms")
    }
}
