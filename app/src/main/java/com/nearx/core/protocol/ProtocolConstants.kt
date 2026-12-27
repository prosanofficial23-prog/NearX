package com.nearx.core.protocol

import java.util.UUID

object ProtocolConstants {
    /** Two-byte ASCII magic header 'NX' for fast frame resynchronization. */
    val MAGIC_BYTES = byteArrayOf(0x4E, 0x58)
    const val PROTOCOL_VERSION: Byte = 1

    /**
     * RFCOMM Service UUID shared across NearX Android installs.
     * Distinct from BLE discovery service UUID so discovery and transport stay decoupled.
     */
    val RFCOMM_SERVICE_UUID: UUID = UUID.fromString("6f9619ff-8b86-d011-b42d-00cf4fc964ff")
    const val RFCOMM_SERVICE_NAME = "NearXTransportV1"

    /** Compact BLE 128-bit Service UUID used strictly for proximity discovery advertisements. */
    val BLE_DISCOVERY_SERVICE_UUID: UUID = UUID.fromString("8a4d2c10-9e3b-4a7f-bc01-2d5e8f10a301")

    const val MAX_FRAME_PAYLOAD_BYTES = 256 * 1024 // 256 KiB safety cap per frame
    const val DEFAULT_FILE_CHUNK_BYTES = 16 * 1024 // 16 KiB optimal for BT Classic RFCOMM stability
    const val DEFAULT_MAX_FILE_SIZE_BYTES = 50L * 1024 * 1024 // 50 MiB configurable default
    const val DEFAULT_GROUP_MAX_HOPS = 3
    const val HANDSHAKE_TIMEOUT_MS = 12_000L
    const val CONNECT_TIMEOUT_MS = 15_000L
    const val HEARTBEAT_INTERVAL_MS = 20_000L
}

enum class PacketType(val code: Byte) {
    HANDSHAKE_INIT(0x01),
    HANDSHAKE_ACK(0x02),
    CHAT_MESSAGE(0x10),
    MESSAGE_ACK(0x11),
    READ_RECEIPT(0x12),
    TYPING(0x13),
    REACTION(0x14),
    MESSAGE_EDIT(0x15),
    MESSAGE_DELETE(0x16),
    GROUP_FORWARD(0x20),
    GROUP_INVITE(0x21),
    GROUP_MEMBER_REMOVED(0x22),
    FILE_META(0x30),
    FILE_CHUNK(0x31),
    FILE_CHUNK_ACK(0x32),
    FILE_COMPLETE(0x33),
    FILE_CONTROL(0x34),
    HEARTBEAT(0x40),
    ERROR(0x7F);

    companion object {
        fun fromCode(code: Byte): PacketType =
            entries.firstOrNull { it.code == code }
                ?: throw IllegalArgumentException("Unknown packet type code: 0x${"%02X".format(code)}")
    }
}

enum class ProtocolFlag(val mask: Byte) {
    ENCRYPTED(0x01),
    COMPRESSED(0x02),
    PRIORITY(0x04)
}

enum class ProtocolErrorCode(val code: Int, val defaultMessage: String) {
    UNSUPPORTED_VERSION(1001, "Unsupported protocol version"),
    INVALID_CHECKSUM(1002, "Corrupted frame checksum"),
    AUTH_FAILED(1003, "Peer identity signature verification failed"),
    REPLAY_DETECTED(1004, "Replayed or out-of-window sequence counter"),
    STORAGE_FULL(1005, "Insufficient storage space on receiver"),
    FILE_TOO_LARGE(1006, "File exceeds configured size limit"),
    HOP_LIMIT_EXCEEDED(1007, "Group forwarding hop limit reached"),
    DECRYPTION_FAILED(1008, "Authenticated decryption failed"),
    PEER_BLOCKED(1009, "Sender is blocked on this device")
}
