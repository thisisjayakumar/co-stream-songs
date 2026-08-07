package com.syncplay.app.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "shared_queue")
data class QueueItem(
    @PrimaryKey val id: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val addedByDevice: String,
    val voteCount: Int = 0,
    val timestampAdded: Long = System.currentTimeMillis()
)
