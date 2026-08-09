package com.syncplay.app.core.media

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.BufferedInputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalAudioStreamServer @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private var serverSocket: ServerSocket? = null
    private var isRunning = false
    private var currentStreamUri: Uri? = null
    private var currentTrackId: String? = null

    val PORT = 8890

    fun startServer() {
        if (isRunning) return
        isRunning = true
        scope.launch {
            try {
                serverSocket?.close()
                serverSocket = ServerSocket(PORT)
                Timber.i("LocalAudioStreamServer started on port $PORT")

                while (isRunning) {
                    val socket = serverSocket!!.accept()
                    scope.launch {
                        handleHttpRequest(socket)
                    }
                }
            } catch (e: Exception) {
                Timber.d("LocalAudioStreamServer stopped: ${e.message}")
            }
        }
    }

    fun setServingTrack(trackId: String, contentUri: Uri) {
        this.currentTrackId = trackId
        this.currentStreamUri = contentUri
        startServer()
        Timber.i("Set active HTTP audio stream for trackId '$trackId' ($contentUri)")
    }

    private fun handleHttpRequest(socket: Socket) {
        try {
            val input = socket.getInputStream().bufferedReader()
            val requestLine = input.readLine() ?: return
            Timber.d("HTTP Stream request: $requestLine")

            var rangeStart = 0L
            var headerLine: String?
            while (input.readLine().also { headerLine = it } != null) {
                if (headerLine.isNullOrBlank()) break
                if (headerLine!!.lowercase().startsWith("range: bytes=")) {
                    val rangeVal = headerLine!!.substringAfter("range: bytes=").trim()
                    val rangePart = rangeVal.split("-")[0]
                    rangeStart = rangePart.toLongOrNull() ?: 0L
                }
            }

            val uri = currentStreamUri
            if (uri == null) {
                sendHttpError(socket.getOutputStream(), 404, "Not Found")
                socket.close()
                return
            }

            val pfd = try {
                context.contentResolver.openFileDescriptor(uri, "r")
            } catch (e: Exception) {
                null
            }

            val inputStream = try {
                context.contentResolver.openInputStream(uri)
            } catch (e: Exception) {
                null
            }

            if (inputStream == null) {
                sendHttpError(socket.getOutputStream(), 500, "Cannot Open Stream")
                socket.close()
                return
            }

            val fileLength = pfd?.statSize ?: -1L
            val out = socket.getOutputStream()

            val isPartial = rangeStart > 0 && fileLength > rangeStart
            val contentLength = if (isPartial) fileLength - rangeStart else fileLength

            val header = StringBuilder().apply {
                if (isPartial) {
                    append("HTTP/1.1 206 Partial Content\r\n")
                    append("Content-Range: bytes $rangeStart-${fileLength - 1}/$fileLength\r\n")
                } else {
                    append("HTTP/1.1 200 OK\r\n")
                }
                append("Content-Type: audio/mpeg\r\n")
                if (contentLength > 0) {
                    append("Content-Length: $contentLength\r\n")
                }
                append("Accept-Ranges: bytes\r\n")
                append("Connection: close\r\n\r\n")
            }.toString()

            out.write(header.toByteArray())
            out.flush()

            val bufferedInput = BufferedInputStream(inputStream)
            if (rangeStart > 0) {
                bufferedInput.skip(rangeStart)
            }

            val buffer = ByteArray(64 * 1024)
            var bytesRead: Int
            while (bufferedInput.read(buffer).also { bytesRead = it } != -1) {
                out.write(buffer, 0, bytesRead)
            }
            out.flush()
            bufferedInput.close()
            pfd?.close()
            socket.close()
        } catch (e: Exception) {
            Timber.d("Client disconnected from HTTP audio stream: ${e.message}")
        } finally {
            try { socket.close() } catch (e: Exception) {}
        }
    }

    private fun sendHttpError(out: OutputStream, code: Int, message: String) {
        val errorResponse = "HTTP/1.1 $code $message\r\nContent-Type: text/plain\r\n\r\n$message"
        try {
            out.write(errorResponse.toByteArray())
            out.flush()
        } catch (e: Exception) {}
    }

    fun stopServer() {
        isRunning = false
        try { serverSocket?.close() } catch (e: Exception) {}
        serverSocket = null
        currentStreamUri = null
        currentTrackId = null
    }
}
