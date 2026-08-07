package com.syncplay.app.feature.pairing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncplay.app.sync.clock.ClockSyncManager
import com.syncplay.app.sync.connection.AutoReconnectManager
import com.syncplay.app.sync.connection.ConnectedGuestClient
import com.syncplay.app.sync.connection.ConnectionManager
import com.syncplay.app.sync.connection.ConnectionState
import com.syncplay.app.sync.connection.LanPeerDevice
import com.syncplay.app.sync.connection.NsdManagerWrapper
import com.syncplay.app.sync.connection.PeerDevice
import com.syncplay.app.sync.connection.StarTopologyManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class PairingUiState(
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
    private val autoReconnectManager: AutoReconnectManager
) : ViewModel() {

    private val connectionMetricsFlow = combine(
        clockSyncManager.clockOffsetNano,
        clockSyncManager.roundTripTimeNano,
        clockSyncManager.isSynchronized
    ) { offsetNano, rttNano, isSync ->
        Triple(offsetNano / 1_000_000L, rttNano / 1_000_000L, isSync)
    }

    val uiState: StateFlow<PairingUiState> = combine(
        connectionManager.connectionState,
        connectionManager.discoveredPeers,
        nsdManagerWrapper.discoveredLanPeers,
        starTopologyManager.connectedGuests,
        connectionMetricsFlow
    ) { connState, peers, lanPeers, starGuests, (offsetMs, rttMs, isSync) ->
        PairingUiState(
            connectionState = connState,
            discoveredPeers = peers,
            discoveredLanPeers = lanPeers,
            starTopologyGuests = starGuests,
            clockOffsetMs = offsetMs,
            rttMs = rttMs,
            isSynchronized = isSync
        )
    }.stateIn(viewModelScope, SharingStarted.Lazily, PairingUiState())

    fun startDiscovery() {
        connectionManager.startPeerDiscovery()
        nsdManagerWrapper.startDiscovery()
        nsdManagerWrapper.registerService(8888, "MyDevice")
    }

    fun connectToPeer(device: PeerDevice) {
        connectionManager.connectToPeer(device)
    }

    fun disconnect() {
        connectionManager.disconnect()
        starTopologyManager.stopStarTopologyHost()
        nsdManagerWrapper.stopDiscovery()
        nsdManagerWrapper.unregisterService()
        autoReconnectManager.reset()
    }
}
