package com.syncplay.app.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val contentUri: String,
    val hash: String, // MD5 or SHA256 for integrity verification across devices
    val fileSizeBytes: Long,
    val dateAdded: Long = System.currentTimeMillis()
)
