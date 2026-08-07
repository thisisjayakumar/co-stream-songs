package com.syncplay.app.feature.nowplaying

import com.syncplay.app.core.database.TrackEntity
import com.syncplay.app.core.media.PlaybackManager
import com.syncplay.app.core.media.PlaybackState
import com.syncplay.app.core.session.AppMode
import com.syncplay.app.feature.library.MusicLibraryRepository
import com.syncplay.app.feature.queue.QueueCoordinator
import com.syncplay.app.sync.connection.ConnectionManager
import com.syncplay.app.sync.connection.ConnectionState
import com.syncplay.app.sync.coordinator.SyncCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class NowPlayingViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var mockPlaybackManager: PlaybackManager
    private lateinit var mockSyncCoordinator: SyncCoordinator
    private lateinit var mockRepository: MusicLibraryRepository
    private lateinit var mockConnectionManager: ConnectionManager
    private lateinit var mockQueueCoordinator: QueueCoordinator

    private val sampleTrack1 = TrackEntity("1", "Track One", "Artist A", "Album A", 180000L, "uri1", "hash1", 1000L)
    private val sampleTrack2 = TrackEntity("2", "Track Two", "Artist B", "Album B", 200000L, "uri2", "hash2", 2000L)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        mockPlaybackManager = mock()
        mockSyncCoordinator = mock()
        mockRepository = mock()
        mockConnectionManager = mock()
        mockQueueCoordinator = mock()

        whenever(mockPlaybackManager.playbackState).thenReturn(MutableStateFlow(PlaybackState(currentTrack = sampleTrack1, isPlaying = true, positionMs = 1000L)))
        whenever(mockSyncCoordinator.currentDriftMs).thenReturn(MutableStateFlow(0L))
        whenever(mockRepository.tracks).thenReturn(MutableStateFlow(listOf(sampleTrack1, sampleTrack2)))
        whenever(mockConnectionManager.connectionState).thenReturn(MutableStateFlow(ConnectionState.Idle))
        whenever(mockQueueCoordinator.appMode).thenReturn(MutableStateFlow(AppMode.LOCAL))
        whenever(mockQueueCoordinator.activeSession).thenReturn(MutableStateFlow(null))
        whenever(mockQueueCoordinator.currentSessionTitle).thenReturn(MutableStateFlow(null))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testTogglePlayPause_whenPlaying_initiatesSyncedPause() {
        val viewModel = NowPlayingViewModel(mockPlaybackManager, mockSyncCoordinator, mockRepository, mockConnectionManager, mockQueueCoordinator)
        viewModel.togglePlayPause()

        verify(mockSyncCoordinator).initiateSyncedPause()
    }

    @Test
    fun testPlayNextTrack_advancesToNextTrackInRepository() = runTest {
        val viewModel = NowPlayingViewModel(mockPlaybackManager, mockSyncCoordinator, mockRepository, mockConnectionManager, mockQueueCoordinator)
        viewModel.playNextTrack()
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockSyncCoordinator).initiateSyncedPlay(sampleTrack2, 0L)
    }

    @Test
    fun testPlayPreviousTrack_whenPositionGreaterThan3s_seeksToStart() = runTest {
        whenever(mockPlaybackManager.playbackState).thenReturn(MutableStateFlow(PlaybackState(currentTrack = sampleTrack2, positionMs = 5000L)))

        val viewModel = NowPlayingViewModel(mockPlaybackManager, mockSyncCoordinator, mockRepository, mockConnectionManager, mockQueueCoordinator)
        viewModel.playPreviousTrack()
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockSyncCoordinator).initiateSyncedSeek(0L)
    }

    @Test
    fun testPlayPreviousTrack_whenPositionLessThan3s_skipsToPreviousTrack() = runTest {
        whenever(mockPlaybackManager.playbackState).thenReturn(MutableStateFlow(PlaybackState(currentTrack = sampleTrack2, positionMs = 1000L)))

        val viewModel = NowPlayingViewModel(mockPlaybackManager, mockSyncCoordinator, mockRepository, mockConnectionManager, mockQueueCoordinator)
        viewModel.playPreviousTrack()
        testDispatcher.scheduler.advanceUntilIdle()

        verify(mockSyncCoordinator).initiateSyncedPlay(sampleTrack1, 0L)
    }
}
