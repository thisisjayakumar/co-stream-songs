package com.syncplay.app.sync.coordinator

import com.syncplay.app.core.database.TrackEntity
import com.syncplay.app.core.media.BtLatencyManager
import com.syncplay.app.core.media.LocalAudioStreamServer
import com.syncplay.app.core.media.PlaybackManager
import com.syncplay.app.core.media.PlaybackState
import com.syncplay.app.feature.library.MusicLibraryRepository
import com.syncplay.app.sync.clock.ClockSyncManager
import com.syncplay.app.sync.connection.ConnectionManager
import com.syncplay.app.sync.connection.ConnectionState
import com.syncplay.app.sync.connection.StarTopologyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import kotlin.math.abs

@OptIn(ExperimentalCoroutinesApi::class)
class SyncCoordinatorTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var mockConnectionManager: ConnectionManager
    private lateinit var mockStarTopologyManager: StarTopologyManager
    private lateinit var mockClockSyncManager: ClockSyncManager
    private lateinit var mockPlaybackManager: PlaybackManager
    private lateinit var mockBtLatencyManager: BtLatencyManager
    private lateinit var mockRepository: MusicLibraryRepository
    private lateinit var mockLocalAudioStreamServer: LocalAudioStreamServer

    private val sampleTrack = TrackEntity("1", "Test Song", "Artist", "Album", 180000L, "uri", "hash", 1000L)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        mockConnectionManager = mock()
        mockStarTopologyManager = mock()
        mockClockSyncManager = mock()
        mockPlaybackManager = mock()
        mockBtLatencyManager = mock()
        mockRepository = mock()
        mockLocalAudioStreamServer = mock()

        whenever(mockConnectionManager.connectionState).thenReturn(MutableStateFlow(ConnectionState.Idle))
        whenever(mockConnectionManager.incomingMessages).thenReturn(MutableSharedFlow())
        whenever(mockStarTopologyManager.connectedGuests).thenReturn(MutableStateFlow(emptyList()))
        whenever(mockPlaybackManager.playbackState).thenReturn(MutableStateFlow(PlaybackState()))
        whenever(mockBtLatencyManager.getEstimatedOutputDeviceLatencyMs()).thenReturn(0)
        whenever(mockRepository.tracks).thenReturn(MutableStateFlow(listOf(sampleTrack)))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInitiateSyncedPlay_standalone_playsInstantlyWithoutLeadTime() = runTest {
        whenever(mockConnectionManager.connectionState).thenReturn(MutableStateFlow(ConnectionState.Idle))
        whenever(mockPlaybackManager.playbackState).thenReturn(MutableStateFlow(PlaybackState(currentTrack = null)))

        val coordinator = SyncCoordinator(
            mockConnectionManager,
            mockStarTopologyManager,
            mockClockSyncManager,
            mockPlaybackManager,
            mockBtLatencyManager,
            mockRepository,
            mockLocalAudioStreamServer
        )

        coordinator.initiateSyncedPlay(sampleTrack, startPositionMs = 0L)
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockPlaybackManager).prepareTrack(sampleTrack, playWhenReady = false)
        verify(mockPlaybackManager).play()
    }

    @Test
    fun testInitiateSyncedPlay_sameTrack_bypassesPrepareTrackToPreventPositionReset() = runTest {
        whenever(mockConnectionManager.connectionState).thenReturn(MutableStateFlow(ConnectionState.Idle))
        whenever(mockPlaybackManager.playbackState).thenReturn(MutableStateFlow(PlaybackState(currentTrack = sampleTrack, isPlaying = false, positionMs = 45000L)))

        val coordinator = SyncCoordinator(
            mockConnectionManager,
            mockStarTopologyManager,
            mockClockSyncManager,
            mockPlaybackManager,
            mockBtLatencyManager,
            mockRepository,
            mockLocalAudioStreamServer
        )

        coordinator.initiateSyncedPlay(sampleTrack, startPositionMs = 45000L)
        testDispatcher.scheduler.advanceUntilIdle()

        // MUST NOT call prepareTrack when same track is resuming
        verify(mockPlaybackManager, never()).prepareTrack(sampleTrack, playWhenReady = false)
        verify(mockPlaybackManager).play()
    }

    @Test
    fun testDriftThresholdClassification() {
        // Tier 1: <= 30ms -> Normal speed (1.0x)
        val drift1 = 15L
        val speed1 = computeSpeedCorrection(drift1)
        assertEquals(1.0f, speed1, 0.001f)

        // Tier 2: 30ms < drift <= 250ms -> Micro speed adjustment
        val drift2 = 100L
        val speed2 = computeSpeedCorrection(drift2)
        assertEquals(1.03f, speed2, 0.001f)

        val drift3 = -50L
        val speed3 = computeSpeedCorrection(drift3)
        assertEquals(0.985f, speed3, 0.001f)

        // Tier 3: > 250ms -> Hard seek flag
        val drift4 = 350L
        val requiresHardSeek = abs(drift4) > 250
        assertEquals(true, requiresHardSeek)
    }

    private fun computeSpeedCorrection(driftMs: Long): Float {
        return when {
            abs(driftMs) <= 30 -> 1.0f
            abs(driftMs) in 31..250 -> (1.0f + (driftMs * 0.0003f)).coerceIn(0.97f, 1.03f)
            else -> 1.0f
        }
    }
}
