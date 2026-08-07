package com.syncplay.app.feature.pairing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncplay.app.core.connection.DeviceNameManager
import com.syncplay.app.sync.clock.ClockSyncManager
import com.syncplay.app.sync.connection.AutoReconnectManager
import com.syncplay.app.sync.connection.ConnectedGuestClient
import com.syncplay.app.sync.connection.ConnectionManager
import com.syncplay.app.sync.connection.ConnectionState
import com.syncplay.app.sync.connection.LanPeerDevice
import com.syncplay.app.sync.connection.NsdManagerWrapper
import com.syncplay.app.sync.connection.PeerDevice
import com.syncplay.app.sync.connection.StarTopologyManager
import com.syncplay.app.sync.protocol.SyncMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import timber.log.Timber
import javax.inject.Inject

data class PairingUiState(
    val myDeviceName: String = "",
    val connectionState: ConnectionState = ConnectionState.Idle,
    val discoveredPeers: List<PeerDevice> = emptyList(),
    val discoveredLanPeers: List<LanPeerDevice> = emptyList(),
    val starTopologyGuests: List<ConnectedGuestClient> = emptyList(),
    val clockOffsetMs: Long = 0L,
    val rttMs: Long = 0L,
    val isSynchronized: Boolean = false
)

@HiltViewModel
class PairingViewModel @Inject constructor(
    private val connectionManager: ConnectionManager,
    private val nsdManagerWrapper: NsdManagerWrapper,
    private val starTopologyManager: StarTopologyManager,
    private val clockSyncManager: ClockSyncManager,
    private val autoReconnectManager: AutoReconnectManager,
    private val deviceNameManager: DeviceNameManager
) : ViewModel() {

    val pendingPairingRequest: StateFlow<SyncMessage.ConnectionRequest?> = connectionManager.pendingPairingRequest

    private val connectionMetricsFlow = combine(
        clockSyncManager.clockOffsetNano,
        clockSyncManager.roundTripTimeNano,
        clockSyncManager.isSynchronized
    ) { offsetNano, rttNano, isSync ->
        Triple(offsetNano / 1_000_000L, rttNano / 1_000_000L, isSync)
    }

    private val peersFlow = combine(
        connectionManager.discoveredPeers,
        nsdManagerWrapper.discoveredLanPeers,
        deviceNameManager.deviceName
    ) { peers, lanPeers, myName ->
        val filteredLanPeers = lanPeers.filterNot {
            it.serviceName.equals(myName, ignoreCase = true) || it.serviceName.contains(myName, ignoreCase = true)
        }
        Pair(peers, filteredLanPeers)
    }

    val uiState: StateFlow<PairingUiState> = combine(
        deviceNameManager.deviceName,
        connectionManager.connectionState,
        peersFlow,
        starTopologyManager.connectedGuests,
        connectionMetricsFlow
    ) { myName, connState, (peers, filteredLanPeers), starGuests, (offsetMs, rttMs, isSync) ->
        PairingUiState(
            myDeviceName = myName,
            connectionState = connState,
            discoveredPeers = peers,
            discoveredLanPeers = filteredLanPeers,
            starTopologyGuests = starGuests,
            clockOffsetMs = offsetMs,
            rttMs = rttMs,
            isSynchronized = isSync
        )
    }.stateIn(viewModelScope, SharingStarted.Lazily, PairingUiState())

    fun startDiscovery() {
        val myName = deviceNameManager.getDeviceName()
        connectionManager.startPeerDiscovery()
        nsdManagerWrapper.startDiscovery()
        nsdManagerWrapper.registerService(8888, myName)
        Timber.i("Started discovery and registered mDNS LAN service as '$myName'")
    }

    fun updateDeviceName(newName: String) {
        deviceNameManager.setDeviceName(newName)
        val updatedName = deviceNameManager.getDeviceName()
        nsdManagerWrapper.registerService(8888, updatedName)
    }

    fun connectToPeer(device: PeerDevice) {
        connectionManager.connectToPeer(device)
    }

    fun connectToLanPeer(lanPeer: LanPeerDevice) {
        connectionManager.connectToLanPeer(lanPeer)
    }

    fun pairAllLanPeers() {
        val currentLanPeers = uiState.value.discoveredLanPeers
        if (currentLanPeers.isEmpty()) return
        Timber.i("Pairing all ${currentLanPeers.size} discovered LAN peers simultaneously as Star Host")
        currentLanPeers.forEach { lanPeer ->
            connectionManager.connectToLanPeer(lanPeer)
        }
    }

    fun respondToPairingRequest(accepted: Boolean) {
        connectionManager.respondToPairingRequest(accepted)
    }

    fun disconnect() {
        connectionManager.disconnect()
        starTopologyManager.stopStarTopologyHost()
        nsdManagerWrapper.stopDiscovery()
        nsdManagerWrapper.unregisterService()
        autoReconnectManager.reset()
    }
}
