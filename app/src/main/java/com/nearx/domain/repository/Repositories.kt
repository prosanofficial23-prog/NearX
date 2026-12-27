package com.nearx.domain.repository

import com.nearx.domain.model.AppSettings
import com.nearx.domain.model.ConversationSummary
import com.nearx.domain.model.FileTransfer
import com.nearx.domain.model.GroupInfo
import com.nearx.domain.model.Message
import com.nearx.domain.model.MessageStatus
import com.nearx.domain.model.Peer
import com.nearx.domain.model.TransferState
import com.nearx.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow

interface PeerRepository {
    fun observePeers(): Flow<List<Peer>>
    suspend fun getPeer(peerId: String): Peer?
    suspend fun upsertPeer(peer: Peer)
    suspend fun setBlocked(peerId: String, blocked: Boolean)
    suspend fun setVerified(peerId: String, verified: Boolean)
    suspend fun removePeer(peerId: String)
}

interface MessageRepository {
    fun observeConversations(): Flow<List<ConversationSummary>>
    fun observeMessages(conversationId: String): Flow<List<Message>>
    suspend fun searchMessages(conversationId: String, query: String): List<Message>
    suspend fun saveMessage(message: Message, conversationTitle: String? = null)
    suspend fun updateMessageStatus(messageId: String, status: MessageStatus)
    suspend fun editMessage(messageId: String, newText: String)
    suspend fun deleteMessage(messageId: String)
    suspend fun clearConversation(conversationId: String)
    suspend fun markConversationRead(conversationId: String)
    suspend fun setConversationPinned(conversationId: String, pinned: Boolean)
    suspend fun setConversationMuted(conversationId: String, muted: Boolean)
    suspend fun setConversationArchived(conversationId: String, archived: Boolean)
    suspend fun getQueuedForPeer(peerId: String): List<Message>
}

interface GroupRepository {
    fun observeGroups(): Flow<List<GroupInfo>>
    suspend fun getGroup(groupId: String): GroupInfo?
    suspend fun upsertGroup(group: GroupInfo)
    suspend fun removeMember(groupId: String, peerId: String)
    suspend fun addMember(groupId: String, peerId: String)
    suspend fun deleteGroup(groupId: String)
}

interface TransferRepository {
    fun observeTransfers(): Flow<List<FileTransfer>>
    suspend fun getById(transferId: String): FileTransfer?
    suspend fun upsertTransfer(transfer: FileTransfer)
    suspend fun updateState(transferId: String, state: TransferState, error: String?)
    suspend fun clearCompleted()
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    val userProfile: Flow<UserProfile?>
    suspend fun saveProfile(profile: UserProfile)
    suspend fun updateSettings(transform: (AppSettings) -> AppSettings)
    suspend fun resetAll()
}
