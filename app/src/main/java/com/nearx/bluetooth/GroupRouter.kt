package com.nearx.bluetooth

import com.nearx.core.protocol.ChatPacketPayload
import com.nearx.core.protocol.MessageDeduplicator
import com.nearx.core.protocol.PacketSerializer
import com.nearx.core.protocol.PacketType
import javax.inject.Inject
import javax.inject.Singleton

data class GroupDispatchReport(
    val sentToPeerIds: List<String>,
    val unreachableMemberIds: List<String>,
    val queuedForOfflineRetry: Boolean
)

/**
 * Explicit peer-to-peer group forwarding protocol over Bluetooth Classic RFCOMM.
 *
 * Honesty & real-world design:
 * - Bluetooth has no global mesh server; a message only reaches members that are currently
 *   connected directly OR within [ChatPacketPayload.maxHops] of a connected group member
 *   that relays the packet.
 * - Duplicate suppression via [MessageDeduplicator] and [seenByPeerIds] prevents routing loops.
 * - Unreachable members are reported explicitly to the UI rather than pretending delivery succeeded.
 */
@Singleton
class GroupRouter @Inject constructor(
    private val rfcommManager: RfcommConnectionManager
) {
    private val deduplicator = MessageDeduplicator(maxEntries = 10_000)

    suspend fun sendOrForward(
        packet: ChatPacketPayload,
        groupMemberIds: List<String>,
        localPeerId: String,
        receivedFromPeerId: String? = null
    ): GroupDispatchReport {
        val isNew = deduplicator.markAndCheckIsNew(packet.messageId, packet.timestamp)
        if (!isNew) {
            return GroupDispatchReport(emptyList(), emptyList(), queuedForOfflineRetry = false)
        }
        if (packet.hopCount >= packet.maxHops) {
            return GroupDispatchReport(
                sentToPeerIds = emptyList(),
                unreachableMemberIds = groupMemberIds.filter { it != localPeerId },
                queuedForOfflineRetry = false
            )
        }

        val connected = rfcommManager.getConnectedPeerIds()
        val updatedSeen = (packet.seenByPeerIds + localPeerId).distinct()
        val outbound = packet.copy(
            hopCount = if (receivedFromPeerId == null) 0 else packet.hopCount + 1,
            seenByPeerIds = updatedSeen
        )
        val encoded = PacketSerializer.encodeJson(outbound)

        val targetMembers = groupMemberIds.filter {
            it != localPeerId && it != receivedFromPeerId && !packet.seenByPeerIds.contains(it)
        }
        val sent = mutableListOf<String>()
        val unreachable = mutableListOf<String>()

        for (memberId in targetMembers) {
            if (connected.contains(memberId)) {
                val res = rfcommManager.sendPacket(memberId, PacketType.GROUP_FORWARD, encoded)
                if (res.isSuccess) sent.add(memberId) else unreachable.add(memberId)
            } else {
                unreachable.add(memberId)
            }
        }

        return GroupDispatchReport(
            sentToPeerIds = sent,
            unreachableMemberIds = unreachable,
            queuedForOfflineRetry = unreachable.isNotEmpty()
        )
    }

    fun hasAlreadyProcessed(messageId: String): Boolean = deduplicator.hasSeen(messageId)
}
