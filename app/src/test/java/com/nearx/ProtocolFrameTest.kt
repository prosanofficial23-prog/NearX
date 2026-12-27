package com.nearx

import com.nearx.core.protocol.FrameCodec
import com.nearx.core.protocol.PacketType
import com.nearx.core.protocol.ProtocolConstants
import com.nearx.core.protocol.ProtocolFlag
import com.nearx.core.protocol.RawFrame
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class ProtocolFrameTest {

    @Test
    fun roundTripFramePreservesHeaderAndPayload() {
        val payload = "Hello NearX Bluetooth!".toByteArray(Charsets.UTF_8)
        val original = RawFrame(
            version = ProtocolConstants.PROTOCOL_VERSION,
            type = PacketType.CHAT_MESSAGE,
            flags = ProtocolFlag.ENCRYPTED.mask,
            sequence = 42L,
            payload = payload
        )
        val encoded = FrameCodec.encode(original)
        val decoded = FrameCodec.decode(encoded)
        assertEquals(original.version, decoded.version)
        assertEquals(original.type, decoded.type)
        assertEquals(original.flags, decoded.flags)
        assertEquals(original.sequence, decoded.sequence)
        assertArrayEquals(original.payload, decoded.payload)
    }

    @Test(expected = IOException::class)
    fun corruptedPayloadFailsCrc32Verification() {
        val encoded = FrameCodec.encode(
            RawFrame(ProtocolConstants.PROTOCOL_VERSION, PacketType.CHAT_MESSAGE, 0, 1L, byteArrayOf(1, 2, 3, 4))
        )
        encoded[encoded.size - 6] = (encoded[encoded.size - 6].toInt() xor 0xFF).toByte()
        FrameCodec.decode(encoded)
    }

    @Test
    fun streamReaderResynchronizesAfterNoiseBytes() {
        val valid = FrameCodec.encode(
            RawFrame(ProtocolConstants.PROTOCOL_VERSION, PacketType.HEARTBEAT, 0, 7L, byteArrayOf(9, 8))
        )
        val noisyStream = byteArrayOf(0x00, 0x13, 0x4E, 0x00, 0xFF.toByte()) + valid
        val frame = FrameCodec.readFrame(ByteArrayInputStream(noisyStream))
        assertEquals(PacketType.HEARTBEAT, frame.type)
        assertEquals(7L, frame.sequence)
        assertArrayEquals(byteArrayOf(9, 8), frame.payload)
    }
}
