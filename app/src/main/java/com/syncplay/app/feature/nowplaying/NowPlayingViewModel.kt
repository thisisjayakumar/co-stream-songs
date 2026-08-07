package com.syncplay.app.feature.nowplaying

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncplay.app.core.media.PlaybackManager
import com.syncplay.app.core.media.PlaybackState
import com.syncplay.app.sync.coordinator.SyncCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class NowPlayingUiState(
    val playbackState: PlaybackState = PlaybackState(),
    val driftMs: Long = 0L
)

@HiltViewModel
class NowPlayingViewModel @Inject constructor(
    private val playbackManager: PlaybackManager,
    private val syncCoordinator: SyncCoordinator
) : ViewModel() {

    val uiState: StateFlow<NowPlayingUiState> = combine(
        playbackManager.playbackState,
        syncCoordinator.currentDriftMs
    ) { state, drift ->
        NowPlayingUiState(
            playbackState = state,
            driftMs = drift
        )
    }.stateIn(viewModelScope, SharingStarted.Lazily, NowPlayingUiState())

    fun togglePlayPause() {
        val state = playbackManager.playbackState.value
        timber.log.Timber.d("togglePlayPause() requested. isPlaying=${state.isPlaying}, track='${state.currentTrack?.title}'")
        if (state.isPlaying) {
            syncCoordinator.initiateSyncedPause()
        } else {
            val track = state.currentTrack
            if (track != null) {
                syncCoordinator.initiateSyncedPlay(track, state.positionMs)
            } else {
                timber.log.Timber.w("togglePlayPause() called but currentTrack is null! Triggering playbackManager.play()")
                playbackManager.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        timber.log.Timber.d("seekTo() requested: ${positionMs}ms")
        syncCoordinator.initiateSyncedSeek(positionMs)
    }
}
