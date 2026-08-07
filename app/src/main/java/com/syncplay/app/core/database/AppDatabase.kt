package com.syncplay.app.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        TrackEntity::class,
        PairedDeviceEntity::class,
        ChatMessageEntity::class,
        SessionHistoryEntity::class,
        SessionTrackHistoryEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun deviceDao(): DeviceDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun sessionHistoryDao(): SessionHistoryDao
}
