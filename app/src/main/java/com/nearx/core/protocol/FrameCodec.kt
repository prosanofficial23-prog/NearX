package com.nearx.core.protocol

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32

/**
 * Binary-safe, versioned, length-prefixed frame format:
 *
 *   [0..1]   Magic bytes  : 0x4E 0x58 ('N','X')
 *   [2]      Version      : UInt8 (1)
 *   [3]      Packet Type  : UInt8 ([PacketType])
 *   [4]      Flags        : UInt8 (bit 0 = AES-256-GCM encrypted)
 *   [5..12]  Sequence     : UInt64 big-endian monotonic counter (replay guard)
 *   [13..16] Payload Len  : UInt32 big-endian (0 .. MAX_FRAME_PAYLOAD_BYTES)
 *   [17..N]  Payload      : Raw bytes (UTF-8 JSON or binary file chunk / ciphertext)
 *   [N+1..N+4] CRC32      : UInt32 big-endian over header[0..16] + payload
 *
 * Total overhead: 21 bytes per frame.
 */
data class RawFrame(
    val version: Byte,
    val type: PacketType,
    val flags: Byte,
    val sequence: Long,
    val payload: ByteArray
) {
    val isEncrypted: Boolean get() = (flags.toInt() and ProtocolFlag.ENCRYPTED.mask.toInt()) != 0

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RawFrame) return false
        return version == other.version &&
            type == other.type &&
            flags == other.flags &&
            sequence == other.sequence &&
            payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int {
        var result = version.toInt()
        result = 31 * result + type.hashCode()
        result = 31 * result + flags.toInt()
        result = 31 * result + sequence.hashCode()
        result = 31 * result + payload.contentHashCode()
        return result
    }
}

object FrameCodec {
    const val HEADER_SIZE = 17
    const val TRAILER_CRC_SIZE = 4

    fun encode(frame: RawFrame): ByteArray {
        require(frame.payload.size <= ProtocolConstants.MAX_FRAME_PAYLOAD_BYTES) {
            "Payload size ${frame.payload.size} exceeds max ${ProtocolConstants.MAX_FRAME_PAYLOAD_BYTES}"
        }
        val headerAndPayload = ByteBuffer.allocate(HEADER_SIZE + frame.payload.size)
            .put(ProtocolConstants.MAGIC_BYTES)
            .put(frame.version)
            .put(frame.type.code)
            .put(frame.flags)
            .putLong(frame.sequence)
            .putInt(frame.payload.size)
            .put(frame.payload)
            .array()

        val crc = CRC32().apply { update(headerAndPayload) }.value.toInt()
        return ByteBuffer.allocate(headerAndPayload.size + TRAILER_CRC_SIZE)
            .put(headerAndPayload)
            .putInt(crc)
            .array()
    }

    fun decode(bytes: ByteArray): RawFrame {
        require(bytes.size >= HEADER_SIZE + TRAILER_CRC_SIZE) { "Frame too short: ${bytes.size}" }
        val buf = ByteBuffer.wrap(bytes)
        val m0 = buf.get()
        val m1 = buf.get()
        if (m0 != ProtocolConstants.MAGIC_BYTES[0] || m1 != ProtocolConstants.MAGIC_BYTES[1]) {
            throw IOException("Invalid frame magic header")
        }
        val version = buf.get()
        if (version != ProtocolConstants.PROTOCOL_VERSION) {
            throw IOException("Unsupported protocol version: $version")
        }
        val type = PacketType.fromCode(buf.get())
        val flags = buf.get()
        val sequence = buf.long
        val payloadLen = buf.int
        if (payloadLen < 0 || payloadLen > ProtocolConstants.MAX_FRAME_PAYLOAD_BYTES) {
            throw IOException("Invalid frame payload length: $payloadLen")
        }
        val expectedTotal = HEADER_SIZE + payloadLen + TRAILER_CRC_SIZE
        if (bytes.size != expectedTotal) {
            throw IOException("Frame length mismatch: expected $expectedTotal got ${bytes.size}")
        }
        val payload = ByteArray(payloadLen)
        buf.get(payload)
        val receivedCrc = buf.int
        val computedCrc = CRC32().apply { update(bytes, 0, HEADER_SIZE + payloadLen) }.value.toInt()
        if (receivedCrc != computedCrc) {
            throw IOException("CRC32 checksum mismatch: expected $computedCrc got $receivedCrc")
        }
        return RawFrame(version, type, flags, sequence, payload)
    }

    fun writeFrame(outputStream: OutputStream, frame: RawFrame) {
        val encoded = encode(frame)
        val dos = DataOutputStream(outputStream)
        dos.write(encoded)
        dos.flush()
    }

    fun readFrame(inputStream: InputStream): RawFrame {
        val dis = DataInputStream(inputStream)
        // Resynchronize on magic bytes 'NX'
        while (true) {
            val b0 = dis.read()
            if (b0 == -1) throw EOFException("Stream closed")
            if (b0.toByte() == ProtocolConstants.MAGIC_BYTES[0]) {
                val b1 = dis.read()
                if (b1 == -1) throw EOFException("Stream closed")
                if (b1.toByte() == ProtocolConstants.MAGIC_BYTES[1]) break
            }
        }
        val restHeader = ByteArray(HEADER_SIZE - 2)
        dis.readFully(restHeader)
        val headerBuf = ByteBuffer.wrap(restHeader)
        val version = headerBuf.get()
        val typeByte = headerBuf.get()
        val flags = headerBuf.get()
        val sequence = headerBuf.long
        val payloadLen = headerBuf.int
        if (version != ProtocolConstants.PROTOCOL_VERSION) {
            throw IOException("Unsupported protocol version: $version")
        }
        if (payloadLen < 0 || payloadLen > ProtocolConstants.MAX_FRAME_PAYLOAD_BYTES) {
            throw IOException("Invalid frame length: $payloadLen")
        }
        val payload = ByteArray(payloadLen)
        dis.readFully(payload)
        val receivedCrc = dis.readInt()
        val crc = CRC32().apply {
            update(ProtocolConstants.MAGIC_BYTES)
            update(restHeader)
            update(payload)
        }.value.toInt()
        if (receivedCrc != crc) {
            throw IOException("CRC32 checksum mismatch")
        }
        return RawFrame(version, PacketType.fromCode(typeByte), flags, sequence, payload)
    }
}
