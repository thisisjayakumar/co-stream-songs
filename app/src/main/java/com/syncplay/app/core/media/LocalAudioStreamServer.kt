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

            val header = StringBuilder().apply {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: audio/mpeg\r\n")
                if (fileLength > 0) {
                    append("Content-Length: $fileLength\r\n")
                }
                append("Accept-Ranges: bytes\r\n")
                append("Connection: close\r\n\r\n")
            }.toString()

            out.write(header.toByteArray())
            out.flush()

            val buffer = ByteArray(64 * 1024)
            val bufferedInput = BufferedInputStream(inputStream)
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
