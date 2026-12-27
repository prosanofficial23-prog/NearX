package com.nearx.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.util.Base64
import com.nearx.core.crypto.CryptoManager
import com.nearx.core.crypto.ReplayGuard
import com.nearx.core.permissions.BluetoothPermissionHelper
import com.nearx.core.protocol.FrameCodec
import com.nearx.core.protocol.HandshakePayload
import com.nearx.core.protocol.PacketSerializer
import com.nearx.core.protocol.PacketType
import com.nearx.core.protocol.ProtocolConstants
import com.nearx.core.protocol.ProtocolFlag
import com.nearx.core.protocol.RawFrame
import com.nearx.domain.model.ConnectionState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

data class IncomingPeerPacket(
    val peerId: String,
    val type: PacketType,
    val sequence: Long,
    val payload: ByteArray
)

data class PeerLinkInfo(
    val peerId: String,
    val displayName: String,
    val address: String,
    val identityPublicKeyBase64: String,
    val safetyNumber: String,
    val state: ConnectionState
)

/**
 * Manages authenticated Bluetooth Classic RFCOMM sockets for multi-peer messaging
 * and chunked binary file transfers. Each connected peer runs on isolated IO coroutines
 * with serialized frame writes (mutex-protected backpressure) and AES-256-GCM framing.
 */
@Singleton
class RfcommConnectionManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val stateMonitor: BluetoothStateMonitor,
    private val cryptoManager: CryptoManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var serverSocket: BluetoothServerSocket? = null
    private var acceptJob: Job? = null

    private inner class ActivePeerSession(
        val peerId: String,
        val displayName: String,
        val address: String,
        val identityPublicKeyBase64: String,
        val safetyNumber: String,
        val socket: BluetoothSocket,
        val writeMutex: Mutex = Mutex(),
        val sendSequence: AtomicLong = AtomicLong(1L),
        val replayGuard: ReplayGuard = ReplayGuard(),
        var readJob: Job? = null,
        var heartbeatJob: Job? = null
    )

    private val sessions = ConcurrentHashMap<String, ActivePeerSession>()

    private val _peerStates = MutableStateFlow<Map<String, PeerLinkInfo>>(emptyMap())
    val peerStates: StateFlow<Map<String, PeerLinkInfo>> = _peerStates.asStateFlow()

    private val _incomingPackets = MutableSharedFlow<IncomingPeerPacket>(extraBufferCapacity = 128)
    val incomingPackets: SharedFlow<IncomingPeerPacket> = _incomingPackets.asSharedFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    @SuppressLint("MissingPermission")
    fun startServer(localDisplayName: String, localAbout: String) {
        if (acceptJob?.isActive == true) return
        val adapter = stateMonitor.adapter ?: return
        if (!adapter.isEnabled || !BluetoothPermissionHelper.hasConnectPermission(context)) return

        acceptJob = scope.launch {
            while (isActive) {
                try {
                    val srv = adapter.listenUsingRfcommWithServiceRecord(
                        ProtocolConstants.RFCOMM_SERVICE_NAME,
                        ProtocolConstants.RFCOMM_SERVICE_UUID
                    )
                    serverSocket = srv
                    while (isActive) {
                        val clientSocket = srv.accept()
                        launch {
                            handleIncomingSocket(clientSocket, localDisplayName, localAbout)
                        }
                    }
                } catch (e: IOException) {
                    if (isActive) {
                        delay(2_000L)
                    }
                } finally {
                    runCatching { serverSocket?.close() }
                    serverSocket = null
                }
            }
        }
    }

    fun stopServer() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    @SuppressLint("MissingPermission")
    suspend fun connectToDevice(
        address: String,
        localDisplayName: String,
        localAbout: String,
        expectedPairingToken: String? = null
    ): Result<PeerLinkInfo> = withContext(Dispatchers.IO) {
        val adapter = stateMonitor.adapter
            ?: return@withContext Result.failure(IllegalStateException("Bluetooth hardware unavailable"))
        if (!adapter.isEnabled) {
            return@withContext Result.failure(IllegalStateException("Bluetooth is turned off"))
        }
        if (!BluetoothPermissionHelper.hasConnectPermission(context)) {
            return@withContext Result.failure(SecurityException("BLUETOOTH_CONNECT permission denied"))
        }

        var socket: BluetoothSocket? = null
        try {
            // Cancel Classic discovery before dialing RFCOMM to prevent severe radio contention
            if (BluetoothPermissionHelper.hasScanPermission(context)) {
                runCatching { adapter.cancelDiscovery() }
            }
            val device: BluetoothDevice = adapter.getRemoteDevice(address)
            socket = device.createRfcommSocketToServiceRecord(ProtocolConstants.RFCOMM_SERVICE_UUID)

            withTimeout(ProtocolConstants.CONNECT_TIMEOUT_MS) {
                socket.connect()
            }

            val peerInfo = performHandshakeAsInitiator(
                socket = socket,
                localDisplayName = localDisplayName,
                localAbout = localAbout,
                pairingToken = expectedPairingToken
            )
            Result.success(peerInfo)
        } catch (e: Exception) {
            runCatching { socket?.close() }
            val msg = "Unable to connect to $address: ${e.message ?: "Device unreachable"}"
            _errors.tryEmit(msg)
            Result.failure(IOException(msg, e))
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun performHandshakeAsInitiator(
        socket: BluetoothSocket,
        localDisplayName: String,
        localAbout: String,
        pairingToken: String?
    ): PeerLinkInfo = withTimeout(ProtocolConstants.HANDSHAKE_TIMEOUT_MS) {
        val localId = cryptoManager.getOrCreatePeerId()
        val localIdPub = cryptoManager.getOrCreateIdentityKeyPair().public.encoded
        val localEph = cryptoManager.generateEcP256KeyPair()
        val salt = cryptoManager.randomBytes(32)
        val sig = cryptoManager.signIdentity(localEph.public.encoded + salt)

        val initPayload = HandshakePayload(
            peerId = localId,
            displayName = localDisplayName,
            about = localAbout,
            identityPublicKeyBase64 = Base64.encodeToString(localIdPub, Base64.NO_WRAP),
            ephemeralPublicKeyBase64 = Base64.encodeToString(localEph.public.encoded, Base64.NO_WRAP),
            saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
            signatureBase64 = Base64.encodeToString(sig, Base64.NO_WRAP),
            pairingToken = pairingToken
        )

        FrameCodec.writeFrame(
            socket.outputStream,
            RawFrame(
                version = ProtocolConstants.PROTOCOL_VERSION,
                type = PacketType.HANDSHAKE_INIT,
                flags = 0,
                sequence = 0L,
                payload = PacketSerializer.encodeJson(initPayload)
            )
        )

        val ackFrame = FrameCodec.readFrame(socket.inputStream)
        if (ackFrame.type != PacketType.HANDSHAKE_ACK) {
            throw IOException("Expected HANDSHAKE_ACK, got ${ackFrame.type}")
        }
        val remote = PacketSerializer.decodeJson<HandshakePayload>(ackFrame.payload)
        val remoteIdPub = Base64.decode(remote.identityPublicKeyBase64, Base64.NO_WRAP)
        val remoteEphPub = Base64.decode(remote.ephemeralPublicKeyBase64, Base64.NO_WRAP)
        val remoteSig = Base64.decode(remote.signatureBase64, Base64.NO_WRAP)
        val remoteSalt = Base64.decode(remote.saltBase64, Base64.NO_WRAP)

        if (!cryptoManager.verifyIdentitySignature(remoteIdPub, remoteEphPub + remoteSalt, remoteSig)) {
            throw SecurityException("Peer identity signature verification failed")
        }

        val combinedSalt = cryptoManager.sha256(salt + remoteSalt)
        val material = cryptoManager.establishSession(
            peerId = remote.peerId,
            localEphemeralPrivate = localEph.private,
            remoteEphemeralPublicBytes = remoteEphPub,
            localIdentityPublicBytes = localIdPub,
            remoteIdentityPublicBytes = remoteIdPub,
            isInitiator = true,
            salt = combinedSalt
        )

        registerSession(
            peerId = remote.peerId,
            displayName = remote.displayName,
            address = socket.remoteDevice.address,
            identityPublicKeyBase64 = remote.identityPublicKeyBase64,
            safetyNumber = material.safetyNumber,
            socket = socket
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun handleIncomingSocket(
        socket: BluetoothSocket,
        localDisplayName: String,
        localAbout: String
    ) {
        try {
            withTimeout(ProtocolConstants.HANDSHAKE_TIMEOUT_MS) {
                val initFrame = FrameCodec.readFrame(socket.inputStream)
                if (initFrame.type != PacketType.HANDSHAKE_INIT) {
                    throw IOException("Expected HANDSHAKE_INIT, got ${initFrame.type}")
                }
                val remote = PacketSerializer.decodeJson<HandshakePayload>(initFrame.payload)
                val remoteIdPub = Base64.decode(remote.identityPublicKeyBase64, Base64.NO_WRAP)
                val remoteEphPub = Base64.decode(remote.ephemeralPublicKeyBase64, Base64.NO_WRAP)
                val remoteSalt = Base64.decode(remote.saltBase64, Base64.NO_WRAP)
                val remoteSig = Base64.decode(remote.signatureBase64, Base64.NO_WRAP)

                if (!cryptoManager.verifyIdentitySignature(remoteIdPub, remoteEphPub + remoteSalt, remoteSig)) {
                    throw SecurityException("Incoming peer signature invalid")
                }

                val localId = cryptoManager.getOrCreatePeerId()
                val localIdPub = cryptoManager.getOrCreateIdentityKeyPair().public.encoded
                val localEph = cryptoManager.generateEcP256KeyPair()
                val localSalt = cryptoManager.randomBytes(32)
                val localSig = cryptoManager.signIdentity(localEph.public.encoded + localSalt)

                val ackPayload = HandshakePayload(
                    peerId = localId,
                    displayName = localDisplayName,
                    about = localAbout,
                    identityPublicKeyBase64 = Base64.encodeToString(localIdPub, Base64.NO_WRAP),
                    ephemeralPublicKeyBase64 = Base64.encodeToString(localEph.public.encoded, Base64.NO_WRAP),
                    saltBase64 = Base64.encodeToString(localSalt, Base64.NO_WRAP),
                    signatureBase64 = Base64.encodeToString(localSig, Base64.NO_WRAP)
                )

                FrameCodec.writeFrame(
                    socket.outputStream,
                    RawFrame(
                        version = ProtocolConstants.PROTOCOL_VERSION,
                        type = PacketType.HANDSHAKE_ACK,
                        flags = 0,
                        sequence = 0L,
                        payload = PacketSerializer.encodeJson(ackPayload)
                    )
                )

                val combinedSalt = cryptoManager.sha256(remoteSalt + localSalt)
                val material = cryptoManager.establishSession(
                    peerId = remote.peerId,
                    localEphemeralPrivate = localEph.private,
                    remoteEphemeralPublicBytes = remoteEphPub,
                    localIdentityPublicBytes = localIdPub,
                    remoteIdentityPublicBytes = remoteIdPub,
                    isInitiator = false,
                    salt = combinedSalt
                )

                registerSession(
                    peerId = remote.peerId,
                    displayName = remote.displayName,
                    address = socket.remoteDevice.address,
                    identityPublicKeyBase64 = remote.identityPublicKeyBase64,
                    safetyNumber = material.safetyNumber,
                    socket = socket
                )
            }
        } catch (e: Exception) {
            runCatching { socket.close() }
            _errors.tryEmit("Incoming connection handshake failed: ${e.message}")
        }
    }

    private fun registerSession(
        peerId: String,
        displayName: String,
        address: String,
        identityPublicKeyBase64: String,
        safetyNumber: String,
        socket: BluetoothSocket
    ): PeerLinkInfo {
        sessions.remove(peerId)?.let { old ->
            old.readJob?.cancel()
            old.heartbeatJob?.cancel()
            runCatching { old.socket.close() }
        }

        val session = ActivePeerSession(
            peerId = peerId,
            displayName = displayName,
            address = address,
            identityPublicKeyBase64 = identityPublicKeyBase64,
            safetyNumber = safetyNumber,
            socket = socket
        )
        sessions[peerId] = session

        val info = PeerLinkInfo(
            peerId = peerId,
            displayName = displayName,
            address = address,
            identityPublicKeyBase64 = identityPublicKeyBase64,
            safetyNumber = safetyNumber,
            state = ConnectionState.CONNECTED
        )
        _peerStates.value = _peerStates.value.toMutableMap().apply { put(peerId, info) }

        session.readJob = scope.launch { readLoop(session) }
        session.heartbeatJob = scope.launch { heartbeatLoop(session) }
        return info
    }

    private suspend fun readLoop(session: ActivePeerSession) {
        val keys = cryptoManager.getSession(session.peerId) ?: return
        try {
            while (scope.isActive && session.socket.isConnected) {
                val frame = FrameCodec.readFrame(session.socket.inputStream)
                if (!session.replayGuard.accept(frame.sequence)) {
                    _errors.tryEmit("Dropped replayed frame #${frame.sequence} from ${session.displayName}")
                    continue
                }
                val plainPayload = if (frame.isEncrypted) {
                    val aad = "${frame.type.code}:${frame.sequence}".toByteArray(Charsets.UTF_8)
                    cryptoManager.decryptAesGcm(keys.receiveKey, frame.payload, aad)
                } else {
                    frame.payload
                }
                if (frame.type == PacketType.HEARTBEAT) continue
                _incomingPackets.emit(
                    IncomingPeerPacket(
                        peerId = session.peerId,
                        type = frame.type,
                        sequence = frame.sequence,
                        payload = plainPayload
                    )
                )
            }
        } catch (_: Exception) {
            // Connection dropped or closed
        } finally {
            disconnectPeer(session.peerId)
        }
    }

    private suspend fun heartbeatLoop(session: ActivePeerSession) {
        while (scope.isActive && sessions.containsKey(session.peerId)) {
            delay(ProtocolConstants.HEARTBEAT_INTERVAL_MS)
            val result = sendPacket(session.peerId, PacketType.HEARTBEAT, byteArrayOf(1))
            if (result.isFailure) break
        }
    }

    suspend fun sendPacket(peerId: String, type: PacketType, plainPayload: ByteArray): Result<Long> =
        withContext(Dispatchers.IO) {
            val session = sessions[peerId]
                ?: return@withContext Result.failure(IllegalStateException("Peer is not connected"))
            val keys = cryptoManager.getSession(peerId)
                ?: return@withContext Result.failure(IllegalStateException("Session keys unavailable"))

            session.writeMutex.withLock {
                runCatching {
                    val seq = session.sendSequence.getAndIncrement()
                    val aad = "${type.code}:$seq".toByteArray(Charsets.UTF_8)
                    val encrypted = cryptoManager.encryptAesGcm(keys.sendKey, plainPayload, aad, seq)
                    val frame = RawFrame(
                        version = ProtocolConstants.PROTOCOL_VERSION,
                        type = type,
                        flags = ProtocolFlag.ENCRYPTED.mask,
                        sequence = seq,
                        payload = encrypted
                    )
                    FrameCodec.writeFrame(session.socket.outputStream, frame)
                    seq
                }.onFailure {
                    disconnectPeer(peerId)
                }
            }
        }

    fun getConnectedPeerIds(): Set<String> = sessions.keys.toSet()

    fun disconnectPeer(peerId: String) {
        val removed = sessions.remove(peerId)
        if (removed != null) {
            removed.readJob?.cancel()
            removed.heartbeatJob?.cancel()
            runCatching { removed.socket.close() }
        }
        cryptoManager.clearSession(peerId)
        _peerStates.value = _peerStates.value.toMutableMap().apply {
            val current = get(peerId)
            if (current != null) put(peerId, current.copy(state = ConnectionState.DISCONNECTED))
        }
    }

    fun disconnectAll() {
        sessions.keys.toList().forEach(::disconnectPeer)
        stopServer()
    }

    fun shutdown() {
        disconnectAll()
        scope.cancel()
    }
}
