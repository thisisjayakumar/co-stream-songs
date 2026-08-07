package com.syncplay.app.feature.nowplaying

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncplay.app.core.media.PlaybackManager
import com.syncplay.app.core.media.PlaybackState
import com.syncplay.app.core.session.AppMode
import com.syncplay.app.feature.library.MusicLibraryRepository
import com.syncplay.app.feature.queue.QueueCoordinator
import com.syncplay.app.sync.connection.ConnectionManager
import com.syncplay.app.sync.connection.ConnectionState
import com.syncplay.app.sync.coordinator.SyncCoordinator
import com.syncplay.app.sync.protocol.SyncMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

data class NowPlayingUiState(
    val playbackState: PlaybackState = PlaybackState(),
    val driftMs: Long = 0L,
    val isGuest: Boolean = false,
    val hostDeviceName: String = "",
    val appMode: AppMode = AppMode.LOCAL,
    val activeSessionTitle: String? = null
)

@HiltViewModel
class NowPlayingViewModel @Inject constructor(
    private val playbackManager: PlaybackManager,
    private val syncCoordinator: SyncCoordinator,
    private val repository: MusicLibraryRepository,
    private val connectionManager: ConnectionManager,
    private val queueCoordinator: QueueCoordinator
) : ViewModel() {

    private val _showSessionPrompt = MutableStateFlow(false)
    val showSessionPrompt: StateFlow<Boolean> = _showSessionPrompt.asStateFlow()

    val uiState: StateFlow<NowPlayingUiState> = combine(
        playbackManager.playbackState,
        syncCoordinator.currentDriftMs,
        connectionManager.connectionState,
        queueCoordinator.appMode,
        queueCoordinator.currentSessionTitle
    ) { state, drift, connState, mode, sessionTitle ->
        val isGuestDevice = connState is ConnectionState.ConnectedGuest
        val hostName = when (connState) {
            is ConnectionState.ConnectedGuest -> connState.hostName
            else -> ""
        }
        NowPlayingUiState(
            playbackState = state,
            driftMs = drift,
            isGuest = isGuestDevice,
            hostDeviceName = hostName,
            appMode = mode,
            activeSessionTitle = sessionTitle
        )
    }.stateIn(viewModelScope, SharingStarted.Lazily, NowPlayingUiState())

    fun setAppMode(mode: AppMode) {
        queueCoordinator.setAppMode(mode)
    }

    fun togglePlayPause() {
        if (uiState.value.isGuest) {
            Timber.w("Guest attempted to toggle play/pause - action locked by Host.")
            return
        }
        val currentAppMode = uiState.value.appMode
        if (currentAppMode == AppMode.P2P_GROUP && queueCoordinator.activeSession.value == null) {
            _showSessionPrompt.value = true
            Timber.i("Playback in P2P mode requires active session. Showing session creation prompt...")
            return
        }

        val state = playbackManager.playbackState.value
        Timber.d("togglePlayPause() requested. isPlaying=${state.isPlaying}, track='${state.currentTrack?.title}'")
        if (state.isPlaying) {
            syncCoordinator.initiateSyncedPause()
        } else {
            val track = state.currentTrack
            if (track != null) {
                syncCoordinator.initiateSyncedPlay(track, state.positionMs)
                if (currentAppMode == AppMode.P2P_GROUP) {
                    queueCoordinator.recordTrackPlayedInSession(track.title, track.artist)
                }
            } else {
                Timber.w("togglePlayPause() called but currentTrack is null! Triggering playbackManager.play()")
                playbackManager.play()
            }
        }
    }

    fun createSessionAndPlay(sessionTitle: String) {
        queueCoordinator.createHostSession(sessionTitle)
        _showSessionPrompt.value = false
        val state = playbackManager.playbackState.value
        val track = state.currentTrack
        if (track != null) {
            syncCoordinator.initiateSyncedPlay(track, state.positionMs)
            queueCoordinator.recordTrackPlayedInSession(track.title, track.artist)
        } else {
            playbackManager.play()
        }
    }

    fun dismissSessionPrompt() {
        _showSessionPrompt.value = false
    }

    fun seekTo(positionMs: Long) {
        if (uiState.value.isGuest) {
            Timber.w("Guest attempted to seek - action locked by Host.")
            return
        }
        Timber.d("seekTo() requested: ${positionMs}ms")
        syncCoordinator.initiateSyncedSeek(positionMs)
    }

    fun playNextTrack() {
        if (uiState.value.isGuest) {
            Timber.w("Guest attempted to skip next - action locked by Host.")
            return
        }
        if (uiState.value.appMode == AppMode.P2P_GROUP && queueCoordinator.activeSession.value == null) {
            _showSessionPrompt.value = true
            return
        }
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
            if (uiState.value.appMode == AppMode.P2P_GROUP) {
                queueCoordinator.recordTrackPlayedInSession(nextTrack.title, nextTrack.artist)
            }
        }
    }

    fun playPreviousTrack() {
        if (uiState.value.isGuest) {
            Timber.w("Guest attempted to skip previous - action locked by Host.")
            return
        }
        if (uiState.value.appMode == AppMode.P2P_GROUP && queueCoordinator.activeSession.value == null) {
            _showSessionPrompt.value = true
            return
        }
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
            if (uiState.value.appMode == AppMode.P2P_GROUP) {
                queueCoordinator.recordTrackPlayedInSession(prevTrack.title, prevTrack.artist)
            }
        }
    }

    fun requestSongFileTransfer() {
        val track = playbackManager.playbackState.value.currentTrack ?: return
        val req = SyncMessage.FileTransferRequest(
            trackId = track.id,
            title = track.title,
            requesterDeviceName = connectionManager.connectionState.value.let {
                if (it is ConnectionState.ConnectedGuest) it.hostName else "Guest"
            }
        )
        connectionManager.sendMessage(req)
        Timber.i("Sent FileTransferRequest for '${track.title}'")
    }
}
