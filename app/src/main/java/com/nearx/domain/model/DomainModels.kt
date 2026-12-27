package com.nearx.domain.model

import kotlinx.serialization.Serializable

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class AccentColor(val label: String, val hex: Long) {
    VIOLET("Violet", 0xFF7C5CFF),
    BLUE("Blue", 0xFF2563EB),
    TEAL("Teal", 0xFF0D9488),
    GREEN("Green", 0xFF16A34A)
}

enum class ConnectionState {
    DISCONNECTED,
    DISCOVERING,
    CONNECTING,
    HANDSHAKING,
    CONNECTED,
    RECONNECTING,
    ERROR
}

enum class MessageStatus {
    QUEUED,
    SENDING,
    SENT,
    DELIVERED,
    READ,
    FAILED
}

enum class MessageContentType {
    TEXT,
    IMAGE,
    VIDEO,
    AUDIO,
    VOICE,
    DOCUMENT,
    GIF,
    STICKER,
    SYSTEM
}

enum class TransferDirection { INCOMING, OUTGOING }

enum class TransferState {
    PENDING,
    IN_PROGRESS,
    PAUSED,
    VERIFYING,
    COMPLETED,
    FAILED,
    CANCELLED
}

@Serializable
data class Peer(
    val peerId: String,
    val displayName: String,
    val about: String = "Available via Bluetooth",
    val deviceName: String = "",
    val bluetoothAddress: String = "",
    val identityPublicKeyBase64: String = "",
    val avatarUri: String? = null,
    val safetyNumber: String = "",
    val isPaired: Boolean = false,
    val isVerified: Boolean = false,
    val isBlocked: Boolean = false,
    val lastSeenAt: Long = 0L,
    val lastRssi: Int? = null,
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED
)

@Serializable
data class Reaction(
    val emoji: String,
    val senderId: String,
    val timestamp: Long
)

@Serializable
data class Message(
    val messageId: String,
    val conversationId: String,
    val isGroup: Boolean = false,
    val senderId: String,
    val senderName: String = "",
    val recipientId: String? = null,
    val type: MessageContentType = MessageContentType.TEXT,
    val text: String = "",
    val replyToMessageId: String? = null,
    val replyPreview: String? = null,
    val attachmentId: String? = null,
    val attachmentName: String? = null,
    val attachmentMime: String? = null,
    val attachmentSize: Long = 0L,
    val attachmentUri: String? = null,
    val attachmentDurationMs: Long = 0L,
    val reactions: List<Reaction> = emptyList(),
    val status: MessageStatus = MessageStatus.QUEUED,
    val timestamp: Long = System.currentTimeMillis(),
    val isEdited: Boolean = false,
    val isDeleted: Boolean = false,
    val isOutgoing: Boolean = false,
    val hopCount: Int = 0,
    val unreachableMembers: List<String> = emptyList()
)

@Serializable
data class ConversationSummary(
    val conversationId: String,
    val title: String,
    val avatarUri: String? = null,
    val isGroup: Boolean = false,
    val lastMessagePreview: String = "",
    val lastMessageTimestamp: Long = 0L,
    val unreadCount: Int = 0,
    val isPinned: Boolean = false,
    val isMuted: Boolean = false,
    val isArchived: Boolean = false,
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED
)

@Serializable
data class GroupInfo(
    val groupId: String,
    val name: String,
    val description: String = "",
    val avatarUri: String? = null,
    val creatorId: String,
    val memberIds: List<String>,
    val maxHops: Int = 3,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class FileTransfer(
    val transferId: String,
    val messageId: String,
    val peerId: String,
    val peerName: String,
    val direction: TransferDirection,
    val fileName: String,
    val mimeType: String,
    val totalBytes: Long,
    val transferredBytes: Long = 0L,
    val chunkSize: Int,
    val totalChunks: Int,
    val completedChunks: Int = 0,
    val sha256Hex: String = "",
    val localUri: String = "",
    val state: TransferState = TransferState.PENDING,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long? = null,
    val errorMessage: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class UserProfile(
    val peerId: String,
    val username: String,
    val about: String,
    val deviceName: String,
    val avatarUri: String? = null,
    val identityPublicKeyBase64: String = "",
    val safetyNumber: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentColor: AccentColor = AccentColor.VIOLET,
    val chatWallpaper: String = "minimal",
    val maxFileSizeMb: Int = 50,
    val autoAcceptFromPaired: Boolean = true,
    val readReceiptsEnabled: Boolean = true,
    val typingIndicatorsEnabled: Boolean = true,
    val bleDiscoverable: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val retentionDays: Int = 0
)

data class DiscoveredDevice(
    val address: String,
    val name: String,
    val peerIdHint: String,
    val rssi: Int?,
    val source: DiscoverySource,
    val isPaired: Boolean,
    val lastSeenAt: Long
)

enum class DiscoverySource {
    BLE_ADVERTISEMENT,
    CLASSIC_BONDED,
    QR_SCAN
}
