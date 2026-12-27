package com.nearx.pairing

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Temporary QR pairing payload.
 * Security rule: NEVER contains private keys — only public identity fingerprint,
 * display name, Bluetooth address, and a single-use short-lived random token.
 */
@Serializable
data class QrPairingPayload(
    val version: Int = 1,
    val peerId: String,
    val displayName: String,
    val btAddress: String,
    val publicKeyFingerprint: String,
    val token: String,
    val issuedAtMs: Long,
    val expiresAtMs: Long
)

sealed class QrValidationResult {
    data class Valid(val payload: QrPairingPayload) : QrValidationResult()
    data class Invalid(val reason: String) : QrValidationResult()
}

@Singleton
class QrPairingManager @Inject constructor() {
    private val secureRandom = SecureRandom()
    private val consumedTokens = ConcurrentHashMap<String, Long>()
    private val json = Json { ignoreUnknownKeys = true }

    fun generatePayload(
        peerId: String,
        displayName: String,
        btAddress: String,
        publicKeyFingerprint: String,
        ttlMillis: Long = DEFAULT_TTL_MS,
        nowMs: Long = System.currentTimeMillis()
    ): QrPairingPayload {
        val randomBytes = ByteArray(18).also { secureRandom.nextBytes(it) }
        val token = Base64.encodeToString(randomBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return QrPairingPayload(
            peerId = peerId,
            displayName = displayName.take(40),
            btAddress = btAddress,
            publicKeyFingerprint = publicKeyFingerprint,
            token = token,
            issuedAtMs = nowMs,
            expiresAtMs = nowMs + ttlMillis
        )
    }

    fun encodePayload(payload: QrPairingPayload): String =
        "$QR_PREFIX${json.encodeToString(payload)}"

    fun validateScannedText(
        rawText: String,
        localPeerId: String,
        nowMs: Long = System.currentTimeMillis()
    ): QrValidationResult {
        if (!rawText.startsWith(QR_PREFIX)) {
            return QrValidationResult.Invalid("Not a valid NearX pairing QR code.")
        }
        val payload = runCatching {
            json.decodeFromString<QrPairingPayload>(rawText.removePrefix(QR_PREFIX))
        }.getOrElse {
            return QrValidationResult.Invalid("Corrupted or unreadable NearX pairing payload.")
        }

        if (payload.version != 1) {
            return QrValidationResult.Invalid("Unsupported QR pairing version (${payload.version}).")
        }
        if (payload.peerId == localPeerId) {
            return QrValidationResult.Invalid("You cannot pair with your own device.")
        }
        if (payload.token.length < 16) {
            return QrValidationResult.Invalid("Pairing token is missing or malformed.")
        }
        if (nowMs > payload.expiresAtMs) {
            return QrValidationResult.Invalid("Pairing QR code has expired. Generate a fresh code on the peer device.")
        }
        if (consumedTokens.containsKey(payload.token)) {
            return QrValidationResult.Invalid("This pairing token was already used (replay blocked).")
        }
        consumedTokens[payload.token] = payload.expiresAtMs
        pruneExpired(nowMs)
        return QrValidationResult.Valid(payload)
    }

    fun renderQrBitmap(content: String, sizePx: Int = 512): Bitmap {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        return bitmap
    }

    private fun pruneExpired(nowMs: Long) {
        consumedTokens.entries.removeIf { it.value < nowMs }
    }

    companion object {
        const val QR_PREFIX = "nearx://pair/v1/"
        const val DEFAULT_TTL_MS = 120_000L // 2-minute ephemeral pairing window
    }
}
