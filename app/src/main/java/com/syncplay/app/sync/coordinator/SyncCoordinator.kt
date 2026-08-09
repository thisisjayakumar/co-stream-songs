package com.syncplay.app.sync.coordinator

import android.net.Uri
import com.syncplay.app.core.database.TrackEntity
import com.syncplay.app.core.media.BtLatencyManager
import com.syncplay.app.core.media.LocalAudioStreamServer
import com.syncplay.app.core.media.PlaybackManager
import com.syncplay.app.feature.library.MusicLibraryRepository
import com.syncplay.app.sync.clock.ClockSyncManager
import com.syncplay.app.sync.connection.ConnectionManager
import com.syncplay.app.sync.connection.ConnectionState
import com.syncplay.app.sync.connection.StarTopologyManager
import com.syncplay.app.sync.protocol.SyncMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class SyncCoordinator @Inject constructor(
    private val connectionManager: ConnectionManager,
    private val starTopologyManager: StarTopologyManager,
    private val clockSyncManager: ClockSyncManager,
    private val playbackManager: PlaybackManager,
    private val btLatencyManager: BtLatencyManager,
    private val repository: MusicLibraryRepository,
    private val localAudioStreamServer: LocalAudioStreamServer
) {
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private val _currentDriftMs = MutableStateFlow(0L)
    val currentDriftMs: StateFlow<Long> = _currentDriftMs.asStateFlow()

    private var pingLoopJob: Job? = null
    private var heartbeatLoopJob: Job? = null
    private var scheduledPlayJob: Job? = null

    init {
        // Observe single P2P incoming sync messages
        scope.launch {
            connectionManager.incomingMessages.collect { message ->
                handleIncomingMessage(message)
            }
        }

        // Start Star Topology host server
        starTopologyManager.startStarTopologyHost { guestId, msg ->
            handleStarTopologyMessage(guestId, msg)
        }

        // Observe connection state to start/stop sync loops
        scope.launch {
            connectionManager.connectionState.collect { state ->
                when (state) {
                    is ConnectionState.ConnectedHost -> {
                        startPingLoop()
                        startHeartbeatLoop()
                        localAudioStreamServer.startServer()
                    }
                    is ConnectionState.ConnectedGuest -> {
                        startPingLoop()
                        stopHeartbeatLoop()
                    }
                    else -> {
                        stopPingLoop()
                        stopHeartbeatLoop()
                        clockSyncManager.reset()
                        localAudioStreamServer.stopServer()
                    }
                }
            }
        }
    }

    private fun startPingLoop() {
        stopPingLoop()
        pingLoopJob = scope.launch {
            while (true) {
                val t1 = clockSyncManager.getLocalMonotonicNano()
                val ping = SyncMessage.SyncPing(t1LocalNano = t1)
                connectionManager.sendMessage(ping)
                starTopologyManager.broadcastToAllGuests(ping)
                delay(2000)
            }
        }
    }

    private fun stopPingLoop() {
        pingLoopJob?.cancel()
        pingLoopJob = null
    }

    private fun startHeartbeatLoop() {
        stopHeartbeatLoop()
        heartbeatLoopJob = scope.launch {
            while (true) {
                val state = playbackManager.playbackState.value
                if (state.isPlaying && state.currentTrack != null) {
                    val msg = SyncMessage.Heartbeat(
                        trackId = state.currentTrack.id,
                        positionMs = state.positionMs,
                        clockTimeNano = clockSyncManager.getLocalMonotonicNano(),
                        playbackSpeed = state.playbackSpeed
                    )
                    connectionManager.sendMessage(msg)
                    starTopologyManager.broadcastToAllGuests(msg)
                }
                delay(3000)
            }
        }
    }

    private fun stopHeartbeatLoop() {
        heartbeatLoopJob?.cancel()
        heartbeatLoopJob = null
    }

    /**
     * Initiates synchronized start for a track across connected devices (or plays instantly if standalone).
     */
    fun initiateSyncedPlay(track: TrackEntity, startPositionMs: Long = 0L) {
        val currentTrack = playbackManager.playbackState.value.currentTrack
        val isSameTrack = currentTrack?.id == track.id
        val connectionState = connectionManager.connectionState.value
        val isConnected = connectionState is ConnectionState.ConnectedHost || connectionState is ConnectionState.ConnectedGuest

        if (!isSameTrack) {
            playbackManager.prepareTrack(track, playWhenReady = false)
        }

        if (!isConnected) {
            // Standalone mode: Play instantly with 0ms delay!
            if (!isSameTrack && startPositionMs > 0L) {
                playbackManager.seekTo(startPositionMs)
            }
            playbackManager.play()
            return
        }

        // Host: Activate local HTTP Audio Stream Server for track
        try {
            val uri = Uri.parse(track.contentUri)
            localAudioStreamServer.setServingTrack(track.id, uri)
        } catch (e: Exception) {
            Timber.e(e, "Failed to set serving track for HTTP streaming")
        }

        // P2P Synced mode: 200ms lead time for fast network packet distribution
        val leadTimeNano = 200_000_000L
        val localStartClock = clockSyncManager.getLocalMonotonicNano() + leadTimeNano

        val hostIp = connectionManager.getLocalIpAddress()
        val streamUrl = "http://$hostIp:8890/stream?trackId=${track.id}"

        val loadMsg = SyncMessage.LoadTrack(
            trackId = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs,
            hash = track.hash,
            fileSizeBytes = track.fileSizeBytes,
            streamUrl = streamUrl
        )

        val playMsg = SyncMessage.PlayAt(
            trackId = track.id,
            startPositionMs = startPositionMs,
            targetClockNano = localStartClock
        )

        connectionManager.sendMessage(loadMsg)
        connectionManager.sendMessage(playMsg)

        starTopologyManager.broadcastToAllGuests(loadMsg)
        starTopologyManager.broadcastToAllGuests(playMsg)

        scheduleLocalPlayAt(localStartClock, startPositionMs, seekToPosition = !isSameTrack)
    }

    fun initiateSyncedPause() {
        val connectionState = connectionManager.connectionState.value
        val isConnected = connectionState is ConnectionState.ConnectedHost || connectionState is ConnectionState.ConnectedGuest

        if (!isConnected) {
            // Standalone mode: Pause instantly with 0ms delay!
            playbackManager.pause()
            return
        }

        val leadTimeNano = 100_000_000L
        val localClock = clockSyncManager.getLocalMonotonicNano() + leadTimeNano

        val pauseMsg = SyncMessage.PauseAt(targetClockNano = localClock)
        connectionManager.sendMessage(pauseMsg)
        starTopologyManager.broadcastToAllGuests(pauseMsg)

        scheduleLocalPauseAt(localClock)
    }

    fun initiateSyncedSeek(targetPositionMs: Long) {
        val leadTimeNano = 500_000_000L
        val localClock = clockSyncManager.getLocalMonotonicNano() + leadTimeNano

        val seekMsg = SyncMessage.SeekTo(
            targetPositionMs = targetPositionMs,
            targetClockNano = localClock
        )
        connectionManager.sendMessage(seekMsg)
        starTopologyManager.broadcastToAllGuests(seekMsg)

        scheduleLocalSeekAt(localClock, targetPositionMs)
    }

    private fun handleStarTopologyMessage(guestId: String, msg: SyncMessage) {
        when (msg) {
            is SyncMessage.SyncPing -> {
                val t2 = clockSyncManager.getLocalMonotonicNano()
                val t3 = clockSyncManager.getLocalMonotonicNano()
                val pong = SyncMessage.SyncPong(
                    t1LocalNano = msg.t1LocalNano,
                    t2RemoteNano = t2,
                    t3RemoteNano = t3
                )
                starTopologyManager.sendMessageToGuest(guestId, pong)
            }
            is SyncMessage.SyncPong -> {
                val t4 = clockSyncManager.getLocalMonotonicNano()
                val rtt = (t4 - msg.t1LocalNano) - (msg.t3RemoteNano - msg.t2RemoteNano)
                val offset = ((msg.t2RemoteNano - msg.t1LocalNano) + (msg.t3RemoteNano - t4)) / 2
                starTopologyManager.updateGuestMetrics(guestId, offset / 1_000_000L, rtt / 1_000_000L)
            }
            is SyncMessage.LoadTrack -> {
                handleIncomingLoadTrack(msg)
            }
            else -> {}
        }
    }

    private fun handleIncomingMessage(msg: SyncMessage) {
        when (msg) {
            is SyncMessage.SyncPing -> {
                val t2 = clockSyncManager.getLocalMonotonicNano()
                val t3 = clockSyncManager.getLocalMonotonicNano()
                connectionManager.sendMessage(
                    SyncMessage.SyncPong(
                        t1LocalNano = msg.t1LocalNano,
                        t2RemoteNano = t2,
                        t3RemoteNano = t3
                    )
                )
            }
            is SyncMessage.SyncPong -> {
                val t4 = clockSyncManager.getLocalMonotonicNano()
                clockSyncManager.processSyncPong(
                    t1Nano = msg.t1LocalNano,
                    t2Nano = msg.t2RemoteNano,
                    t3Nano = msg.t3RemoteNano,
                    t4Nano = t4
                )
            }
            is SyncMessage.LoadTrack -> {
                handleIncomingLoadTrack(msg)
            }
            is SyncMessage.PlayAt -> {
                val guestLocalTargetClock = clockSyncManager.remoteToLocalNano(msg.targetClockNano)
                scheduleLocalPlayAt(guestLocalTargetClock, msg.startPositionMs)
            }
            is SyncMessage.PauseAt -> {
                val guestLocalTargetClock = clockSyncManager.remoteToLocalNano(msg.targetClockNano)
                scheduleLocalPauseAt(guestLocalTargetClock)
            }
            is SyncMessage.SeekTo -> {
                val guestLocalTargetClock = clockSyncManager.remoteToLocalNano(msg.targetClockNano)
                scheduleLocalSeekAt(guestLocalTargetClock, msg.targetPositionMs)
            }
            is SyncMessage.Heartbeat -> {
                processHeartbeatAndCorrectDrift(msg)
            }
            else -> {}
        }
    }

    private fun handleIncomingLoadTrack(msg: SyncMessage.LoadTrack) {
        scope.launch {
            val currentTrack = playbackManager.playbackState.value.currentTrack
            if (currentTrack?.id == msg.trackId) {
                Timber.d("LoadTrack: Track '${msg.title}' already loaded on guest.")
                return@launch
            }

            Timber.i("Guest processing LoadTrack: '${msg.title}' by '${msg.artist}' (ID: ${msg.trackId})")
            val localTracks = repository.tracks.firstOrNull() ?: emptyList()
            val matchingLocal = localTracks.firstOrNull { it.id == msg.trackId }
                ?: localTracks.firstOrNull { it.hash.isNotBlank() && it.hash == msg.hash }
                ?: localTracks.firstOrNull { it.title.equals(msg.title, ignoreCase = true) }
                ?: localTracks.firstOrNull { it.title.contains(msg.title, ignoreCase = true) || msg.title.contains(it.title, ignoreCase = true) }

            val remoteHostIp = connectionManager.getRemoteHostIp()
            val resolvedStreamUrl = if (!remoteHostIp.isNullOrBlank() && msg.streamUrl.isNotBlank()) {
                msg.streamUrl.replace("127.0.0.1", remoteHostIp).replace("localhost", remoteHostIp)
            } else {
                msg.streamUrl
            }

            val uriToUse = if (matchingLocal != null) {
                Timber.i("Guest matched local audio file: '${matchingLocal.title}' (${matchingLocal.contentUri})")
                matchingLocal.contentUri
            } else if (resolvedStreamUrl.isNotBlank()) {
                Timber.i("Guest loading HTTP audio stream URL: $resolvedStreamUrl")
                resolvedStreamUrl
            } else {
                Timber.i("Guest track fallback demo stream.")
                "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3"
            }

            val trackToPrepare = TrackEntity(
                id = msg.trackId,
                title = msg.title,
                artist = msg.artist,
                album = msg.album,
                durationMs = msg.durationMs,
                contentUri = uriToUse,
                hash = msg.hash,
                fileSizeBytes = msg.fileSizeBytes
            )

            playbackManager.prepareTrack(trackToPrepare, playWhenReady = false)
        }
    }

    private fun scheduleLocalPlayAt(targetClockNano: Long, startPositionMs: Long, seekToPosition: Boolean = true) {
        scheduledPlayJob?.cancel()
        scheduledPlayJob = scope.launch {
            val btOffsetMs = btLatencyManager.getEstimatedOutputDeviceLatencyMs()
            val adjustedTargetClockNano = targetClockNano - (btOffsetMs * 1_000_000L)

            val currentNano = clockSyncManager.getLocalMonotonicNano()
            val delayNs = adjustedTargetClockNano - currentNano
            val delayMs = (delayNs / 1_000_000L).coerceAtLeast(0L)

            Timber.i("Scheduled play in ${delayMs}ms (BT latency adjustment: ${btOffsetMs}ms)")
            if (delayMs > 0L) {
                delay(delayMs)
            }
            if (seekToPosition && startPositionMs > 0L) {
                playbackManager.seekTo(startPositionMs)
            }
            playbackManager.play()
        }
    }

    private fun scheduleLocalPauseAt(targetClockNano: Long) {
        scope.launch {
            val currentNano = clockSyncManager.getLocalMonotonicNano()
            val delayMs = ((targetClockNano - currentNano) / 1_000_000L).coerceAtLeast(0L)
            delay(delayMs)
            playbackManager.pause()
        }
    }

    private fun scheduleLocalSeekAt(targetClockNano: Long, targetPositionMs: Long) {
        scope.launch {
            val currentNano = clockSyncManager.getLocalMonotonicNano()
            val delayMs = ((targetClockNano - currentNano) / 1_000_000L).coerceAtLeast(0L)
            delay(delayMs)
            playbackManager.seekTo(targetPositionMs)
        }
    }

    private fun processHeartbeatAndCorrectDrift(msg: SyncMessage.Heartbeat) {
        val currentTrack = playbackManager.playbackState.value.currentTrack
        if (currentTrack == null || currentTrack.id != msg.trackId) {
            // Track is not yet loaded into ExoPlayer on guest! Don't process drift until track is prepared.
            return
        }

        val nowNano = clockSyncManager.getLocalMonotonicNano()
        val hostClockLocalNano = clockSyncManager.remoteToLocalNano(msg.clockTimeNano)
        val elapsedSinceHeartbeatMs = (nowNano - hostClockLocalNano) / 1_000_000L

        val expectedPositionMs = msg.positionMs + (elapsedSinceHeartbeatMs * msg.playbackSpeed).toLong()
        val actualPositionMs = playbackManager.getCurrentPositionMs()

        val btOffsetMs = btLatencyManager.getEstimatedOutputDeviceLatencyMs()
        val compensatedActualPosMs = actualPositionMs + btOffsetMs

        val driftMs = expectedPositionMs - compensatedActualPosMs
        _currentDriftMs.value = driftMs

        when {
            abs(driftMs) <= 30 -> {
                playbackManager.setPlaybackSpeed(1.0f)
            }
            abs(driftMs) in 31..250 -> {
                val speedCorrection = 1.0f + (driftMs * 0.0003f)
                val clampedSpeed = speedCorrection.coerceIn(0.97f, 1.03f)
                playbackManager.setPlaybackSpeed(clampedSpeed)
            }
            abs(driftMs) > 250 -> {
                playbackManager.setPlaybackSpeed(1.0f)
                playbackManager.seekTo(expectedPositionMs)
            }
        }
    }
}
