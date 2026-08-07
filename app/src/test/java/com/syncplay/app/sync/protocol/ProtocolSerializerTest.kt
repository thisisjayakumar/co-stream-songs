package com.syncplay.app.sync.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolSerializerTest {

    private val serializer = ProtocolSerializer()

    @Test
    fun testSyncPingEncodingDecoding() {
        val ping = SyncMessage.SyncPing(t1LocalNano = 1234567890L)
        val json = serializer.encode(ping)
        val decoded = serializer.decode(json) as? SyncMessage.SyncPing

        assertNotNull(decoded)
        assertEquals(1234567890L, decoded?.t1LocalNano)
    }

    @Test
    fun testPlayAtEncodingDecoding() {
        val playAt = SyncMessage.PlayAt(
            trackId = "track_123",
            startPositionMs = 5000L,
            targetClockNano = 9876543210L
        )
        val json = serializer.encode(playAt)
        val decoded = serializer.decode(json) as? SyncMessage.PlayAt

        assertNotNull(decoded)
        assertEquals("track_123", decoded?.trackId)
        assertEquals(5000L, decoded?.startPositionMs)
        assertEquals(9876543210L, decoded?.targetClockNano)
    }

    @Test
    fun testHandshakeEncodingDecoding() {
        val handshake = SyncMessage.Handshake(deviceName = "Redmi Note 7 Pro")
        val json = serializer.encode(handshake)
        val decoded = serializer.decode(json) as? SyncMessage.Handshake

        assertNotNull(decoded)
        assertEquals("Redmi Note 7 Pro", decoded?.deviceName)
    }

    @Test
    fun testConnectionRequestEncodingDecoding() {
        val req = SyncMessage.ConnectionRequest(
            senderDeviceName = "Realme GT 7T",
            senderIp = "10.107.5.30"
        )
        val json = serializer.encode(req)
        val decoded = serializer.decode(json) as? SyncMessage.ConnectionRequest

        assertNotNull(decoded)
        assertEquals("Realme GT 7T", decoded?.senderDeviceName)
        assertEquals("10.107.5.30", decoded?.senderIp)
    }

    @Test
    fun testConnectionResponseEncodingDecoding() {
        val respAccepted = SyncMessage.ConnectionResponse(
            accepted = true,
            responderDeviceName = "Motorola moto g54 5G"
        )
        val jsonAccepted = serializer.encode(respAccepted)
        val decodedAccepted = serializer.decode(jsonAccepted) as? SyncMessage.ConnectionResponse

        assertNotNull(decodedAccepted)
        assertTrue(decodedAccepted!!.accepted)
        assertEquals("Motorola moto g54 5G", decodedAccepted.responderDeviceName)
    }
}
