package com.nearx.media

import android.content.Context
import android.net.Uri
import android.os.StatFs
import com.nearx.bluetooth.RfcommConnectionManager
import com.nearx.core.crypto.CryptoManager
import com.nearx.core.protocol.FileChunkAckPayload
import com.nearx.core.protocol.FileCompletePayload
import com.nearx.core.protocol.FileControlPayload
import com.nearx.core.protocol.FileMetaPayload
import com.nearx.core.protocol.PacketSerializer
import com.nearx.core.protocol.PacketType
import com.nearx.core.protocol.ProtocolConstants
import com.nearx.domain.model.FileTransfer
import com.nearx.domain.model.TransferDirection
import com.nearx.domain.model.TransferState
import com.nearx.domain.repository.TransferRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Chunked, resumable, SHA-256-verified file transfer engine over Bluetooth Classic RFCOMM.
 *
 * Guarantees:
 * - Pre-flight file size cap & free disk space checks (via [StatFs]).
 * - Exact chunk checkpoints persisted in Room so interrupted transfers resume cleanly.
 * - Receiver NEVER marks a transfer COMPLETED until the full SHA-256 digest matches the sender.
 */
@Singleton
class FileTransferManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val rfcommManager: RfcommConnectionManager,
    private val cryptoManager: CryptoManager,
    private val transferRepository: TransferRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val pausedFlags = ConcurrentHashMap<String, Boolean>()

    private val incomingDir by lazy {
        File(context.filesDir, "media").apply { mkdirs() }
    }

    fun availableStorageBytes(): Long = runCatching {
        val stat = StatFs(context.filesDir.absolutePath)
        stat.availableBytes
    }.getOrDefault(0L)

    suspend fun enqueueOutgoingTransfer(
        peerId: String,
        peerName: String,
        messageId: String,
        uri: Uri,
        fileName: String,
        mimeType: String,
        totalBytes: Long,
        maxAllowedBytes: Long = ProtocolConstants.DEFAULT_MAX_FILE_SIZE_BYTES
    ): Result<FileTransfer> {
        if (totalBytes <= 0L) {
            return Result.failure(IllegalArgumentException("Cannot send empty file."))
        }
        if (totalBytes > maxAllowedBytes) {
            val mb = maxAllowedBytes / (1024 * 1024)
            return Result.failure(IllegalArgumentException("File exceeds configured ${mb} MB Bluetooth limit."))
        }
        val sha256 = computeUriSha256(uri)
            ?: return Result.failure(IllegalStateException("Unable to read selected file."))

        val chunkSize = ProtocolConstants.DEFAULT_FILE_CHUNK_BYTES
        val totalChunks = ((totalBytes + chunkSize - 1) / chunkSize).toInt()
        val transfer = FileTransfer(
            transferId = UUID.randomUUID().toString(),
            messageId = messageId,
            peerId = peerId,
            peerName = peerName,
            direction = TransferDirection.OUTGOING,
            fileName = sanitizeFileName(fileName),
            mimeType = mimeType,
            totalBytes = totalBytes,
            chunkSize = chunkSize,
            totalChunks = totalChunks,
            sha256Hex = sha256,
            localUri = uri.toString(),
            state = TransferState.PENDING
        )
        transferRepository.upsertTransfer(transfer)
        startOrResumeOutgoing(transfer)
        return Result.success(transfer)
    }

    fun startOrResumeOutgoing(transfer: FileTransfer) {
        pausedFlags[transfer.transferId] = false
        val job = scope.launch {
            try {
                val meta = FileMetaPayload(
                    transferId = transfer.transferId,
                    messageId = transfer.messageId,
                    fileName = transfer.fileName,
                    mimeType = transfer.mimeType,
                    totalBytes = transfer.totalBytes,
                    chunkSize = transfer.chunkSize,
                    totalChunks = transfer.totalChunks,
                    sha256Hex = transfer.sha256Hex,
                    resumeFromChunk = transfer.completedChunks
                )
                rfcommManager.sendPacket(
                    transfer.peerId,
                    PacketType.FILE_META,
                    PacketSerializer.encodeJson(meta)
                ).getOrThrow()

                var current = transfer.copy(state = TransferState.IN_PROGRESS, errorMessage = null)
                transferRepository.upsertTransfer(current)

                val uri = Uri.parse(transfer.localUri)
                val startedAt = System.currentTimeMillis()
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val skipBytes = transfer.completedChunks.toLong() * transfer.chunkSize
                    if (skipBytes > 0) stream.skip(skipBytes)
                    val buffer = ByteArray(transfer.chunkSize)
                    var chunkIndex = transfer.completedChunks
                    var transferred = skipBytes

                    while (chunkIndex < transfer.totalChunks) {
                        if (pausedFlags[transfer.transferId] == true) {
                            transferRepository.upsertTransfer(current.copy(state = TransferState.PAUSED))
                            return@launch
                        }
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        val slice = if (read == buffer.size) buffer else buffer.copyOf(read)
                        val chunkPayload = PacketSerializer.encodeFileChunk(
                            transferId = transfer.transferId,
                            chunkIndex = chunkIndex,
                            totalChunks = transfer.totalChunks,
                            data = slice
                        )
                        rfcommManager.sendPacket(
                            transfer.peerId,
                            PacketType.FILE_CHUNK,
                            chunkPayload
                        ).getOrThrow()

                        transferred += read
                        chunkIndex++
                        val elapsedSec = maxOf((System.currentTimeMillis() - startedAt) / 1000.0, 0.25)
                        val sessionBytes = transferred - skipBytes
                        val speed = (sessionBytes / elapsedSec).toLong()
                        val remaining = (transfer.totalBytes - transferred).coerceAtLeast(0L)
                        val eta = if (speed > 0) remaining / speed else null

                        current = current.copy(
                            transferredBytes = transferred,
                            completedChunks = chunkIndex,
                            speedBytesPerSec = speed,
                            etaSeconds = eta,
                            updatedAt = System.currentTimeMillis()
                        )
                        transferRepository.upsertTransfer(current)
                    }
                } ?: throw IllegalStateException("Cannot open local file stream")

                transferRepository.upsertTransfer(
                    current.copy(state = TransferState.VERIFYING, etaSeconds = 0L)
                )
            } catch (_: CancellationException) {
                transferRepository.updateState(transfer.transferId, TransferState.CANCELLED, "Cancelled by user")
            } catch (e: Exception) {
                transferRepository.updateState(
                    transfer.transferId,
                    TransferState.FAILED,
                    e.message ?: "Bluetooth transfer interrupted"
                )
            } finally {
                activeJobs.remove(transfer.transferId)
            }
        }
        activeJobs[transfer.transferId] = job
    }

    suspend fun handleIncomingMeta(peerId: String, peerName: String, meta: FileMetaPayload) {
        val requiredWithMargin = meta.totalBytes + (10L * 1024 * 1024)
        if (availableStorageBytes() < requiredWithMargin) {
            rfcommManager.sendPacket(
                peerId,
                PacketType.FILE_CONTROL,
                PacketSerializer.encodeJson(FileControlPayload(meta.transferId, "CANCEL"))
            )
            return
        }
        val destFile = File(incomingDir, "${meta.transferId}_${sanitizeFileName(meta.fileName)}")
        val existing = transferRepository.getById(meta.transferId)
        val transfer = existing?.copy(
            state = TransferState.IN_PROGRESS,
            errorMessage = null,
            updatedAt = System.currentTimeMillis()
        ) ?: FileTransfer(
            transferId = meta.transferId,
            messageId = meta.messageId,
            peerId = peerId,
            peerName = peerName,
            direction = TransferDirection.INCOMING,
            fileName = sanitizeFileName(meta.fileName),
            mimeType = meta.mimeType,
            totalBytes = meta.totalBytes,
            chunkSize = meta.chunkSize,
            totalChunks = meta.totalChunks,
            sha256Hex = meta.sha256Hex,
            localUri = Uri.fromFile(destFile).toString(),
            state = TransferState.IN_PROGRESS
        )
        transferRepository.upsertTransfer(transfer)
    }

    suspend fun handleIncomingChunk(peerId: String, rawPayload: ByteArray) {
        val chunk = PacketSerializer.decodeFileChunk(rawPayload)
        val transfer = transferRepository.getById(chunk.transferId) ?: return
        val destFile = File(Uri.parse(transfer.localUri).path ?: return)
        RandomAccessFile(destFile, "rw").use { raf ->
            val offset = chunk.chunkIndex.toLong() * transfer.chunkSize
            raf.seek(offset)
            raf.write(chunk.data)
        }

        val newCompleted = maxOf(transfer.completedChunks, chunk.chunkIndex + 1)
        val newBytes = minOf(destFile.length(), transfer.totalBytes)
        val updated = transfer.copy(
            completedChunks = newCompleted,
            transferredBytes = newBytes,
            state = if (newCompleted >= transfer.totalChunks) TransferState.VERIFYING else TransferState.IN_PROGRESS,
            updatedAt = System.currentTimeMillis()
        )
        transferRepository.upsertTransfer(updated)

        rfcommManager.sendPacket(
            peerId,
            PacketType.FILE_CHUNK_ACK,
            PacketSerializer.encodeJson(FileChunkAckPayload(chunk.transferId, chunk.chunkIndex, true))
        )

        if (newCompleted >= transfer.totalChunks) {
            verifyCompletedFile(peerId, updated, destFile)
        }
    }

    private suspend fun verifyCompletedFile(peerId: String, transfer: FileTransfer, file: File) {
        val digestHex = runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    md.update(buf, 0, read)
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()

        val matches = digestHex != null && digestHex.equals(transfer.sha256Hex, ignoreCase = true)
        if (matches) {
            transferRepository.upsertTransfer(
                transfer.copy(state = TransferState.COMPLETED, etaSeconds = 0L, errorMessage = null)
            )
            rfcommManager.sendPacket(
                peerId,
                PacketType.FILE_COMPLETE,
                PacketSerializer.encodeJson(
                    FileCompletePayload(transfer.transferId, transfer.messageId, digestHex!!, true)
                )
            )
        } else {
            transferRepository.updateState(
                transfer.transferId,
                TransferState.FAILED,
                "SHA-256 integrity verification failed. Retry transfer."
            )
            rfcommManager.sendPacket(
                peerId,
                PacketType.FILE_COMPLETE,
                PacketSerializer.encodeJson(
                    FileCompletePayload(
                        transfer.transferId,
                        transfer.messageId,
                        digestHex.orEmpty(),
                        false,
                        "Checksum mismatch"
                    )
                )
            )
        }
    }

    suspend fun handleIncomingComplete(complete: FileCompletePayload) {
        if (complete.verified) {
            transferRepository.updateState(complete.transferId, TransferState.COMPLETED, null)
        } else {
            transferRepository.updateState(
                complete.transferId,
                TransferState.FAILED,
                complete.error ?: "Receiver integrity check failed"
            )
        }
    }

    suspend fun pauseTransfer(transferId: String) {
        pausedFlags[transferId] = true
        transferRepository.updateState(transferId, TransferState.PAUSED, null)
    }

    suspend fun cancelTransfer(transferId: String) {
        pausedFlags[transferId] = false
        activeJobs[transferId]?.cancel()
        transferRepository.updateState(transferId, TransferState.CANCELLED, "Cancelled")
    }

    private fun computeUriSha256(uri: Uri): String? = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        } ?: return null
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun sanitizeFileName(name: String): String =
        name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120).ifBlank { "nearx_file" }
}
