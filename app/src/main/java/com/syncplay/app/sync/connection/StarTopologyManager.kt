package com.syncplay.app.sync.connection

import com.syncplay.app.sync.protocol.ProtocolSerializer
import com.syncplay.app.sync.protocol.SyncMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class ConnectedGuestClient(
    val id: String,
    val deviceName: String,
    val ipAddress: String,
    val socket: Socket,
    val writer: PrintWriter,
    val clockOffsetMs: Long = 0L,
    val rttMs: Long = 0L
)

@Singleton
class StarTopologyManager @Inject constructor(
    private val serializer: ProtocolSerializer
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val connectedClients = ConcurrentHashMap<String, ConnectedGuestClient>()

    private val _connectedGuests = MutableStateFlow<List<ConnectedGuestClient>>(emptyList())
    val connectedGuests: StateFlow<List<ConnectedGuestClient>> = _connectedGuests.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var isHosting = false
    private val PORT = 8889 // Dedicated multi-guest Star Topology port

    fun startStarTopologyHost(onIncomingMessage: (String, SyncMessage) -> Unit) {
        stopStarTopologyHost()
        isHosting = true
        scope.launch {
            try {
                serverSocket = ServerSocket(PORT)
                Timber.i("Star Topology Host ServerSocket listening on port $PORT for up to 8 guests")

                while (isHosting) {
                    val socket = serverSocket!!.accept()
                    val guestId = "guest_${System.currentTimeMillis()}_${socket.port}"
                    val writer = PrintWriter(socket.getOutputStream(), true)
                    val ip = socket.inetAddress.hostAddress ?: "Unknown"

                    val client = ConnectedGuestClient(
                        id = guestId,
                        deviceName = "Guest ($ip)",
                        ipAddress = ip,
                        socket = socket,
                        writer = writer
                    )

                    connectedClients[guestId] = client
                    updateGuestsList()
                    Timber.i("New guest connected to Star Topology: ${client.deviceName} (Total: ${connectedClients.size})")

                    // Start dedicated read loop for this guest
                    scope.launch {
                        handleClientReadLoop(client, onIncomingMessage)
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Star Topology Host ServerSocket closed")
            }
        }
    }

    private suspend fun handleClientReadLoop(
        client: ConnectedGuestClient,
        onIncomingMessage: (String, SyncMessage) -> Unit
    ) {
        try {
            val reader = BufferedReader(InputStreamReader(client.socket.getInputStream()))
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                line?.let { rawJson ->
                    val msg = serializer.decode(rawJson)
                    if (msg is SyncMessage.Handshake) {
                        connectedClients[client.id] = client.copy(deviceName = msg.deviceName)
                        updateGuestsList()
                    } else if (msg != null) {
                        onIncomingMessage(client.id, msg)
                    }
                }
            }
        } catch (e: Exception) {
            Timber.w("Guest disconnected: ${client.deviceName}")
        } finally {
            removeGuest(client.id)
        }
    }

    fun broadcastToAllGuests(message: SyncMessage) {
        scope.launch(Dispatchers.IO) {
            val json = serializer.encode(message)
            connectedClients.values.forEach { client ->
                try {
                    client.writer.println(json)
                } catch (e: Exception) {
                    Timber.e(e, "Failed to broadcast to guest: ${client.deviceName}")
                }
            }
        }
    }

    fun sendMessageToGuest(guestId: String, message: SyncMessage) {
        scope.launch(Dispatchers.IO) {
            connectedClients[guestId]?.let { client ->
                try {
                    val json = serializer.encode(message)
                    client.writer.println(json)
                } catch (e: Exception) {
                    Timber.e(e, "Failed to send message to guest $guestId")
                }
            }
        }
    }

    fun updateGuestMetrics(guestId: String, offsetMs: Long, rttMs: Long) {
        connectedClients[guestId]?.let { existing ->
            connectedClients[guestId] = existing.copy(clockOffsetMs = offsetMs, rttMs = rttMs)
            updateGuestsList()
        }
    }

    private fun removeGuest(guestId: String) {
        connectedClients[guestId]?.let { client ->
            try { client.writer.close(); client.socket.close() } catch (e: Exception) {}
            connectedClients.remove(guestId)
            updateGuestsList()
            Timber.i("Guest removed from Star Topology: ${client.deviceName}")
        }
    }

    private fun updateGuestsList() {
        _connectedGuests.value = connectedClients.values.toList()
    }

    fun stopStarTopologyHost() {
        isHosting = false
        connectedClients.values.forEach { client ->
            try { client.writer.close(); client.socket.close() } catch (e: Exception) {}
        }
        connectedClients.clear()
        try { serverSocket?.close() } catch (e: Exception) {}
        serverSocket = null
        updateGuestsList()
        Timber.i("Star Topology Host stopped")
    }
}
