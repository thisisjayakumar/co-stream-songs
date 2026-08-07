package com.syncplay.app.sync.transfer

import android.content.Context
import android.util.Base64
import com.syncplay.app.core.database.TrackEntity
import com.syncplay.app.sync.connection.ConnectionManager
import com.syncplay.app.sync.protocol.SyncMessage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class TransferProgress(
    val trackId: String,
    val bytesTransferred: Long,
    val totalBytes: Long,
    val isCompleted: Boolean = false
)

@Singleton
class FileTransferManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val connectionManager: ConnectionManager
) {
    private val _transferState = MutableStateFlow<TransferProgress?>(null)
    val transferState: StateFlow<TransferProgress?> = _transferState.asStateFlow()

    private val CHUNK_SIZE = 32 * 1024 // 32 KB chunks

    fun sendFile(track: TrackEntity, file: File) {
        val totalBytes = file.length()
        val totalChunks = ((totalBytes + CHUNK_SIZE - 1) / CHUNK_SIZE).toInt()

        Timber.i("Starting file transfer for track: ${track.title} ($totalBytes bytes, $totalChunks chunks)")

        val inputStream = FileInputStream(file)
        val buffer = ByteArray(CHUNK_SIZE)
        var chunkIndex = 0

        try {
            var bytesRead: Int
            while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                val chunkBytes = if (bytesRead == CHUNK_SIZE) buffer else buffer.copyOf(bytesRead)
                val base64Data = Base64.encodeToString(chunkBytes, Base64.NO_WRAP)

                val chunkMsg = SyncMessage.FileChunkResponse(
                    trackId = track.id,
                    chunkIndex = chunkIndex,
                    totalChunks = totalChunks,
                    dataBase64 = base64Data
                )
                connectionManager.sendMessage(chunkMsg)

                chunkIndex++
                _transferState.value = TransferProgress(
                    trackId = track.id,
                    bytesTransferred = (chunkIndex * CHUNK_SIZE).toLong().coerceAtMost(totalBytes),
                    totalBytes = totalBytes
                )
            }
            _transferState.value = TransferProgress(track.id, totalBytes, totalBytes, isCompleted = true)
            Timber.i("Completed sending track: ${track.title}")
        } catch (e: Exception) {
            Timber.e(e, "Error transferring file")
        } finally {
            inputStream.close()
        }
    }

    fun handleIncomingChunk(msg: SyncMessage.FileChunkResponse): File? {
        val receiveDir = File(context.cacheDir, "transferred_music")
        if (!receiveDir.exists()) receiveDir.mkdirs()

        val targetFile = File(receiveDir, "${msg.trackId}.mp3")
        val bytes = Base64.decode(msg.dataBase64, Base64.DEFAULT)

        val outputStream = FileOutputStream(targetFile, true)
        outputStream.write(bytes)
        outputStream.close()

        val isDone = msg.chunkIndex + 1 >= msg.totalChunks
        _transferState.value = TransferProgress(
            trackId = msg.trackId,
            bytesTransferred = targetFile.length(),
            totalBytes = (msg.totalChunks * CHUNK_SIZE).toLong(),
            isCompleted = isDone
        )

        return if (isDone) targetFile else null
    }
}
