package com.nearx.core.protocol

import com.nearx.domain.model.MessageContentType
import kotlinx.serialization.Serializable

@Serializable
data class HandshakePayload(
    val peerId: String,
    val displayName: String,
    val about: String,
    val identityPublicKeyBase64: String,
    val ephemeralPublicKeyBase64: String,
    val saltBase64: String,
    val signatureBase64: String,
    val pairingToken: String? = null,
    val protocolVersion: Int = 1,
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class ChatPacketPayload(
    val messageId: String,
    val conversationId: String,
    val isGroup: Boolean = false,
    val senderId: String,
    val senderName: String,
    val contentType: MessageContentType = MessageContentType.TEXT,
    val text: String = "",
    val replyToMessageId: String? = null,
    val replyPreview: String? = null,
    val attachmentId: String? = null,
    val attachmentName: String? = null,
    val attachmentMime: String? = null,
    val attachmentSize: Long = 0L,
    val attachmentDurationMs: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val hopCount: Int = 0,
    val maxHops: Int = ProtocolConstants.DEFAULT_GROUP_MAX_HOPS,
    val seenByPeerIds: List<String> = emptyList()
)

@Serializable
data class AckPayload(
    val messageId: String,
    val conversationId: String,
    val senderId: String,
    val status: String, // "DELIVERED" or "READ"
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class TypingPayload(
    val conversationId: String,
    val senderId: String,
    val isTyping: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class ReactionPayload(
    val messageId: String,
    val conversationId: String,
    val senderId: String,
    val emoji: String,
    val remove: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class EditDeletePayload(
    val messageId: String,
    val conversationId: String,
    val senderId: String,
    val newText: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class GroupInvitePayload(
    val groupId: String,
    val name: String,
    val description: String,
    val creatorId: String,
    val memberIds: List<String>,
    val maxHops: Int = ProtocolConstants.DEFAULT_GROUP_MAX_HOPS,
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class FileMetaPayload(
    val transferId: String,
    val messageId: String,
    val fileName: String,
    val mimeType: String,
    val totalBytes: Long,
    val chunkSize: Int,
    val totalChunks: Int,
    val sha256Hex: String,
    val resumeFromChunk: Int = 0
)

@Serializable
data class FileChunkAckPayload(
    val transferId: String,
    val chunkIndex: Int,
    val accepted: Boolean,
    val error: String? = null
)

@Serializable
data class FileControlPayload(
    val transferId: String,
    val action: String, // "PAUSE", "RESUME", "CANCEL", "RETRY"
    val resumeFromChunk: Int = 0
)

@Serializable
data class FileCompletePayload(
    val transferId: String,
    val messageId: String,
    val sha256Hex: String,
    val verified: Boolean,
    val error: String? = null
)

@Serializable
data class ErrorPayload(
    val code: Int,
    val message: String,
    val referenceId: String? = null
)
