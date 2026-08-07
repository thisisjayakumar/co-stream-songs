package com.syncplay.app.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncplay.app.core.connection.DeviceNameManager
import com.syncplay.app.core.database.TrackEntity
import com.syncplay.app.core.media.PlaybackManager
import com.syncplay.app.core.session.AppMode
import com.syncplay.app.feature.queue.QueueCoordinator
import com.syncplay.app.sync.connection.ConnectionManager
import com.syncplay.app.sync.connection.ConnectionState
import com.syncplay.app.sync.coordinator.SyncCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repository: MusicLibraryRepository,
    private val playbackManager: PlaybackManager,
    private val syncCoordinator: SyncCoordinator,
    private val connectionManager: ConnectionManager,
    private val queueCoordinator: QueueCoordinator,
    private val deviceNameManager: DeviceNameManager
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    val appMode: StateFlow<AppMode> = queueCoordinator.appMode

    private val _showSessionPrompt = MutableStateFlow(false)
    val showSessionPrompt: StateFlow<Boolean> = _showSessionPrompt.asStateFlow()

    private var pendingTrack: TrackEntity? = null

    val isGuest: Boolean
        get() = connectionManager.connectionState.value is ConnectionState.ConnectedGuest

    val uiState: StateFlow<List<TrackEntity>> = combine(
        repository.tracks,
        searchQuery
    ) { tracks, query ->
        if (query.isBlank()) {
            tracks
        } else {
            tracks.filter {
                it.title.contains(query, ignoreCase = true) ||
                        it.artist.contains(query, ignoreCase = true)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    init {
        rescanLibrary()
    }

    fun setAppMode(mode: AppMode) {
        queueCoordinator.setAppMode(mode)
    }

    fun rescanLibrary() {
        viewModelScope.launch {
            _isScanning.value = true
            try {
                Timber.i("Rescanning local music library...")
                repository.scanMediaStore()
            } catch (e: Exception) {
                Timber.e(e, "Error rescanning library")
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun handleTrackSelection(track: TrackEntity): Boolean {
        if (appMode.value == AppMode.LOCAL) {
            // Normal local music player mode: Play directly without session requirement
            syncCoordinator.initiateSyncedPlay(track)
            return true
        }

        // P2P Group Mode: Playback requires active P2P session
        if (isGuest) {
            val name = deviceNameManager.getDeviceName()
            val added = queueCoordinator.addTrackToQueue(track, name)
            if (!added) {
                Timber.w("Guest $name already has a pending track in request queue!")
                return false
            }
            Timber.i("Guest requested track '${track.title}' to queue")
            return true
        } else {
            // Host device in P2P mode
            if (queueCoordinator.activeSession.value == null) {
                // Prompt host to create session before playing in P2P mode
                pendingTrack = track
                _showSessionPrompt.value = true
                Timber.i("P2P session required to play track '${track.title}'. Prompting session title creation...")
                return false
            }
            syncCoordinator.initiateSyncedPlay(track)
            queueCoordinator.recordTrackPlayedInSession(track.title, track.artist)
            return true
        }
    }

    fun createSessionAndPlay(sessionTitle: String) {
        queueCoordinator.createHostSession(sessionTitle)
        val track = pendingTrack
        if (track != null) {
            syncCoordinator.initiateSyncedPlay(track)
            queueCoordinator.recordTrackPlayedInSession(track.title, track.artist)
            pendingTrack = null
        }
        _showSessionPrompt.value = false
    }

    fun dismissSessionPrompt() {
        _showSessionPrompt.value = false
        pendingTrack = null
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }
}
