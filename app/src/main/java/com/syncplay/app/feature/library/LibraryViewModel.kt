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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repository: MusicLibraryRepository,
    private val playbackManager: PlaybackManager,
    private val syncCoordinator: SyncCoordinator
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")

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
        viewModelScope.launch {
            repository.scanMediaStore()
        }
    }

    fun playTrack(track: TrackEntity) {
        syncCoordinator.initiateSyncedPlay(track)
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }
}
