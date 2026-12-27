package com.nearx.ui.viewmodel

import android.net.Uri
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nearx.bluetooth.GroupRouter
import com.nearx.bluetooth.NearXBluetoothCoordinator
import com.nearx.core.crypto.CryptoManager
import com.nearx.core.protocol.AckPayload
import com.nearx.core.protocol.ChatPacketPayload
import com.nearx.core.protocol.EditDeletePayload
import com.nearx.core.protocol.FileCompletePayload
import com.nearx.core.protocol.FileMetaPayload
import com.nearx.core.protocol.PacketSerializer
import com.nearx.core.protocol.PacketType
import com.nearx.core.protocol.ReactionPayload
import com.nearx.core.protocol.TypingPayload
import com.nearx.domain.model.AccentColor
import com.nearx.domain.model.AppSettings
import com.nearx.domain.model.ConversationSummary
import com.nearx.domain.model.DiscoveredDevice
import com.nearx.domain.model.FileTransfer
import com.nearx.domain.model.GroupInfo
import com.nearx.domain.model.Message
import com.nearx.domain.model.MessageContentType
import com.nearx.domain.model.MessageStatus
import com.nearx.domain.model.Peer
import com.nearx.domain.model.ThemeMode
import com.nearx.domain.model.UserProfile
import com.nearx.domain.repository.GroupRepository
import com.nearx.domain.repository.MessageRepository
import com.nearx.domain.repository.PeerRepository
import com.nearx.domain.repository.SettingsRepository
import com.nearx.domain.repository.TransferRepository
import com.nearx.media.FileTransferManager
import com.nearx.media.VoiceRecorderManager
import com.nearx.pairing.QrPairingManager
import com.nearx.pairing.QrValidationResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

/**
 * Central ViewModel coordinating local persistence, Bluetooth packet dispatch,
 * BLE discovery handoff, chunked transfers, QR pairing, and settings.
 */
@HiltViewModel
class MainViewModel @Inject constructor(
    private val coordinator: NearXBluetoothCoordinator,
    private val cryptoManager: CryptoManager,
    private val groupRouter: GroupRouter,
    private val fileTransferManager: FileTransferManager,
    val voiceRecorder: VoiceRecorderManager,
    val qrPairingManager: QrPairingManager,
    private val peerRepository: PeerRepository,
    private val messageRepository: MessageRepository,
    private val groupRepository: GroupRepository,
    private val transferRepository: TransferRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val userProfile: StateFlow<UserProfile?> = settingsRepository.userProfile
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val conversations: StateFlow<List<ConversationSummary>> = messageRepository.observeConversations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val peers: StateFlow<List<Peer>> = peerRepository.observePeers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val groups: StateFlow<List<GroupInfo>> = groupRepository.observeGroups()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val transfers: StateFlow<List<FileTransfer>> = transferRepository.observeTransfers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val btStatus = coordinator.stateMonitor.status
    val isScanning = coordinator.bleDiscovery.isScanning
    val isAdvertising = coordinator.bleDiscovery.isAdvertising
    val discoveredDevices = coordinator.bleDiscovery.discoveredDevices
    val peerLinks = coordinator.rfcommManager.peerStates

    private val _typingPeers = MutableStateFlow<Set<String>>(emptySet())
    val typingPeers: StateFlow<Set<String>> = _typingPeers.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    init {
        observeIncomingBluetoothPackets()
        observeTransportErrors()
    }

    fun startBluetoothLayer() {
        coordinator.startIfReady()
    }

    fun toggleScan() {
        if (isScanning.value) {
            coordinator.bleDiscovery.stopScanning()
        } else {
            coordinator.bleDiscovery.startScanning()
        }
    }

    fun completeOnboarding(username: String, about: String) {
        viewModelScope.launch {
            val peerId = cryptoManager.getOrCreatePeerId()
            val pubKey = cryptoManager.getIdentityPublicKeyBase64()
            val safety = cryptoManager.sha256Hex(pubKey.toByteArray()).take(12).uppercase()
            val profile = UserProfile(
                peerId = peerId,
                username = username.trim().ifBlank { "NearX User" },
                about = about.trim().ifBlank { "Available via Bluetooth" },
                deviceName = "${Build.MANUFACTURER} ${Build.MODEL}",
                identityPublicKeyBase64 = pubKey,
                safetyNumber = safety
            )
            settingsRepository.saveProfile(profile)
            settingsRepository.updateSettings { it.copy(onboardingCompleted = true) }
            coordinator.startIfReady()
        }
    }

    fun updateProfile(username: String, about: String, avatarUri: String? = null) {
        viewModelScope.launch {
            val existing = settingsRepository.userProfile.first() ?: return@launch
            settingsRepository.saveProfile(
                existing.copy(
                    username = username.trim().ifBlank { existing.username },
                    about = about.trim(),
                    avatarUri = avatarUri ?: existing.avatarUri
                )
            )
        }
    }

    fun connectToDevice(device: DiscoveredDevice, pairingToken: String? = null) {
        viewModelScope.launch {
            val res = coordinator.connectToDiscoveredDevice(device, pairingToken)
            res.onSuccess {
                _bannerMessage.value = "Connected to ${it.displayName} (AES-256-GCM)"
                flushQueuedMessages(it.peerId)
            }.onFailure {
                _bannerMessage.value = it.message ?: "Connection failed"
            }
        }
    }

    fun disconnectPeer(peerId: String) {
        coordinator.rfcommManager.disconnectPeer(peerId)
    }

    fun setPeerBlocked(peerId: String, blocked: Boolean) {
        viewModelScope.launch {
            peerRepository.setBlocked(peerId, blocked)
            if (blocked) coordinator.rfcommManager.disconnectPeer(peerId)
        }
    }

    fun removePairedPeer(peerId: String) {
        viewModelScope.launch {
            coordinator.rfcommManager.disconnectPeer(peerId)
            peerRepository.removePeer(peerId)
        }
    }

    fun observeConversationMessages(conversationId: String) =
        messageRepository.observeMessages(conversationId)

    fun sendTextMessage(
        conversationId: String,
        recipientId: String?,
        isGroup: Boolean,
        text: String,
        replyToId: String? = null,
        replyPreview: String? = null
    ) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val profile = settingsRepository.userProfile.first() ?: return@launch
            val msgId = UUID.randomUUID().toString()
            val message = Message(
                messageId = msgId,
                conversationId = conversationId,
                isGroup = isGroup,
                senderId = profile.peerId,
                senderName = profile.username,
                recipientId = recipientId,
                type = MessageContentType.TEXT,
                text = text.trim(),
                replyToMessageId = replyToId,
                replyPreview = replyPreview,
                status = MessageStatus.SENDING,
                isOutgoing = true
            )
            messageRepository.saveMessage(message)

            val packet = ChatPacketPayload(
                messageId = msgId,
                conversationId = conversationId,
                isGroup = isGroup,
                senderId = profile.peerId,
                senderName = profile.username,
                contentType = MessageContentType.TEXT,
                text = text.trim(),
                replyToMessageId = replyToId,
                replyPreview = replyPreview,
                timestamp = message.timestamp
            )

            if (isGroup) {
                val group = groupRepository.getGroup(conversationId) ?: return@launch
                val report = groupRouter.sendOrForward(packet, group.memberIds, profile.peerId)
                val status = if (report.sentToPeerIds.isNotEmpty()) MessageStatus.SENT else MessageStatus.QUEUED
                messageRepository.saveMessage(
                    message.copy(status = status, unreachableMembers = report.unreachableMemberIds)
                )
                if (report.unreachableMemberIds.isNotEmpty()) {
                    _bannerMessage.value = "Queued: ${report.unreachableMemberIds.size} member(s) unreachable over Bluetooth."
                }
            } else if (recipientId != null) {
                val sendRes = coordinator.rfcommManager.sendPacket(
                    recipientId,
                    PacketType.CHAT_MESSAGE,
                    PacketSerializer.encodeJson(packet)
                )
                messageRepository.updateMessageStatus(
                    msgId,
                    if (sendRes.isSuccess) MessageStatus.SENT else MessageStatus.QUEUED
                )
            }
        }
    }

    fun sendFile(
        conversationId: String,
        peerId: String,
        peerName: String,
        uri: Uri,
        fileName: String,
        mimeType: String,
        totalBytes: Long
    ) {
        viewModelScope.launch {
            val profile = settingsRepository.userProfile.first() ?: return@launch
            val currentSettings = settingsRepository.settings.first()
            val msgId = UUID.randomUUID().toString()
            val msgType = when {
                mimeType.startsWith("image/") -> MessageContentType.IMAGE
                mimeType.startsWith("video/") -> MessageContentType.VIDEO
                mimeType.startsWith("audio/") -> MessageContentType.AUDIO
                else -> MessageContentType.DOCUMENT
            }
            val message = Message(
                messageId = msgId,
                conversationId = conversationId,
                senderId = profile.peerId,
                senderName = profile.username,
                recipientId = peerId,
                type = msgType,
                attachmentName = fileName,
                attachmentMime = mimeType,
                attachmentSize = totalBytes,
                attachmentUri = uri.toString(),
                status = MessageStatus.SENDING,
                isOutgoing = true
            )
            messageRepository.saveMessage(message, peerName)
            val result = fileTransferManager.enqueueOutgoingTransfer(
                peerId = peerId,
                peerName = peerName,
                messageId = msgId,
                uri = uri,
                fileName = fileName,
                mimeType = mimeType,
                totalBytes = totalBytes,
                maxAllowedBytes = currentSettings.maxFileSizeMb * 1024L * 1024L
            )
            result.onFailure {
                messageRepository.updateMessageStatus(msgId, MessageStatus.FAILED)
                _bannerMessage.value = it.message ?: "File transfer rejected"
            }
        }
    }

    fun createGroup(name: String, description: String, memberIds: List<String>) {
        viewModelScope.launch {
            val profile = settingsRepository.userProfile.first() ?: return@launch
            val group = GroupInfo(
                groupId = "grp_${UUID.randomUUID().toString().take(8)}",
                name = name.trim().ifBlank { "Offline Group" },
                description = description.trim(),
                creatorId = profile.peerId,
                memberIds = (memberIds + profile.peerId).distinct()
            )
            groupRepository.upsertGroup(group)
        }
    }

    fun validateQrCode(raw: String): QrValidationResult {
        val localId = userProfile.value?.peerId ?: cryptoManager.getOrCreatePeerId()
        return qrPairingManager.validateScannedText(raw, localId)
    }

    fun pauseTransfer(transferId: String) {
        viewModelScope.launch { fileTransferManager.pauseTransfer(transferId) }
    }

    fun resumeTransfer(transfer: FileTransfer) {
        fileTransferManager.startOrResumeOutgoing(transfer)
    }

    fun cancelTransfer(transferId: String) {
        viewModelScope.launch { fileTransferManager.cancelTransfer(transferId) }
    }

    fun clearCompletedTransfers() {
        viewModelScope.launch { transferRepository.clearCompleted() }
    }

    fun editMessage(messageId: String, newText: String) {
        viewModelScope.launch { messageRepository.editMessage(messageId, newText.trim()) }
    }

    fun deleteMessage(messageId: String) {
        viewModelScope.launch { messageRepository.deleteMessage(messageId) }
    }

    fun clearConversation(conversationId: String) {
        viewModelScope.launch { messageRepository.clearConversation(conversationId) }
    }

    fun markConversationRead(conversationId: String) {
        viewModelScope.launch { messageRepository.markConversationRead(conversationId) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(themeMode = mode) } }
    }

    fun setAccentColor(accent: AccentColor) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(accentColor = accent) } }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsRepository.updateSettings(transform) }
    }

    fun dismissBanner() {
        _bannerMessage.value = null
    }

    fun availableStorageMb(): Long = fileTransferManager.availableStorageBytes() / (1024L * 1024L)

    private fun observeIncomingBluetoothPackets() {
        viewModelScope.launch {
            coordinator.rfcommManager.incomingPackets.collect { pkt ->
                when (pkt.type) {
                    PacketType.CHAT_MESSAGE -> handleIncomingChat(pkt.peerId, pkt.payload, isGroup = false)
                    PacketType.GROUP_FORWARD -> handleIncomingChat(pkt.peerId, pkt.payload, isGroup = true)
                    PacketType.MESSAGE_ACK -> {
                        val ack = PacketSerializer.decodeJson<AckPayload>(pkt.payload)
                        val status = if (ack.status == "READ") MessageStatus.READ else MessageStatus.DELIVERED
                        messageRepository.updateMessageStatus(ack.messageId, status)
                    }
                    PacketType.TYPING -> {
                        val typing = PacketSerializer.decodeJson<TypingPayload>(pkt.payload)
                        _typingPeers.value = if (typing.isTyping) {
                            _typingPeers.value + typing.senderId
                        } else {
                            _typingPeers.value - typing.senderId
                        }
                    }
                    PacketType.REACTION -> {
                        PacketSerializer.decodeJson<ReactionPayload>(pkt.payload)
                    }
                    PacketType.MESSAGE_EDIT -> {
                        val edit = PacketSerializer.decodeJson<EditDeletePayload>(pkt.payload)
                        messageRepository.editMessage(edit.messageId, edit.newText)
                    }
                    PacketType.MESSAGE_DELETE -> {
                        val del = PacketSerializer.decodeJson<EditDeletePayload>(pkt.payload)
                        messageRepository.deleteMessage(del.messageId)
                    }
                    PacketType.FILE_META -> {
                        val meta = PacketSerializer.decodeJson<FileMetaPayload>(pkt.payload)
                        val peerName = peerRepository.getPeer(pkt.peerId)?.displayName ?: "Peer"
                        fileTransferManager.handleIncomingMeta(pkt.peerId, peerName, meta)
                    }
                    PacketType.FILE_CHUNK -> fileTransferManager.handleIncomingChunk(pkt.peerId, pkt.payload)
                    PacketType.FILE_COMPLETE -> {
                        val complete = PacketSerializer.decodeJson<FileCompletePayload>(pkt.payload)
                        fileTransferManager.handleIncomingComplete(complete)
                    }
                    else -> Unit
                }
            }
        }
    }

    private suspend fun handleIncomingChat(fromPeerId: String, payloadBytes: ByteArray, isGroup: Boolean) {
        val peer = peerRepository.getPeer(fromPeerId)
        if (peer?.isBlocked == true) return
        val pkt = PacketSerializer.decodeJson<ChatPacketPayload>(payloadBytes)
        val localId = userProfile.value?.peerId ?: cryptoManager.getOrCreatePeerId()

        val msg = Message(
            messageId = pkt.messageId,
            conversationId = if (isGroup) pkt.conversationId else fromPeerId,
            isGroup = isGroup,
            senderId = pkt.senderId,
            senderName = pkt.senderName,
            recipientId = localId,
            type = pkt.contentType,
            text = pkt.text,
            replyToMessageId = pkt.replyToMessageId,
            replyPreview = pkt.replyPreview,
            attachmentName = pkt.attachmentName,
            attachmentMime = pkt.attachmentMime,
            attachmentSize = pkt.attachmentSize,
            status = MessageStatus.DELIVERED,
            timestamp = pkt.timestamp,
            isOutgoing = false,
            hopCount = pkt.hopCount
        )
        messageRepository.saveMessage(msg, if (isGroup) null else pkt.senderName)

        // Honest delivery ack back to direct sender
        val ack = AckPayload(pkt.messageId, pkt.conversationId, localId, "DELIVERED")
        coordinator.rfcommManager.sendPacket(
            fromPeerId,
            PacketType.MESSAGE_ACK,
            PacketSerializer.encodeJson(ack)
        )

        if (isGroup) {
            val group = groupRepository.getGroup(pkt.conversationId)
            if (group != null) {
                groupRouter.sendOrForward(pkt, group.memberIds, localId, receivedFromPeerId = fromPeerId)
            }
        }
    }

    private suspend fun flushQueuedMessages(peerId: String) {
        val queued = messageRepository.getQueuedForPeer(peerId)
        for (msg in queued) {
            val pkt = ChatPacketPayload(
                messageId = msg.messageId,
                conversationId = msg.conversationId,
                isGroup = msg.isGroup,
                senderId = msg.senderId,
                senderName = msg.senderName,
                contentType = msg.type,
                text = msg.text,
                timestamp = msg.timestamp
            )
            val res = coordinator.rfcommManager.sendPacket(
                peerId,
                PacketType.CHAT_MESSAGE,
                PacketSerializer.encodeJson(pkt)
            )
            if (res.isSuccess) {
                messageRepository.updateMessageStatus(msg.messageId, MessageStatus.SENT)
            }
        }
    }

    private fun observeTransportErrors() {
        viewModelScope.launch {
            coordinator.rfcommManager.errors.collect { err ->
                _bannerMessage.value = err
            }
        }
    }
}
