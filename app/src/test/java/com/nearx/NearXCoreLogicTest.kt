package com.nearx

import com.nearx.core.crypto.CryptoManager
import com.nearx.core.crypto.ReplayGuard
import com.nearx.core.protocol.ChatPacketPayload
import com.nearx.core.protocol.MessageDeduplicator
import com.nearx.core.protocol.PacketSerializer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NearXCoreLogicTest {

    @Test
    fun packetSerializerRoundTripsChatAndBinaryChunk() {
        val chat = ChatPacketPayload(
            messageId = "msg-101",
            conversationId = "peer-1",
            senderId = "NX-AAAA",
            senderName = "Maya",
            text = "Meet at ridge camp at 18:00"
        )
        val decodedChat = PacketSerializer.decodeJson<ChatPacketPayload>(PacketSerializer.encodeJson(chat))
        assertEquals(chat.messageId, decodedChat.messageId)
        assertEquals(chat.text, decodedChat.text)

        val rawChunk = ByteArray(1024) { (it % 251).toByte() }
        val encodedChunk = PacketSerializer.encodeFileChunk("tx-9", 3, 10, rawChunk)
        val decodedChunk = PacketSerializer.decodeFileChunk(encodedChunk)
        assertEquals("tx-9", decodedChunk.transferId)
        assertEquals(3, decodedChunk.chunkIndex)
        assertEquals(10, decodedChunk.totalChunks)
        assertArrayEquals(rawChunk, decodedChunk.data)
    }

    @Test
    fun deduplicatorRejectsDuplicatesAndBoundsCapacity() {
        val dedup = MessageDeduplicator(maxEntries = 3)
        assertTrue(dedup.markAndCheckIsNew("a"))
        assertFalse(dedup.markAndCheckIsNew("a"))
        assertTrue(dedup.markAndCheckIsNew("b"))
        assertTrue(dedup.markAndCheckIsNew("c"))
        assertTrue(dedup.markAndCheckIsNew("d"))
        assertFalse(dedup.hasSeen("a")) // evicted by LRU bound
        assertTrue(dedup.hasSeen("d"))
    }

    @Test
    fun replayGuardAcceptsOutOfOrderWithinWindowAndRejectsReplays() {
        val guard = ReplayGuard(windowSize = 4)
        assertTrue(guard.accept(10))
        assertFalse(guard.accept(10))
        assertTrue(guard.accept(8))
        assertFalse(guard.accept(6)) // older than window cutoff
        assertTrue(guard.accept(11))
    }

    @Test
    fun hkdfSha256IsDeterministicAndLengthAccurate() {
        val k1 = CryptoManager.hkdfSha256("secret".toByteArray(), "salt".toByteArray(), "NearX-v1-i2r".toByteArray(), 32)
        val k2 = CryptoManager.hkdfSha256("secret".toByteArray(), "salt".toByteArray(), "NearX-v1-i2r".toByteArray(), 32)
        val k3 = CryptoManager.hkdfSha256("secret".toByteArray(), "salt".toByteArray(), "NearX-v1-r2i".toByteArray(), 32)
        assertEquals(32, k1.size)
        assertArrayEquals(k1, k2)
        assertFalse(k1.contentEquals(k3))
    }
}
