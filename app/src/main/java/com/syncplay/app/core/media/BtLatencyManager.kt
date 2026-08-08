package com.syncplay.app.core.media

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BtLatencyManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /**
     * Estimates default hardware/codec latency based on current connected audio output device.
     * Bluetooth A2DP typically adds 160ms of audio buffer latency.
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
                        baseLatency = 160L // Standard baseline for Bluetooth A2DP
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
        return baseLatency
    }
}
