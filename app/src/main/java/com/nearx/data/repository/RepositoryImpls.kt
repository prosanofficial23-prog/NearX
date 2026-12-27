package com.nearx.data.repository

import com.nearx.data.local.ConversationDao
import com.nearx.data.local.ConversationEntity
import com.nearx.data.local.GroupDao
import com.nearx.data.local.GroupEntity
import com.nearx.data.local.MessageDao
import com.nearx.data.local.MessageEntity
import com.nearx.data.local.PeerDao
import com.nearx.data.local.PeerEntity
import com.nearx.data.local.TransferDao
import com.nearx.data.local.TransferEntity
import com.nearx.data.preferences.SettingsDataStore
import com.nearx.domain.model.AppSettings
import com.nearx.domain.model.ConversationSummary
import com.nearx.domain.model.FileTransfer
import com.nearx.domain.model.GroupInfo
import com.nearx.domain.model.Message
import com.nearx.domain.model.MessageStatus
import com.nearx.domain.model.Peer
import com.nearx.domain.model.Reaction
import com.nearx.domain.model.TransferState
import com.nearx.domain.model.UserProfile
import com.nearx.domain.repository.GroupRepository
import com.nearx.domain.repository.MessageRepository
import com.nearx.domain.repository.PeerRepository
import com.nearx.domain.repository.SettingsRepository
import com.nearx.domain.repository.TransferRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val repoJson = Json { ignoreUnknownKeys = true }

@Singleton
class PeerRepositoryImpl @Inject constructor(
    private val peerDao: PeerDao
) : PeerRepository {
    override fun observePeers(): Flow<List<Peer>> =
        peerDao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun getPeer(peerId: String): Peer? = peerDao.getById(peerId)?.toDomain()
    override suspend fun upsertPeer(peer: Peer) = peerDao.upsert(peer.toEntity())
    override suspend fun setBlocked(peerId: String, blocked: Boolean) = peerDao.setBlocked(peerId, blocked)
    override suspend fun setVerified(peerId: String, verified: Boolean) = peerDao.setVerified(peerId, verified)
    override suspend fun removePeer(peerId: String) = peerDao.deleteById(peerId)
}

@Singleton
class MessageRepositoryImpl @Inject constructor(
    private val messageDao: MessageDao,
    private val conversationDao: ConversationDao
) : MessageRepository {
    override fun observeConversations(): Flow<List<ConversationSummary>> =
        conversationDao.observeAll().map { list ->
            list.map {
                ConversationSummary(
                    conversationId = it.conversationId,
                    title = it.title,
                    avatarUri = it.avatarUri,
                    isGroup = it.isGroup,
                    lastMessagePreview = it.lastMessagePreview,
                    lastMessageTimestamp = it.lastMessageTimestamp,
                    unreadCount = it.unreadCount,
                    isPinned = it.isPinned,
                    isMuted = it.isMuted,
                    isArchived = it.isArchived
                )
            }
        }

    override fun observeMessages(conversationId: String): Flow<List<Message>> =
        messageDao.observeByConversation(conversationId).map { list -> list.map { it.toDomain() } }

    override suspend fun searchMessages(conversationId: String, query: String): List<Message> =
        messageDao.searchInConversation(conversationId, query).map { it.toDomain() }

    override suspend fun saveMessage(message: Message, conversationTitle: String?) {
        val inserted = messageDao.insertIgnore(message.toEntity())
        if (inserted == -1L) return // Duplicate suppression at DB boundary
        val existing = conversationDao.getById(message.conversationId)
        val preview = when {
            message.isDeleted -> "Message deleted"
            message.text.isNotBlank() -> message.text
            !message.attachmentName.isNullOrBlank() -> message.attachmentName
            else -> message.type.name.lowercase().replaceFirstChar { it.uppercase() }
        }
        conversationDao.upsert(
            ConversationEntity(
                conversationId = message.conversationId,
                title = conversationTitle ?: existing?.title ?: message.senderName.ifBlank { "Peer" },
                avatarUri = existing?.avatarUri,
                isGroup = message.isGroup,
                lastMessagePreview = preview,
                lastMessageTimestamp = message.timestamp,
                unreadCount = if (message.isOutgoing) existing?.unreadCount ?: 0 else (existing?.unreadCount ?: 0) + 1,
                isPinned = existing?.isPinned ?: false,
                isMuted = existing?.isMuted ?: false,
                isArchived = existing?.isArchived ?: false
            )
        )
    }

    override suspend fun updateMessageStatus(messageId: String, status: MessageStatus) =
        messageDao.updateStatus(messageId, status)

    override suspend fun editMessage(messageId: String, newText: String) =
        messageDao.editText(messageId, newText)

    override suspend fun deleteMessage(messageId: String) = messageDao.softDelete(messageId)
    override suspend fun clearConversation(conversationId: String) = messageDao.clearConversation(conversationId)
    override suspend fun markConversationRead(conversationId: String) = conversationDao.clearUnread(conversationId)
    override suspend fun setConversationPinned(conversationId: String, pinned: Boolean) = conversationDao.setPinned(conversationId, pinned)
    override suspend fun setConversationMuted(conversationId: String, muted: Boolean) = conversationDao.setMuted(conversationId, muted)
    override suspend fun setConversationArchived(conversationId: String, archived: Boolean) = conversationDao.setArchived(conversationId, archived)
    override suspend fun getQueuedForPeer(peerId: String): List<Message> =
        messageDao.getQueuedForPeer(peerId).map { it.toDomain() }
}

@Singleton
class GroupRepositoryImpl @Inject constructor(
    private val groupDao: GroupDao,
    private val conversationDao: ConversationDao
) : GroupRepository {
    override fun observeGroups(): Flow<List<GroupInfo>> =
        groupDao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun getGroup(groupId: String): GroupInfo? = groupDao.getById(groupId)?.toDomain()

    override suspend fun upsertGroup(group: GroupInfo) {
        groupDao.upsert(group.toEntity())
        val existing = conversationDao.getById(group.groupId)
        conversationDao.upsert(
            ConversationEntity(
                conversationId = group.groupId,
                title = group.name,
                avatarUri = group.avatarUri,
                isGroup = true,
                lastMessagePreview = existing?.lastMessagePreview ?: "Group created (${group.memberIds.size} members)",
                lastMessageTimestamp = existing?.lastMessageTimestamp ?: group.createdAt,
                unreadCount = existing?.unreadCount ?: 0,
                isPinned = existing?.isPinned ?: false,
                isMuted = existing?.isMuted ?: false,
                isArchived = existing?.isArchived ?: false
            )
        )
    }

    override suspend fun removeMember(groupId: String, peerId: String) {
        val group = getGroup(groupId) ?: return
        upsertGroup(group.copy(memberIds = group.memberIds.filterNot { it == peerId }))
    }

    override suspend fun addMember(groupId: String, peerId: String) {
        val group = getGroup(groupId) ?: return
        if (!group.memberIds.contains(peerId)) {
            upsertGroup(group.copy(memberIds = group.memberIds + peerId))
        }
    }

    override suspend fun deleteGroup(groupId: String) {
        groupDao.deleteById(groupId)
        conversationDao.deleteById(groupId)
    }
}

@Singleton
class TransferRepositoryImpl @Inject constructor(
    private val transferDao: TransferDao
) : TransferRepository {
    override fun observeTransfers(): Flow<List<FileTransfer>> =
        transferDao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun getById(transferId: String): FileTransfer? = transferDao.getById(transferId)?.toDomain()
    override suspend fun upsertTransfer(transfer: FileTransfer) = transferDao.upsert(transfer.toEntity())
    override suspend fun updateState(transferId: String, state: TransferState, error: String?) =
        transferDao.updateState(transferId, state, error, System.currentTimeMillis())
    override suspend fun clearCompleted() = transferDao.clearCompleted()
}

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val dataStore: SettingsDataStore
) : SettingsRepository {
    override val settings: Flow<AppSettings> = dataStore.settings
    override val userProfile: Flow<UserProfile?> = dataStore.userProfile
    override suspend fun saveProfile(profile: UserProfile) = dataStore.saveProfile(profile)
    override suspend fun updateSettings(transform: (AppSettings) -> AppSettings) = dataStore.updateSettings(transform)
    override suspend fun resetAll() = dataStore.clearAll()
}

private fun PeerEntity.toDomain() = Peer(
    peerId, displayName, about, deviceName, bluetoothAddress,
    identityPublicKeyBase64, avatarUri, safetyNumber, isPaired,
    isVerified, isBlocked, lastSeenAt, lastRssi, connectionState
)

private fun Peer.toEntity() = PeerEntity(
    peerId, displayName, about, deviceName, bluetoothAddress,
    identityPublicKeyBase64, avatarUri, safetyNumber, isPaired,
    isVerified, isBlocked, lastSeenAt, lastRssi, connectionState
)

private fun MessageEntity.toDomain() = Message(
    messageId = messageId,
    conversationId = conversationId,
    isGroup = isGroup,
    senderId = senderId,
    senderName = senderName,
    recipientId = recipientId,
    type = type,
    text = text,
    replyToMessageId = replyToMessageId,
    replyPreview = replyPreview,
    attachmentId = attachmentId,
    attachmentName = attachmentName,
    attachmentMime = attachmentMime,
    attachmentSize = attachmentSize,
    attachmentUri = attachmentUri,
    attachmentDurationMs = attachmentDurationMs,
    reactions = runCatching { repoJson.decodeFromString<List<Reaction>>(reactionsJson) }.getOrDefault(emptyList()),
    status = status,
    timestamp = timestamp,
    isEdited = isEdited,
    isDeleted = isDeleted,
    isOutgoing = isOutgoing,
    hopCount = hopCount,
    unreachableMembers = runCatching { repoJson.decodeFromString<List<String>>(unreachableMembersJson) }.getOrDefault(emptyList())
)

private fun Message.toEntity() = MessageEntity(
    messageId = messageId,
    conversationId = conversationId,
    isGroup = isGroup,
    senderId = senderId,
    senderName = senderName,
    recipientId = recipientId,
    type = type,
    text = text,
    replyToMessageId = replyToMessageId,
    replyPreview = replyPreview,
    attachmentId = attachmentId,
    attachmentName = attachmentName,
    attachmentMime = attachmentMime,
    attachmentSize = attachmentSize,
    attachmentUri = attachmentUri,
    attachmentDurationMs = attachmentDurationMs,
    reactionsJson = repoJson.encodeToString(reactions),
    status = status,
    timestamp = timestamp,
    isEdited = isEdited,
    isDeleted = isDeleted,
    isOutgoing = isOutgoing,
    hopCount = hopCount,
    unreachableMembersJson = repoJson.encodeToString(unreachableMembers)
)

private fun GroupEntity.toDomain() = GroupInfo(
    groupId, name, description, avatarUri, creatorId,
    runCatching { repoJson.decodeFromString<List<String>>(memberIdsJson) }.getOrDefault(emptyList()),
    maxHops, createdAt
)

private fun GroupInfo.toEntity() = GroupEntity(
    groupId, name, description, avatarUri, creatorId,
    repoJson.encodeToString(memberIds), maxHops, createdAt
)

private fun TransferEntity.toDomain() = FileTransfer(
    transferId, messageId, peerId, peerName, direction, fileName,
    mimeType, totalBytes, transferredBytes, chunkSize, totalChunks,
    completedChunks, sha256Hex, localUri, state, speedBytesPerSec,
    etaSeconds, errorMessage, updatedAt
)

private fun FileTransfer.toEntity() = TransferEntity(
    transferId, messageId, peerId, peerName, direction, fileName,
    mimeType, totalBytes, transferredBytes, chunkSize, totalChunks,
    completedChunks, sha256Hex, localUri, state, speedBytesPerSec,
    etaSeconds, errorMessage, updatedAt
)
