package com.syncplay.app.feature.nowplaying

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncplay.app.core.database.TrackEntity
import com.syncplay.app.core.media.PlaybackManager
import com.syncplay.app.core.media.PlaybackState
import com.syncplay.app.feature.library.MusicLibraryRepository
import com.syncplay.app.sync.coordinator.SyncCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

data class NowPlayingUiState(
    val playbackState: PlaybackState = PlaybackState(),
    val driftMs: Long = 0L
)

@HiltViewModel
class NowPlayingViewModel @Inject constructor(
    private val playbackManager: PlaybackManager,
    private val syncCoordinator: SyncCoordinator,
    private val repository: MusicLibraryRepository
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
        Timber.d("togglePlayPause() requested. isPlaying=${state.isPlaying}, track='${state.currentTrack?.title}'")
        if (state.isPlaying) {
            syncCoordinator.initiateSyncedPause()
        } else {
            val track = state.currentTrack
            if (track != null) {
                syncCoordinator.initiateSyncedPlay(track, state.positionMs)
            } else {
                Timber.w("togglePlayPause() called but currentTrack is null! Triggering playbackManager.play()")
                playbackManager.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        Timber.d("seekTo() requested: ${positionMs}ms")
        syncCoordinator.initiateSyncedSeek(positionMs)
    }

    fun playNextTrack() {
        viewModelScope.launch {
            val tracks = repository.tracks.firstOrNull() ?: emptyList()
            if (tracks.isEmpty()) return@launch

            val currentTrack = playbackManager.playbackState.value.currentTrack
            val currentIndex = tracks.indexOfFirst { it.id == currentTrack?.id }

            val nextIndex = if (currentIndex == -1 || currentIndex >= tracks.size - 1) {
                0
            } else {
                currentIndex + 1
            }

            val nextTrack = tracks[nextIndex]
            Timber.i("Skipping to NEXT track: ${nextTrack.title}")
            syncCoordinator.initiateSyncedPlay(nextTrack, 0L)
        }
    }

    fun playPreviousTrack() {
        viewModelScope.launch {
            val currentPos = playbackManager.playbackState.value.positionMs
            if (currentPos > 3000L) {
                Timber.i("Seeking to start of current track (pos > 3s)")
                syncCoordinator.initiateSyncedSeek(0L)
                return@launch
            }

            val tracks = repository.tracks.firstOrNull() ?: emptyList()
            if (tracks.isEmpty()) return@launch

            val currentTrack = playbackManager.playbackState.value.currentTrack
            val currentIndex = tracks.indexOfFirst { it.id == currentTrack?.id }

            val prevIndex = if (currentIndex <= 0) {
                tracks.size - 1
            } else {
                currentIndex - 1
            }

            val prevTrack = tracks[prevIndex]
            Timber.i("Skipping to PREVIOUS track: ${prevTrack.title}")
            syncCoordinator.initiateSyncedPlay(prevTrack, 0L)
        }
    }
}
