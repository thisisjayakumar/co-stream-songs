package com.syncplay.app.sync.connection

import android.content.Context
import com.syncplay.app.core.connection.DeviceNameManager
import com.syncplay.app.sync.protocol.ProtocolSerializer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionManagerTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var mockContext: Context
    private lateinit var mockSerializer: ProtocolSerializer
    private lateinit var mockDeviceNameManager: DeviceNameManager

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        mockContext = mock()
        mockSerializer = mock()
        mockDeviceNameManager = mock()

        whenever(mockDeviceNameManager.getDeviceName()).thenReturn("Test Phone")
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInitialConnectionState_isIdle() {
        val manager = ConnectionManager(mockContext, mockSerializer, mockDeviceNameManager)
        assertEquals(ConnectionState.Idle, manager.connectionState.value)
    }

    @Test
    fun testStartPeerDiscovery_whenIdle_transitionsToDiscovering() {
        val manager = ConnectionManager(mockContext, mockSerializer, mockDeviceNameManager)
        manager.startPeerDiscovery()

        assertEquals(ConnectionState.Discovering, manager.connectionState.value)
    }

    @Test
    fun testDisconnect_resetsConnectionStateToIdle() {
        val manager = ConnectionManager(mockContext, mockSerializer, mockDeviceNameManager)
        manager.startPeerDiscovery()
        manager.disconnect()

        assertEquals(ConnectionState.Idle, manager.connectionState.value)
    }

    @Test
    fun testRespondToPairingRequest_declined_resetsConnectionStateToIdle() {
        val manager = ConnectionManager(mockContext, mockSerializer, mockDeviceNameManager)
        manager.respondToPairingRequest(accepted = false)

        assertEquals(ConnectionState.Idle, manager.connectionState.value)
    }
}

