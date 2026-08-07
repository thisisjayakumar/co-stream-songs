package com.syncplay.app.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DeviceDao {
    @Query("SELECT * FROM paired_devices ORDER BY lastConnected DESC")
    fun getAllPairedDevices(): Flow<List<PairedDeviceEntity>>

    @Query("SELECT * FROM paired_devices WHERE deviceAddress = :address LIMIT 1")
    suspend fun getDeviceByAddress(address: String): PairedDeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateDevice(device: PairedDeviceEntity)

    @Query("UPDATE paired_devices SET btOutputLatencyMs = :latencyMs WHERE deviceAddress = :address")
    suspend fun updateBtLatency(address: String, latencyMs: Long)
}
