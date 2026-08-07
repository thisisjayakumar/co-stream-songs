package com.syncplay.app.core.media

import com.syncplay.app.core.database.TrackEntity

data class PlaybackState(
    val currentTrack: TrackEntity? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isPlaying: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val bufferedPositionMs: Long = 0L,
    val isSynced: Boolean = false,
    val driftMs: Long = 0L
)
