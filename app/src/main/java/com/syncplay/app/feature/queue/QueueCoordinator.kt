package com.syncplay.app.feature.queue

import com.syncplay.app.core.database.ChatMessageDao
import com.syncplay.app.core.database.ChatMessageEntity
import com.syncplay.app.core.database.QueueItem
import com.syncplay.app.core.database.SessionHistoryDao
import com.syncplay.app.core.database.SessionHistoryEntity
import com.syncplay.app.core.database.SessionTrackHistoryEntity
import com.syncplay.app.core.database.TrackEntity
import com.syncplay.app.sync.connection.ConnectionManager
import com.syncplay.app.sync.connection.StarTopologyManager
import com.syncplay.app.sync.protocol.SyncMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class QueueCoordinator @Inject constructor(
    private val connectionManager: ConnectionManager,
    private val starTopologyManager: StarTopologyManager,
    private val chatMessageDao: ChatMessageDao,
    private val sessionHistoryDao: SessionHistoryDao
) {
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private val _queueState = MutableStateFlow<List<QueueItem>>(emptyList())
    val queueState: StateFlow<List<QueueItem>> = _queueState.asStateFlow()

    val chatMessages: Flow<List<ChatMessageEntity>> = chatMessageDao.getAllMessages()
    val sessionHistory: Flow<List<SessionHistoryEntity>> = sessionHistoryDao.getAllSessions()

    private val _currentSessionTitle = MutableStateFlow("SyncPlay Session 🎉")
    val currentSessionTitle: StateFlow<String> = _currentSessionTitle.asStateFlow()

    private var activeSessionId = UUID.randomUUID().toString()
    private val json = Json { ignoreUnknownKeys = true }

    init {
        // Create initial active session
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        scope.launch {
            sessionHistoryDao.insertSession(
                SessionHistoryEntity(
                    id = activeSessionId,
                    sessionTitle = _currentSessionTitle.value,
                    hostName = "Host Device",
                    startTimeMs = System.currentTimeMillis(),
                    dateString = todayStr
                )
            )
        }

        // Observe incoming wire messages for queue, chat, and sessions
        scope.launch {
            connectionManager.incomingMessages.collect { msg ->
                handleIncomingMessage(msg)
            }
        }
    }

    fun renameSession(newTitle: String) {
        val trimmed = newTitle.trim().ifBlank { "SyncPlay Session 🎉" }
        _currentSessionTitle.value = trimmed
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        scope.launch {
            sessionHistoryDao.insertSession(
                SessionHistoryEntity(
                    id = activeSessionId,
                    sessionTitle = trimmed,
                    hostName = "Host",
                    startTimeMs = System.currentTimeMillis(),
                    dateString = todayStr
                )
            )
        }

        val updateMsg = SyncMessage.SessionMetadataUpdate(
            sessionId = activeSessionId,
            sessionTitle = trimmed,
            hostName = "Host",
            startTimeMs = System.currentTimeMillis()
        )
        connectionManager.sendMessage(updateMsg)
        starTopologyManager.broadcastToAllGuests(updateMsg)
    }

    fun recordTrackPlayedInSession(title: String, artist: String) {
        scope.launch {
            sessionHistoryDao.insertSessionTrack(
                SessionTrackHistoryEntity(
                    sessionId = activeSessionId,
                    trackTitle = title,
                    artist = artist,
                    playedTimeMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun sendChatMessage(text: String, senderName: String) {
        if (text.isBlank()) return
        val msgId = UUID.randomUUID().toString()
        val timestamp = System.currentTimeMillis()

        scope.launch {
            chatMessageDao.insertMessage(
                ChatMessageEntity(
                    id = msgId,
                    senderName = senderName,
                    text = text.trim(),
                    timestampMs = timestamp,
                    isMine = true
                )
            )
        }

        val chatMsg = SyncMessage.GroupChatMessage(
            messageId = msgId,
            senderName = senderName,
            text = text.trim(),
            timestampMs = timestamp
        )
        connectionManager.sendMessage(chatMsg)
        starTopologyManager.broadcastToAllGuests(chatMsg)
    }

    fun addTrackToQueue(track: TrackEntity, deviceName: String = "Me"): Boolean {
        // Enforce 1 pending request max for guests
        val current = _queueState.value
        val hasPending = current.any { it.addedByDevice.equals(deviceName, ignoreCase = true) }
        if (hasPending && !deviceName.equals("Host", ignoreCase = true) && !deviceName.equals("Me", ignoreCase = true)) {
            Timber.w("Guest '$deviceName' already has a pending song request in queue!")
            return false
        }

        val item = QueueItem(
            id = UUID.randomUUID().toString(),
            trackId = track.id,
            title = track.title,
            artist = track.artist,
            addedByDevice = deviceName,
            voteCount = 1
        )

        val updated = current.toMutableList()
        updated.add(item)
        sortAndSetQueue(updated)

        val msg = SyncMessage.AddToQueue(
            trackId = track.id,
            title = track.title,
            artist = track.artist,
            addedByDevice = deviceName
        )
        connectionManager.sendMessage(msg)
        starTopologyManager.broadcastToAllGuests(msg)
        return true
    }

    fun removeQueueItem(queueItemId: String) {
        val current = _queueState.value.filterNot { it.id == queueItemId }
        sortAndSetQueue(current)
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

    private fun handleIncomingMessage(msg: SyncMessage) {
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
            is SyncMessage.GroupChatMessage -> {
                scope.launch {
                    chatMessageDao.insertMessage(
                        ChatMessageEntity(
                            id = msg.messageId,
                            senderName = msg.senderName,
                            text = msg.text,
                            timestampMs = msg.timestampMs,
                            isMine = false
                        )
                    )
                }
            }
            is SyncMessage.SessionMetadataUpdate -> {
                activeSessionId = msg.sessionId
                _currentSessionTitle.value = msg.sessionTitle
                val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(msg.startTimeMs))
                scope.launch {
                    sessionHistoryDao.insertSession(
                        SessionHistoryEntity(
                            id = msg.sessionId,
                            sessionTitle = msg.sessionTitle,
                            hostName = msg.hostName,
                            startTimeMs = msg.startTimeMs,
                            dateString = todayStr
                        )
                    )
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
