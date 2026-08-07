package com.syncplay.app.feature.queue

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncplay.app.core.connection.DeviceNameManager
import com.syncplay.app.core.database.ChatMessageEntity
import com.syncplay.app.core.database.QueueItem
import com.syncplay.app.core.database.SessionHistoryEntity
import com.syncplay.app.core.database.TrackEntity
import com.syncplay.app.sync.connection.ConnectionManager
import com.syncplay.app.sync.connection.ConnectionState
import com.syncplay.app.sync.coordinator.SyncCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class QueueUiState(
    val queueItems: List<QueueItem> = emptyList(),
    val chatMessages: List<ChatMessageEntity> = emptyList(),
    val sessionHistory: List<SessionHistoryEntity> = emptyList(),
    val currentSessionTitle: String = "SyncPlay Session 🎉",
    val isGuest: Boolean = false,
    val myDeviceName: String = "Me"
)

private data class SessionInfoTuple(
    val history: List<SessionHistoryEntity>,
    val title: String,
    val isGuest: Boolean,
    val myName: String
)

@HiltViewModel
class QueueViewModel @Inject constructor(
    private val queueCoordinator: QueueCoordinator,
    private val syncCoordinator: SyncCoordinator,
    private val connectionManager: ConnectionManager,
    private val deviceNameManager: DeviceNameManager
) : ViewModel() {

    private val sessionInfoFlow = combine(
        queueCoordinator.sessionHistory,
        queueCoordinator.currentSessionTitle,
        connectionManager.connectionState,
        deviceNameManager.deviceName
    ) { history, title, connState, myName ->
        val isGuestDevice = connState is ConnectionState.ConnectedGuest
        SessionInfoTuple(history, title, isGuestDevice, myName)
    }

    val uiState: StateFlow<QueueUiState> = combine(
        queueCoordinator.queueState,
        queueCoordinator.chatMessages,
        sessionInfoFlow
    ) { queue, chat, sessInfo ->
        QueueUiState(
            queueItems = queue,
            chatMessages = chat,
            sessionHistory = sessInfo.history,
            currentSessionTitle = sessInfo.title,
            isGuest = sessInfo.isGuest,
            myDeviceName = sessInfo.myName
        )
    }.stateIn(viewModelScope, SharingStarted.Lazily, QueueUiState())

    fun upvoteItem(item: QueueItem) {
        queueCoordinator.voteQueueItem(item.id, isUpvote = true)
    }

    fun downvoteItem(item: QueueItem) {
        queueCoordinator.voteQueueItem(item.id, isUpvote = false)
    }

    fun addTrackToQueue(track: TrackEntity): Boolean {
        val name = deviceNameManager.getDeviceName()
        return queueCoordinator.addTrackToQueue(track, name)
    }

    fun removeQueueItem(item: QueueItem) {
        queueCoordinator.removeQueueItem(item.id)
    }

    fun playQueueItem(item: QueueItem) {
        viewModelScope.launch {
            val track = TrackEntity(
                id = item.trackId,
                title = item.title,
                artist = item.artist,
                album = "Queue Request",
                durationMs = 180000L,
                contentUri = "demo_1",
                hash = "",
                fileSizeBytes = 0L
            )
            syncCoordinator.initiateSyncedPlay(track)
            queueCoordinator.removeQueueItem(item.id)
            queueCoordinator.recordTrackPlayedInSession(item.title, item.artist)
        }
    }

    fun sendChatMessage(text: String) {
        val name = deviceNameManager.getDeviceName()
        queueCoordinator.sendChatMessage(text, name)
    }

    fun renameSession(newTitle: String) {
        queueCoordinator.renameSession(newTitle)
    }
}
