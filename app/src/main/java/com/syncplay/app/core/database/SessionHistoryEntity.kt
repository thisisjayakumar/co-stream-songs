package com.syncplay.app.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "session_history")
data class SessionHistoryEntity(
    @PrimaryKey val id: String,
    val sessionTitle: String,
    val hostName: String,
    val startTimeMs: Long,
    val endTimeMs: Long = 0L,
    val dateString: String // YYYY-MM-DD
)

@Entity(tableName = "session_tracks")
data class SessionTrackHistoryEntity(
    @PrimaryKey(autoGenerate = true) val autoId: Long = 0,
    val sessionId: String,
    val trackTitle: String,
    val artist: String,
    val playedTimeMs: Long
)

@Dao
interface SessionHistoryDao {
    @Query("SELECT * FROM session_history ORDER BY startTimeMs DESC")
    fun getAllSessions(): Flow<List<SessionHistoryEntity>>

    @Query("SELECT * FROM session_history WHERE dateString = :dateString ORDER BY startTimeMs DESC")
    fun getSessionsByDate(dateString: String): Flow<List<SessionHistoryEntity>>

    @Query("SELECT * FROM session_tracks WHERE sessionId = :sessionId ORDER BY playedTimeMs ASC")
    fun getTracksForSession(sessionId: String): Flow<List<SessionTrackHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: SessionHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessionTrack(track: SessionTrackHistoryEntity)

    @Query("UPDATE session_history SET endTimeMs = :endTimeMs WHERE id = :sessionId")
    suspend fun endSession(sessionId: String, endTimeMs: Long)
}
