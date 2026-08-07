package com.syncplay.app.feature.pairing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.syncplay.app.core.connection.DeviceNameManager
import com.syncplay.app.core.database.SessionHistoryEntity
import com.syncplay.app.core.session.AppMode
import com.syncplay.app.feature.queue.QueueCoordinator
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
    val appMode: AppMode = AppMode.LOCAL,
    val activeSession: SessionHistoryEntity? = null,
    val currentSessionTitle: String? = null,
    val connectionState: ConnectionState = ConnectionState.Idle,
    val discoveredPeers: List<PeerDevice> = emptyList(),
    val discoveredLanPeers: List<LanPeerDevice> = emptyList(),
    val starTopologyGuests: List<ConnectedGuestClient> = emptyList(),
    val clockOffsetMs: Long = 0L,
    val rttMs: Long = 0L,
    val isSynchronized: Boolean = false
)

private data class SessionTuple(
    val appMode: AppMode,
    val activeSession: SessionHistoryEntity?,
    val currentTitle: String?
)

private data class NetworkMetricsTuple(
    val starGuests: List<ConnectedGuestClient>,
    val offsetMs: Long,
    val rttMs: Long,
    val isSync: Boolean
)

@HiltViewModel
class PairingViewModel @Inject constructor(
    private val connectionManager: ConnectionManager,
    private val nsdManagerWrapper: NsdManagerWrapper,
    private val starTopologyManager: StarTopologyManager,
    private val clockSyncManager: ClockSyncManager,
    private val autoReconnectManager: AutoReconnectManager,
    private val deviceNameManager: DeviceNameManager,
    private val queueCoordinator: QueueCoordinator
) : ViewModel() {

    val pendingPairingRequest: StateFlow<SyncMessage.ConnectionRequest?> = connectionManager.pendingPairingRequest

    private val connectionMetricsFlow = combine(
        clockSyncManager.clockOffsetNano,
        clockSyncManager.roundTripTimeNano,
        clockSyncManager.isSynchronized
    ) { offsetNano, rttNano, isSync ->
        Triple(offsetNano / 1_000_000L, rttNano / 1_000_000L, isSync)
    }

    private val networkMetricsFlow = combine(
        starTopologyManager.connectedGuests,
        connectionMetricsFlow
    ) { starGuests, (offsetMs, rttMs, isSync) ->
        NetworkMetricsTuple(starGuests, offsetMs, rttMs, isSync)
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

    private val sessionStateFlow = combine(
        queueCoordinator.appMode,
        queueCoordinator.activeSession,
        queueCoordinator.currentSessionTitle
    ) { mode, active, title ->
        SessionTuple(mode, active, title)
    }

    val uiState: StateFlow<PairingUiState> = combine(
        deviceNameManager.deviceName,
        connectionManager.connectionState,
        peersFlow,
        networkMetricsFlow,
        sessionStateFlow
    ) { myName, connState, (peers, filteredLanPeers), netMetrics, sess ->
        PairingUiState(
            myDeviceName = myName,
            appMode = sess.appMode,
            activeSession = sess.activeSession,
            currentSessionTitle = sess.currentTitle,
            connectionState = connState,
            discoveredPeers = peers,
            discoveredLanPeers = filteredLanPeers,
            starTopologyGuests = netMetrics.starGuests,
            clockOffsetMs = netMetrics.offsetMs,
            rttMs = netMetrics.rttMs,
            isSynchronized = netMetrics.isSync
        )
    }.stateIn(viewModelScope, SharingStarted.Lazily, PairingUiState())

    fun setAppMode(mode: AppMode) {
        queueCoordinator.setAppMode(mode)
        if (mode == AppMode.P2P_GROUP) {
            startDiscovery()
        }
    }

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

    fun ensureHostSessionCreated(customTitle: String? = null): SessionHistoryEntity {
        val active = queueCoordinator.activeSession.value
        if (active != null) return active
        val defaultName = customTitle ?: "${deviceNameManager.getDeviceName()}'s Party 🎉"
        return queueCoordinator.createHostSession(defaultName)
    }

    fun createHostSession(sessionTitle: String) {
        queueCoordinator.createHostSession(sessionTitle)
    }

    fun renameSession(newTitle: String) {
        queueCoordinator.renameSession(newTitle)
    }

    fun leaveOrEndSession() {
        queueCoordinator.leaveOrEndSession()
    }

    fun connectToPeer(device: PeerDevice) {
        ensureHostSessionCreated()
        connectionManager.connectToPeer(device)
    }

    fun connectToLanPeer(lanPeer: LanPeerDevice) {
        ensureHostSessionCreated()
        connectionManager.connectToLanPeer(lanPeer)
    }

    fun pairAllLanPeers() {
        val currentLanPeers = uiState.value.discoveredLanPeers
        if (currentLanPeers.isEmpty()) return
        ensureHostSessionCreated()
        Timber.i("Pairing all ${currentLanPeers.size} discovered LAN peers simultaneously as Star Host")
        currentLanPeers.forEach { lanPeer ->
            connectionManager.connectToLanPeer(lanPeer)
        }
    }

    fun respondToPairingRequest(accepted: Boolean) {
        connectionManager.respondToPairingRequest(accepted)
    }

    fun disconnect() {
        queueCoordinator.leaveOrEndSession()
        connectionManager.disconnect()
        starTopologyManager.stopStarTopologyHost()
        nsdManagerWrapper.stopDiscovery()
        nsdManagerWrapper.unregisterService()
        autoReconnectManager.reset()
    }
}
