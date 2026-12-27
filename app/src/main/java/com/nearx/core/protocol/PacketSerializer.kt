package com.nearx.core.protocol

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer

object PacketSerializer {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    inline fun <reified T> encodeJson(value: T): ByteArray =
        json.encodeToString(value).toByteArray(Charsets.UTF_8)

    inline fun <reified T> decodeJson(bytes: ByteArray): T =
        json.decodeFromString(bytes.toString(Charsets.UTF_8))

    /**
     * Binary file chunk layout (avoids Base64 inflation over slow Bluetooth Classic links):
     *   [0..1]     transferIdLen (UInt16)
     *   [2..2+len] transferId UTF-8
     *   [+4]       chunkIndex (Int32)
     *   [+4]       totalChunks (Int32)
     *   [+rest]    raw chunk bytes
     */
    fun encodeFileChunk(
        transferId: String,
        chunkIndex: Int,
        totalChunks: Int,
        data: ByteArray
    ): ByteArray {
        val idBytes = transferId.toByteArray(Charsets.UTF_8)
        require(idBytes.size <= 128) { "transferId too long" }
        return ByteBuffer.allocate(2 + idBytes.size + 4 + 4 + data.size)
            .putShort(idBytes.size.toShort())
            .put(idBytes)
            .putInt(chunkIndex)
            .putInt(totalChunks)
            .put(data)
            .array()
    }

    data class DecodedFileChunk(
        val transferId: String,
        val chunkIndex: Int,
        val totalChunks: Int,
        val data: ByteArray
    )

    fun decodeFileChunk(bytes: ByteArray): DecodedFileChunk {
        val buf = ByteBuffer.wrap(bytes)
        val idLen = buf.short.toInt() and 0xFFFF
        require(idLen in 1..128 && bytes.size >= 2 + idLen + 8) { "Invalid file chunk header" }
        val idBytes = ByteArray(idLen)
        buf.get(idBytes)
        val chunkIndex = buf.int
        val totalChunks = buf.int
        val remaining = ByteArray(buf.remaining())
        buf.get(remaining)
        return DecodedFileChunk(
            transferId = String(idBytes, Charsets.UTF_8),
            chunkIndex = chunkIndex,
            totalChunks = totalChunks,
            data = remaining
        )
    }
}
