package com.syncplay.app.sync.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
}
