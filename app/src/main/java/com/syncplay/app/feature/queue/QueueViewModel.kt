package com.syncplay.app.feature.queue

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncplay.app.core.database.QueueItem
import com.syncplay.app.core.database.TrackEntity
import com.syncplay.app.sync.coordinator.SyncCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class QueueViewModel @Inject constructor(
    private val queueCoordinator: QueueCoordinator,
    private val syncCoordinator: SyncCoordinator
) : ViewModel() {

    val queueState: StateFlow<List<QueueItem>> = queueCoordinator.queueState.stateIn(
        viewModelScope,
        SharingStarted.Lazily,
        emptyList()
    )

    fun upvoteItem(item: QueueItem) {
        queueCoordinator.voteQueueItem(item.id, isUpvote = true)
    }

    fun downvoteItem(item: QueueItem) {
        queueCoordinator.voteQueueItem(item.id, isUpvote = false)
    }

    fun addTrackToQueue(track: TrackEntity) {
        queueCoordinator.addTrackToQueue(track)
    }
}
