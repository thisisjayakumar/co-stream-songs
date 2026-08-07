package com.syncplay.app.feature.queue

import com.syncplay.app.core.database.QueueItem
import com.syncplay.app.core.database.TrackEntity
import com.syncplay.app.sync.connection.ConnectionManager
import com.syncplay.app.sync.connection.StarTopologyManager
import com.syncplay.app.sync.protocol.SyncMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class QueueCoordinator @Inject constructor(
    private val connectionManager: ConnectionManager,
    private val starTopologyManager: StarTopologyManager
) {
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private val _queueState = MutableStateFlow<List<QueueItem>>(emptyList())
    val queueState: StateFlow<List<QueueItem>> = _queueState.asStateFlow()

    private val json = Json { ignoreUnknownKeys = true }

    init {
        // Observe incoming wire messages for queue updates
        scope.launch {
            connectionManager.incomingMessages.collect { msg ->
                handleQueueMessage(msg)
            }
        }
    }

    fun addTrackToQueue(track: TrackEntity, deviceName: String = "Me") {
        val item = QueueItem(
            id = UUID.randomUUID().toString(),
            trackId = track.id,
            title = track.title,
            artist = track.artist,
            addedByDevice = deviceName,
            voteCount = 1
        )

        val current = _queueState.value.toMutableList()
        current.add(item)
        sortAndSetQueue(current)

        val msg = SyncMessage.AddToQueue(
            trackId = track.id,
            title = track.title,
            artist = track.artist,
            addedByDevice = deviceName
        )
        connectionManager.sendMessage(msg)
        starTopologyManager.broadcastToAllGuests(msg)
    }

    fun voteQueueItem(queueItemId: String, isUpvote: Boolean, deviceId: String = "local_dev") {
        val current = _queueState.value.toMutableList()
        val index = current.indexOfFirst { it.id == queueItemId }
        if (index != -1) {
            val item = current[index]
            val newVotes = if (isUpvote) item.voteCount + 1 else (item.voteCount - 1).coerceAtLeast(0)
            current[index] = item.copy(voteCount = newVotes)
            sortAndSetQueue(current)

            val msg = SyncMessage.VoteQueueTrack(
                queueItemId = queueItemId,
                deviceId = deviceId,
                isUpvote = isUpvote
            )
            connectionManager.sendMessage(msg)
            starTopologyManager.broadcastToAllGuests(msg)
        }
    }

    private fun handleQueueMessage(msg: SyncMessage) {
        when (msg) {
            is SyncMessage.AddToQueue -> {
                val item = QueueItem(
                    id = UUID.randomUUID().toString(),
                    trackId = msg.trackId,
                    title = msg.title,
                    artist = msg.artist,
                    addedByDevice = msg.addedByDevice,
                    voteCount = 1
                )
                val current = _queueState.value.toMutableList()
                if (current.none { it.trackId == msg.trackId }) {
                    current.add(item)
                    sortAndSetQueue(current)
                }
            }
            is SyncMessage.VoteQueueTrack -> {
                voteQueueItem(msg.queueItemId, msg.isUpvote, msg.deviceId)
            }
            is SyncMessage.SyncQueueState -> {
                try {
                    val items = json.decodeFromString<List<QueueItem>>(msg.queueItemsJson)
                    sortAndSetQueue(items)
                } catch (e: Exception) {
                    Timber.e(e, "Error decoding queue state")
                }
            }
            else -> {}
        }
    }

    private fun sortAndSetQueue(items: List<QueueItem>) {
        val sorted = items.sortedWith(
            compareByDescending<QueueItem> { it.voteCount }
                .thenBy { it.timestampAdded }
        )
        _queueState.value = sorted
        broadcastQueueState(sorted)
    }

    private fun broadcastQueueState(sortedItems: List<QueueItem>) {
        try {
            val payload = json.encodeToString(sortedItems)
            val msg = SyncMessage.SyncQueueState(queueItemsJson = payload)
            connectionManager.sendMessage(msg)
            starTopologyManager.broadcastToAllGuests(msg)
        } catch (e: Exception) {
            Timber.e(e, "Error broadcasting queue state")
        }
    }
}
