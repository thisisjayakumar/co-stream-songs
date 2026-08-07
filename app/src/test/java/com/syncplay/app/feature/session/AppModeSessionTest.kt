package com.syncplay.app.feature.session

import com.syncplay.app.core.connection.DeviceNameManager
import com.syncplay.app.core.database.ChatMessageDao
import com.syncplay.app.core.database.SessionHistoryDao
import com.syncplay.app.core.session.AppMode
import com.syncplay.app.feature.queue.QueueCoordinator
import com.syncplay.app.sync.connection.ConnectionManager
import com.syncplay.app.sync.connection.StarTopologyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.kotlin.any

@OptIn(ExperimentalCoroutinesApi::class)
class AppModeSessionTest {

    private val testDispatcher = StandardTestDispatcher()

    private val connectionManager: ConnectionManager = mock()
    private val starTopologyManager: StarTopologyManager = mock()
    private val chatMessageDao: ChatMessageDao = mock()
    private val sessionHistoryDao: SessionHistoryDao = mock()
    private val deviceNameManager: DeviceNameManager = mock()

    private lateinit var coordinator: QueueCoordinator

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        `when`(connectionManager.incomingMessages).thenReturn(MutableSharedFlow())
        `when`(chatMessageDao.getAllMessages()).thenReturn(flowOf(emptyList()))
        `when`(sessionHistoryDao.getAllSessions()).thenReturn(flowOf(emptyList()))
        `when`(deviceNameManager.getDeviceName()).thenReturn("TestHostDevice")

        coordinator = QueueCoordinator(
            connectionManager = connectionManager,
            starTopologyManager = starTopologyManager,
            chatMessageDao = chatMessageDao,
            sessionHistoryDao = sessionHistoryDao,
            deviceNameManager = deviceNameManager
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testDefaultStateHasNoActiveSession() {
        assertEquals(AppMode.LOCAL, coordinator.appMode.value)
        assertNull(coordinator.activeSession.value)
        assertNull(coordinator.currentSessionTitle.value)
    }

    @Test
    fun testCreateHostSession() = runTest {
        val session = coordinator.createHostSession("Friday Night Jams 🎸")

        assertEquals("Friday Night Jams 🎸", session.sessionTitle)
        assertEquals("TestHostDevice", session.hostName)
        assertEquals("Friday Night Jams 🎸", coordinator.currentSessionTitle.value)
        assertEquals(session, coordinator.activeSession.value)
        Thread.sleep(100)

        verify(sessionHistoryDao).insertSession(any())
    }

    @Test
    fun testRenameSession() = runTest {
        coordinator.createHostSession("Party A")
        coordinator.renameSession("Party B 🎉")

        assertEquals("Party B 🎉", coordinator.currentSessionTitle.value)
        assertEquals("Party B 🎉", coordinator.activeSession.value?.sessionTitle)
    }

    @Test
    fun testLeaveOrEndSession() = runTest {
        coordinator.createHostSession("Temp Session")
        assertNotNull(coordinator.activeSession.value)

        coordinator.leaveOrEndSession()

        assertNull(coordinator.activeSession.value)
        assertNull(coordinator.currentSessionTitle.value)
    }

    @Test
    fun testRecordTrackPlayedOnlyWhenSessionActive() = runTest {
        // Without active session (Local mode)
        coordinator.recordTrackPlayedInSession("Song Single", "Artist A")

        // With active session
        coordinator.createHostSession("P2P Session")
        coordinator.recordTrackPlayedInSession("Song P2P", "Artist B")
        Thread.sleep(100)

        verify(sessionHistoryDao).insertSessionTrack(any())
    }
}
