package com.syncplay.app.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncplay.app.core.database.TrackEntity
import com.syncplay.app.core.media.PlaybackManager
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
    private val syncCoordinator: SyncCoordinator
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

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

    fun playTrack(track: TrackEntity) {
        syncCoordinator.initiateSyncedPlay(track)
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }
}
