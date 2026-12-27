package com.nearx.bluetooth

import com.nearx.core.crypto.CryptoManager
import com.nearx.domain.model.DiscoveredDevice
import com.nearx.domain.model.Peer
import com.nearx.domain.repository.PeerRepository
import com.nearx.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates the handoff between BLE discovery and Classic RFCOMM transport:
 * 1. [BleDiscoveryManager] advertises/scans compact UUID hints with low energy overhead.
 * 2. When the user connects to a discovered device (or scans its QR code), BLE scanning is
 *    paused briefly while [RfcommConnectionManager] opens an authenticated RFCOMM socket.
 * 3. On successful ECDH-P256 handshake, peer metadata and safety number are persisted in Room.
 */
@Singleton
class NearXBluetoothCoordinator @Inject constructor(
    val stateMonitor: BluetoothStateMonitor,
    val bleDiscovery: BleDiscoveryManager,
    val rfcommManager: RfcommConnectionManager,
    private val cryptoManager: CryptoManager,
    private val peerRepository: PeerRepository,
    private val settingsRepository: SettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun startIfReady() {
        scope.launch {
            stateMonitor.startMonitoring()
            val settings = settingsRepository.settings.first()
            val profile = settingsRepository.userProfile.first()
            if (settings.bleDiscoverable) {
                bleDiscovery.startAdvertising(cryptoManager.getOrCreatePeerId())
            }
            rfcommManager.startServer(
                localDisplayName = profile?.username ?: "NearX User",
                localAbout = profile?.about ?: "Offline via Bluetooth"
            )
        }
    }

    suspend fun connectToDiscoveredDevice(
        device: DiscoveredDevice,
        pairingToken: String? = null
    ): Result<PeerLinkInfo> {
        val profile = settingsRepository.userProfile.first()
        val wasScanning = bleDiscovery.isScanning.value
        if (wasScanning) bleDiscovery.stopScanning()

        val result = rfcommManager.connectToDevice(
            address = device.address,
            localDisplayName = profile?.username ?: "NearX User",
            localAbout = profile?.about ?: "Offline via Bluetooth",
            expectedPairingToken = pairingToken
        )

        result.onSuccess { link ->
            peerRepository.upsertPeer(
                Peer(
                    peerId = link.peerId,
                    displayName = link.displayName,
                    deviceName = device.name,
                    bluetoothAddress = link.address,
                    identityPublicKeyBase64 = link.identityPublicKeyBase64,
                    safetyNumber = link.safetyNumber,
                    isPaired = true,
                    lastSeenAt = System.currentTimeMillis(),
                    lastRssi = device.rssi,
                    connectionState = link.state
                )
            )
        }

        if (wasScanning) bleDiscovery.startScanning()
        return result
    }

    fun shutdown() {
        bleDiscovery.stopScanning()
        bleDiscovery.stopAdvertising()
        rfcommManager.disconnectAll()
        stateMonitor.stopMonitoring()
    }
}
