package com.syncplay.app.sync.connection

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import com.syncplay.app.core.connection.DeviceNameManager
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
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConnectionManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val serializer: ProtocolSerializer,
    private val deviceNameManager: DeviceNameManager
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val wifiP2pManager: WifiP2pManager? =
        context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var channel: WifiP2pManager.Channel? = null

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _discoveredPeers = MutableStateFlow<List<PeerDevice>>(emptyList())
    val discoveredPeers: StateFlow<List<PeerDevice>> = _discoveredPeers.asStateFlow()

    private val _pendingPairingRequest = MutableStateFlow<SyncMessage.ConnectionRequest?>(null)
    val pendingPairingRequest: StateFlow<SyncMessage.ConnectionRequest?> = _pendingPairingRequest.asStateFlow()

    private val _incomingMessages = MutableSharedFlow<SyncMessage>(extraBufferCapacity = 64)
    val incomingMessages: SharedFlow<SyncMessage> = _incomingMessages.asSharedFlow()

    private var activeSocket: Socket? = null
    private var socketWriter: PrintWriter? = null
    private var serverSocket: ServerSocket? = null
    private var pendingRequestSocket: Socket? = null

    private val PORT = 8898

    init {
        wifiP2pManager?.let { manager ->
            channel = manager.initialize(context, context.mainLooper) {
                Timber.w("Wi-Fi Direct channel disconnected")
            }
        }
        ensureLanHostServerRunning()
    }

    @SuppressLint("MissingPermission")
    fun startPeerDiscovery() {
        if (_connectionState.value !is ConnectionState.ConnectedHost && _connectionState.value !is ConnectionState.ConnectedGuest) {
            _connectionState.value = ConnectionState.Discovering
        }
        ensureLanHostServerRunning()

        wifiP2pManager?.discoverPeers(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                Timber.i("Wi-Fi Direct discovery initiated")
            }

            override fun onFailure(reasonCode: Int) {
                if (reasonCode == 2) {
                    Timber.i("Wi-Fi Direct radio busy (Code 2). Seamlessly operating in mDNS Local LAN Discovery mode.")
                } else {
                    Timber.e("Wi-Fi Direct discovery failed: $reasonCode")
                    if (_connectionState.value !is ConnectionState.ConnectedHost && _connectionState.value !is ConnectionState.ConnectedGuest) {
                        _connectionState.value = ConnectionState.Error("Discovery failed: Code $reasonCode")
                    }
                }
            }
        })
    }

    fun ensureLanHostServerRunning() {
        if (serverSocket != null && !serverSocket!!.isClosed) return
        scope.launch(Dispatchers.IO) {
            try {
                serverSocket?.close()
                serverSocket = ServerSocket(PORT)
                Timber.i("LAN ServerSocket listening on port $PORT for incoming connections")
                while (serverSocket != null && !serverSocket!!.isClosed) {
                    val socket = serverSocket!!.accept()
                    val clientIp = socket.inetAddress.hostAddress ?: "Unknown"
                    Timber.i("Accepted incoming LAN socket connection from $clientIp")
                    if (activeSocket == null) {
                        setupActiveSocket(socket, isHost = false)
                    }
                }
            } catch (e: Exception) {
                Timber.d("LAN ServerSocket stopped: ${e.message}")
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connectToPeer(device: PeerDevice) {
        _connectionState.value = ConnectionState.Connecting(device.deviceName)
        val config = WifiP2pConfig().apply {
            deviceAddress = device.deviceAddress
            groupOwnerIntent = 15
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
                ensureLanHostServerRunning()
            } else {
                Timber.i("Device is Guest. Connecting to Host at ${info.groupOwnerAddress.hostAddress}")
                connectGuestSocket(info.groupOwnerAddress)
            }
        } else {
            disconnect()
        }
    }

    private fun connectGuestSocket(hostAddress: InetAddress) {
        scope.launch {
            try {
                val socket = Socket(hostAddress, PORT)
                setupActiveSocket(socket, isHost = true)
            } catch (e: Exception) {
                Timber.e(e, "Error connecting guest socket to host")
                _connectionState.value = ConnectionState.Error("Guest connection error: ${e.message}")
            }
        }
    }

    fun connectToLanPeer(lanPeer: LanPeerDevice) {
        _connectionState.value = ConnectionState.Connecting("Waiting for ${lanPeer.serviceName} to accept...")
        scope.launch {
            try {
                val targetPort = if (lanPeer.port > 0) lanPeer.port else PORT
                Timber.i("Connecting to LAN peer '${lanPeer.serviceName}' at ${lanPeer.hostAddress.hostAddress}:$targetPort")
                val socket = Socket(lanPeer.hostAddress, targetPort)
                setupActiveSocket(socket, isHost = true, remoteName = lanPeer.serviceName)
            } catch (e: Exception) {
                Timber.e(e, "Error connecting to LAN peer '${lanPeer.serviceName}'")
                _connectionState.value = ConnectionState.Error("LAN connection failed: ${e.localizedMessage}")
            }
        }
    }

    fun respondToPairingRequest(accepted: Boolean) {
        val request = _pendingPairingRequest.value
        val socket = activeSocket
        scope.launch(Dispatchers.IO) {
            val myName = deviceNameManager.getDeviceName()
            if (accepted && request != null && socket != null) {
                sendMessage(SyncMessage.ConnectionResponse(accepted = true, responderDeviceName = myName))
                _connectionState.value = ConnectionState.ConnectedGuest(request.senderIp, request.senderDeviceName)
                Timber.i("Pairing request accepted. Established session as GUEST with Host '${request.senderDeviceName}'")
            } else {
                if (socket != null) {
                    try {
                        val writer = PrintWriter(socket.getOutputStream(), true)
                        val json = serializer.encode(SyncMessage.ConnectionResponse(accepted = false, responderDeviceName = myName))
                        writer.println(json)
                    } catch (e: Exception) {}
                }
                disconnect()
                Timber.i("Pairing request declined.")
            }
            _pendingPairingRequest.value = null
        }
    }

    private suspend fun setupActiveSocket(socket: Socket, isHost: Boolean, remoteName: String? = null) {
        activeSocket = socket
        socketWriter = PrintWriter(socket.getOutputStream(), true)

        val remoteIp = socket.inetAddress.hostAddress ?: "Unknown"
        val myName = deviceNameManager.getDeviceName()
        Timber.i("Setting up active socket connection (isHost=$isHost, remoteName=$remoteName, remoteIp=$remoteIp)")

        if (isHost) {
            // Inviter (Host) sends ConnectionRequest to Invitee (Guest)
            sendMessage(SyncMessage.ConnectionRequest(senderDeviceName = myName, senderIp = socket.localAddress.hostAddress ?: "127.0.0.1"))
        }

        // Read loop
        withContext(Dispatchers.IO) {
            try {
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    line?.let { rawJson ->
                        val msg = try {
                            serializer.decode(rawJson)
                        } catch (e: Exception) {
                            Timber.w("Ignored non-protocol payload: '$rawJson'")
                            null
                        }
                        when (msg) {
                            is SyncMessage.ConnectionRequest -> {
                                if (!isHost) {
                                    Timber.i("Guest received pairing invitation from '${msg.senderDeviceName}' (${msg.senderIp})")
                                    _pendingPairingRequest.value = msg
                                }
                            }
                            is SyncMessage.ConnectionResponse -> {
                                if (isHost) {
                                    if (msg.accepted) {
                                        Timber.i("Host received pairing ACCEPTED from '${msg.responderDeviceName}'")
                                        _connectionState.value = ConnectionState.ConnectedHost(remoteIp, msg.responderDeviceName)
                                    } else {
                                        Timber.w("Host received pairing DECLINED from '${msg.responderDeviceName}'")
                                        _connectionState.value = ConnectionState.Error("Pairing declined by ${msg.responderDeviceName}")
                                        disconnect()
                                    }
                                }
                            }
                            is SyncMessage.Handshake -> {
                                Timber.i("Received Handshake from remote peer: '${msg.deviceName}'")
                            }
                            else -> {
                                if (msg != null) {
                                    _incomingMessages.emit(msg)
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Socket read loop terminated")
            } finally {
                if (activeSocket == socket) {
                    disconnect()
                } else {
                    try { socket.close() } catch (e: Exception) {}
                }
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

    fun getLocalIpAddress(): String {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces != null && interfaces.hasMoreElements()) {
                val intf = interfaces.nextElement()
                val addrs = intf.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val ip = addr.hostAddress ?: ""
                        if (ip.isNotBlank() && ip != "127.0.0.1") {
                            return ip
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Error resolving local IP address")
        }
        return "127.0.0.1"
    }

    fun getRemoteHostIp(): String? {
        val state = _connectionState.value
        if (state is ConnectionState.ConnectedGuest) {
            if (state.hostAddress.isNotBlank() && state.hostAddress != "127.0.0.1" && state.hostAddress != "Unknown") {
                return state.hostAddress
            }
        }
        val activeIp = activeSocket?.inetAddress?.hostAddress
        if (!activeIp.isNullOrBlank() && activeIp != "127.0.0.1" && activeIp != "Unknown") {
            return activeIp
        }
        return null
    }

    fun disconnect() {
        try {
            socketWriter?.close()
            activeSocket?.close()
        } catch (e: Exception) {
            Timber.e(e, "Error during disconnect")
        }
        activeSocket = null
        socketWriter = null
        _pendingPairingRequest.value = null
        _connectionState.value = ConnectionState.Idle
        Timber.i("Disconnected active session (ServerSocket remains listening)")
    }
}
