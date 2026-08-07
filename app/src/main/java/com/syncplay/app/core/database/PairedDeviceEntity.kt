package com.syncplay.app.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "paired_devices")
data class PairedDeviceEntity(
    @PrimaryKey val deviceAddress: String, // Wi-Fi Direct MAC or IP
    val deviceName: String,
    val btOutputLatencyMs: Long = 0L, // User-calibrated Bluetooth earbud offset
    val lastConnected: Long = System.currentTimeMillis(),
    val isTrusted: Boolean = true
)
