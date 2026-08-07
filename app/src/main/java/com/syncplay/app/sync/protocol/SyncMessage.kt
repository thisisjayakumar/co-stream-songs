package com.syncplay.app.sync.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
sealed class SyncMessage {

    @Serializable
    @SerialName("handshake")
    data class Handshake(
        val deviceName: String
    ) : SyncMessage()

    @Serializable
    @SerialName("connection_request")
    data class ConnectionRequest(
        val senderDeviceName: String,
        val senderIp: String,
        val sessionTitle: String = ""
    ) : SyncMessage()

    @Serializable
    @SerialName("connection_response")
    data class ConnectionResponse(
        val accepted: Boolean,
        val responderDeviceName: String,
        val sessionTitle: String = ""
    ) : SyncMessage()

    @Serializable
    @SerialName("sync_ping")
    data class SyncPing(
        val t1LocalNano: Long
    ) : SyncMessage()

    @Serializable
    @SerialName("sync_pong")
    data class SyncPong(
        val t1LocalNano: Long,
        val t2RemoteNano: Long,
        val t3RemoteNano: Long
    ) : SyncMessage()

    @Serializable
    @SerialName("load_track")
    data class LoadTrack(
        val trackId: String,
        val title: String,
        val artist: String,
        val album: String,
        val durationMs: Long,
        val hash: String,
        val fileSizeBytes: Long,
        val streamUrl: String = ""
    ) : SyncMessage()

    @Serializable
    @SerialName("play_at")
    data class PlayAt(
        val trackId: String,
        val startPositionMs: Long,
        val targetClockNano: Long
    ) : SyncMessage()

    @Serializable
    @SerialName("pause_at")
    data class PauseAt(
        val targetClockNano: Long
    ) : SyncMessage()

    @Serializable
    @SerialName("seek_to")
    data class SeekTo(
        val targetPositionMs: Long,
        val targetClockNano: Long
    ) : SyncMessage()

    @Serializable
    @SerialName("heartbeat")
    data class Heartbeat(
        val trackId: String,
        val positionMs: Long,
        val clockTimeNano: Long,
        val playbackSpeed: Float
    ) : SyncMessage()

    @Serializable
    @SerialName("add_to_queue")
    data class AddToQueue(
        val trackId: String,
        val title: String,
        val artist: String,
        val addedByDevice: String
    ) : SyncMessage()

    @Serializable
    @SerialName("vote_queue_track")
    data class VoteQueueTrack(
        val queueItemId: String,
        val deviceId: String,
        val isUpvote: Boolean
    ) : SyncMessage()

    @Serializable
    @SerialName("sync_queue_state")
    data class SyncQueueState(
        val queueItemsJson: String
    ) : SyncMessage()

    @Serializable
    @SerialName("group_chat_message")
    data class GroupChatMessage(
        val messageId: String,
        val senderName: String,
        val text: String,
        val timestampMs: Long
    ) : SyncMessage()

    @Serializable
    @SerialName("session_metadata_update")
    data class SessionMetadataUpdate(
        val sessionId: String,
        val sessionTitle: String,
        val hostName: String,
        val startTimeMs: Long,
        val isEnded: Boolean = false
    ) : SyncMessage()

    @Serializable
    @SerialName("file_transfer_request")
    data class FileTransferRequest(
        val trackId: String,
        val title: String,
        val requesterDeviceName: String
    ) : SyncMessage()

    @Serializable
    @SerialName("file_transfer_response")
    data class FileTransferResponse(
        val accepted: Boolean,
        val trackId: String,
        val downloadUrl: String = ""
    ) : SyncMessage()

    @Serializable
    @SerialName("request_file_chunk")
    data class RequestFileChunk(
        val trackId: String,
        val chunkIndex: Int
    ) : SyncMessage()

    @Serializable
    @SerialName("file_chunk_response")
    data class FileChunkResponse(
        val trackId: String,
        val chunkIndex: Int,
        val totalChunks: Int,
        val dataBase64: String
    ) : SyncMessage()
}
