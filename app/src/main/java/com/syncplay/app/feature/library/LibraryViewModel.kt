package com.syncplay.app.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncplay.app.core.connection.DeviceNameManager
import com.syncplay.app.core.database.TrackEntity
import com.syncplay.app.core.media.PlaybackManager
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
            syncCoordinator.initiateSyncedPlay(track)
            queueCoordinator.recordTrackPlayedInSession(track.title, track.artist)
            return true
        }
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }
}
