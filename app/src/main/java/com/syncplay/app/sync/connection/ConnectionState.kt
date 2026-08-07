package com.syncplay.app.sync.connection

data class PeerDevice(
    val deviceName: String,
    val deviceAddress: String,
    val isGroupOwner: Boolean = false,
    val status: Int = 0 // WifiP2pDevice status
)

sealed class ConnectionState {
    object Idle : ConnectionState()
    object Discovering : ConnectionState()
    data class Connecting(val deviceName: String) : ConnectionState()
    data class ConnectedHost(val clientAddress: String, val clientName: String) : ConnectionState()
    data class ConnectedGuest(val hostAddress: String, val hostName: String) : ConnectionState()
    data class Error(val message: String) : ConnectionState()
}
