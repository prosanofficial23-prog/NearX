package com.nearx.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.nearx.domain.model.ConnectionState
import com.nearx.domain.model.MessageContentType
import com.nearx.domain.model.MessageStatus
import com.nearx.domain.model.TransferDirection
import com.nearx.domain.model.TransferState

@Entity(tableName = "peers")
data class PeerEntity(
    @PrimaryKey val peerId: String,
    val displayName: String,
    val about: String,
    val deviceName: String,
    val bluetoothAddress: String,
    val identityPublicKeyBase64: String,
    val avatarUri: String?,
    val safetyNumber: String,
    val isPaired: Boolean,
    val isVerified: Boolean,
    val isBlocked: Boolean,
    val lastSeenAt: Long,
    val lastRssi: Int?,
    val connectionState: ConnectionState
)

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val conversationId: String,
    val title: String,
    val avatarUri: String?,
    val isGroup: Boolean,
    val lastMessagePreview: String,
    val lastMessageTimestamp: Long,
    val unreadCount: Int,
    val isPinned: Boolean,
    val isMuted: Boolean,
    val isArchived: Boolean
)

@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["conversationId", "timestamp"]),
        Index(value = ["status"])
    ]
)
data class MessageEntity(
    @PrimaryKey val messageId: String,
    val conversationId: String,
    val isGroup: Boolean,
    val senderId: String,
    val senderName: String,
    val recipientId: String?,
    val type: MessageContentType,
    val text: String,
    val replyToMessageId: String?,
    val replyPreview: String?,
    val attachmentId: String?,
    val attachmentName: String?,
    val attachmentMime: String?,
    val attachmentSize: Long,
    val attachmentUri: String?,
    val attachmentDurationMs: Long,
    val reactionsJson: String,
    val status: MessageStatus,
    val timestamp: Long,
    val isEdited: Boolean,
    val isDeleted: Boolean,
    val isOutgoing: Boolean,
    val hopCount: Int,
    val unreachableMembersJson: String
)

@Entity(tableName = "groups")
data class GroupEntity(
    @PrimaryKey val groupId: String,
    val name: String,
    val description: String,
    val avatarUri: String?,
    val creatorId: String,
    val memberIdsJson: String,
    val maxHops: Int,
    val createdAt: Long
)

@Entity(
    tableName = "transfers",
    indices = [Index(value = ["state"]), Index(value = ["peerId"])]
)
data class TransferEntity(
    @PrimaryKey val transferId: String,
    val messageId: String,
    val peerId: String,
    val peerName: String,
    val direction: TransferDirection,
    val fileName: String,
    val mimeType: String,
    val totalBytes: Long,
    val transferredBytes: Long,
    val chunkSize: Int,
    val totalChunks: Int,
    val completedChunks: Int,
    val sha256Hex: String,
    val localUri: String,
    val state: TransferState,
    val speedBytesPerSec: Long,
    val etaSeconds: Long?,
    val errorMessage: String?,
    val updatedAt: Long
)
