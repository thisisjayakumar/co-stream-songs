package com.syncplay.app.sync.connection

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import com.syncplay.app.sync.protocol.ProtocolSerializer
import com.syncplay.app.sync.protocol.SyncMessage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConnectionManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val serializer: ProtocolSerializer
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val wifiP2pManager: WifiP2pManager? =
        context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var channel: WifiP2pManager.Channel? = null

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _discoveredPeers = MutableStateFlow<List<PeerDevice>>(emptyList())
    val discoveredPeers: StateFlow<List<PeerDevice>> = _discoveredPeers.asStateFlow()

    private val _incomingMessages = MutableSharedFlow<SyncMessage>(extraBufferCapacity = 64)
    val incomingMessages: SharedFlow<SyncMessage> = _incomingMessages.asSharedFlow()

    private var activeSocket: Socket? = null
    private var socketWriter: PrintWriter? = null
    private var serverSocket: ServerSocket? = null

    private val PORT = 8888

    init {
        wifiP2pManager?.let { manager ->
            channel = manager.initialize(context, context.mainLooper) {
                Timber.w("Wi-Fi Direct channel disconnected")
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startPeerDiscovery() {
        _connectionState.value = ConnectionState.Discovering
        wifiP2pManager?.discoverPeers(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                Timber.i("Wi-Fi Direct discovery initiated")
            }

            override fun onFailure(reasonCode: Int) {
                Timber.e("Wi-Fi Direct discovery failed: $reasonCode")
                _connectionState.value = ConnectionState.Error("Discovery failed: Code $reasonCode")
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun connectToPeer(device: PeerDevice) {
        _connectionState.value = ConnectionState.Connecting(device.deviceName)
        val config = WifiP2pConfig().apply {
            deviceAddress = device.deviceAddress
        }

        wifiP2pManager?.connect(channel, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                Timber.i("Connection initiated to ${device.deviceName}")
            }

            override fun onFailure(reason: Int) {
                Timber.e("Connection failed to ${device.deviceName}: $reason")
                _connectionState.value = ConnectionState.Error("Connection failed: Code $reason")
            }
        })
    }

    fun updateDiscoveredPeers(devices: List<WifiP2pDevice>) {
        val peers = devices.map {
            PeerDevice(
                deviceName = it.deviceName.ifBlank { it.deviceAddress },
                deviceAddress = it.deviceAddress,
                isGroupOwner = it.isGroupOwner,
                status = it.status
            )
        }
        _discoveredPeers.value = peers
    }

    fun handleNetworkInfo(info: WifiP2pInfo) {
        if (info.groupFormed) {
            if (info.isGroupOwner) {
                Timber.i("Device is Group Owner (Host). Starting ServerSocket on port $PORT")
                startHostServer()
            } else {
                Timber.i("Device is Guest. Connecting to Host at ${info.groupOwnerAddress.hostAddress}")
                connectGuestSocket(info.groupOwnerAddress)
            }
        } else {
            disconnect()
        }
    }

    private fun startHostServer() {
        scope.launch {
            try {
                serverSocket?.close()
                serverSocket = ServerSocket(PORT)
                _connectionState.value = ConnectionState.Connecting("Waiting for guest...")
                val socket = serverSocket!!.accept()
                setupActiveSocket(socket, isHost = true)
            } catch (e: Exception) {
                Timber.e(e, "Error in Host ServerSocket")
                _connectionState.value = ConnectionState.Error("Host server error: ${e.message}")
            }
        }
    }

    private fun connectGuestSocket(hostAddress: InetAddress) {
        scope.launch {
            try {
                val socket = Socket(hostAddress, PORT)
                setupActiveSocket(socket, isHost = false)
            } catch (e: Exception) {
                Timber.e(e, "Error connecting guest socket to host")
                _connectionState.value = ConnectionState.Error("Guest connection error: ${e.message}")
            }
        }
    }

    fun connectToLanPeer(lanPeer: LanPeerDevice) {
        _connectionState.value = ConnectionState.Connecting(lanPeer.serviceName)
        scope.launch {
            try {
                val targetPort = if (lanPeer.port > 0) lanPeer.port else PORT
                Timber.i("Connecting to LAN peer '${lanPeer.serviceName}' at ${lanPeer.hostAddress.hostAddress}:$targetPort")
                val socket = Socket(lanPeer.hostAddress, targetPort)
                setupActiveSocket(socket, isHost = false, remoteName = lanPeer.serviceName)
            } catch (e: Exception) {
                Timber.e(e, "Error connecting to LAN peer '${lanPeer.serviceName}'")
                _connectionState.value = ConnectionState.Error("LAN connection failed: ${e.localizedMessage}")
            }
        }
    }

    private suspend fun setupActiveSocket(socket: Socket, isHost: Boolean, remoteName: String? = null) {
        activeSocket = socket
        socketWriter = PrintWriter(socket.getOutputStream(), true)

        val remoteIp = socket.inetAddress.hostAddress ?: "Unknown"
        val displayName = remoteName ?: if (isHost) "Guest Device" else "Host Device"
        _connectionState.value = if (isHost) {
            ConnectionState.ConnectedHost(remoteIp, displayName)
        } else {
            ConnectionState.ConnectedGuest(remoteIp, displayName)
        }

        // Read loop
        withContext(Dispatchers.IO) {
            try {
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    line?.let { rawJson ->
                        val msg = serializer.decode(rawJson)
                        msg?.let { _incomingMessages.emit(it) }
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Socket read loop terminated")
            } finally {
                disconnect()
            }
        }
    }

    fun sendMessage(message: SyncMessage) {
        scope.launch(Dispatchers.IO) {
            try {
                val encoded = serializer.encode(message)
                socketWriter?.println(encoded)
            } catch (e: Exception) {
                Timber.e(e, "Failed to send message: $message")
            }
        }
    }

    fun disconnect() {
        try {
            socketWriter?.close()
            activeSocket?.close()
            serverSocket?.close()
        } catch (e: Exception) {
            Timber.e(e, "Error during disconnect")
        }
        activeSocket = null
        socketWriter = null
        serverSocket = null
        _connectionState.value = ConnectionState.Idle
        Timber.i("Disconnected and reset connection state")
    }
}
