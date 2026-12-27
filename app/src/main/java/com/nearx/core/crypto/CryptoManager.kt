package com.nearx.core.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.nio.ByteBuffer
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

data class SessionCipherMaterial(
    val sendKey: ByteArray,
    val receiveKey: ByteArray,
    val safetyNumber: String
)

/**
 * Production cryptographic engine using standard Android JCA primitives (API 26+):
 * - Long-term Identity: ECDSA P-256 (secp256r1) private key encrypted at rest by
 *   an Android Keystore AES-256-GCM master wrapping key.
 * - Per-session Key Exchange: Ephemeral ECDH P-256 + HKDF-SHA256 directional key derivation.
 * - Authenticated Encryption: AES-256-GCM with 96-bit nonce and 128-bit auth tag.
 * - Replay Protection: Counter-based sliding window managed by [ReplayGuard].
 */
@Singleton
class CryptoManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val secureRandom = SecureRandom()
    private val sessionMap = ConcurrentHashMap<String, SessionCipherMaterial>()
    private val keyPrefs by lazy { context.getSharedPreferences("nearx_keystore_wrapped", Context.MODE_PRIVATE) }

    @Volatile
    private var cachedIdentityPair: KeyPair? = null

    fun getOrCreateIdentityKeyPair(): KeyPair {
        cachedIdentityPair?.let { return it }
        synchronized(this) {
            cachedIdentityPair?.let { return it }
            val existingPub = keyPrefs.getString(KEY_IDENTITY_PUB, null)
            val existingPrivEnc = keyPrefs.getString(KEY_IDENTITY_PRIV_WRAPPED, null)
            val existingIv = keyPrefs.getString(KEY_IDENTITY_PRIV_IV, null)
            if (existingPub != null && existingPrivEnc != null && existingIv != null) {
                runCatching {
                    val pubBytes = Base64.decode(existingPub, Base64.NO_WRAP)
                    val privBytes = unwrapWithKeystore(
                        Base64.decode(existingPrivEnc, Base64.NO_WRAP),
                        Base64.decode(existingIv, Base64.NO_WRAP)
                    )
                    val kf = KeyFactory.getInstance("EC")
                    val kp = KeyPair(
                        kf.generatePublic(X509EncodedKeySpec(pubBytes)),
                        kf.generatePrivate(PKCS8EncodedKeySpec(privBytes))
                    )
                    cachedIdentityPair = kp
                    return kp
                }
            }
            val kp = generateEcP256KeyPair()
            val (wrapped, iv) = wrapWithKeystore(kp.private.encoded)
            keyPrefs.edit()
                .putString(KEY_IDENTITY_PUB, Base64.encodeToString(kp.public.encoded, Base64.NO_WRAP))
                .putString(KEY_IDENTITY_PRIV_WRAPPED, Base64.encodeToString(wrapped, Base64.NO_WRAP))
                .putString(KEY_IDENTITY_PRIV_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                .apply()
            cachedIdentityPair = kp
            return kp
        }
    }

    fun getIdentityPublicKeyBase64(): String =
        Base64.encodeToString(getOrCreateIdentityKeyPair().public.encoded, Base64.NO_WRAP)

    fun getOrCreatePeerId(): String {
        val digest = sha256(getOrCreateIdentityKeyPair().public.encoded)
        return "NX-" + digest.take(8).joinToString("") { "%02X".format(it) }
    }

    fun generateEcP256KeyPair(): KeyPair {
        val gen = KeyPairGenerator.getInstance("EC")
        gen.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        return gen.generateKeyPair()
    }

    fun signIdentity(data: ByteArray): ByteArray {
        val sig = Signature.getInstance("SHA256withECDSA")
        sig.initSign(getOrCreateIdentityKeyPair().private, secureRandom)
        sig.update(data)
        return sig.sign()
    }

    fun verifyIdentitySignature(publicKeyBytes: ByteArray, data: ByteArray, signature: ByteArray): Boolean {
        return runCatching {
            val kf = KeyFactory.getInstance("EC")
            val pub = kf.generatePublic(X509EncodedKeySpec(publicKeyBytes))
            val sig = Signature.getInstance("SHA256withECDSA")
            sig.initVerify(pub)
            sig.update(data)
            sig.verify(signature)
        }.getOrDefault(false)
    }

    /**
     * Derives independent send/receive AES-256-GCM keys via ECDH P-256 + HKDF-SHA256.
     * The initiator uses key "i2r" to send and "r2i" to receive; responder reverses them.
     */
    fun establishSession(
        peerId: String,
        localEphemeralPrivate: PrivateKey,
        remoteEphemeralPublicBytes: ByteArray,
        localIdentityPublicBytes: ByteArray,
        remoteIdentityPublicBytes: ByteArray,
        isInitiator: Boolean,
        salt: ByteArray
    ): SessionCipherMaterial {
        val kf = KeyFactory.getInstance("EC")
        val remoteEphPub: PublicKey = kf.generatePublic(X509EncodedKeySpec(remoteEphemeralPublicBytes))
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(localEphemeralPrivate)
        agreement.doPhase(remoteEphPub, true)
        val sharedSecret = agreement.generateSecret()

        val i2rKey = hkdfSha256(sharedSecret, salt, "NearX-v1-i2r".toByteArray(), 32)
        val r2iKey = hkdfSha256(sharedSecret, salt, "NearX-v1-r2i".toByteArray(), 32)
        val safetyNumber = computeSafetyNumber(localIdentityPublicBytes, remoteIdentityPublicBytes)

        val material = if (isInitiator) {
            SessionCipherMaterial(sendKey = i2rKey, receiveKey = r2iKey, safetyNumber = safetyNumber)
        } else {
            SessionCipherMaterial(sendKey = r2iKey, receiveKey = i2rKey, safetyNumber = safetyNumber)
        }
        sessionMap[peerId] = material
        sharedSecret.fill(0)
        return material
    }

    fun getSession(peerId: String): SessionCipherMaterial? = sessionMap[peerId]

    fun clearSession(peerId: String) {
        sessionMap.remove(peerId)?.let {
            it.sendKey.fill(0)
            it.receiveKey.fill(0)
        }
    }

    fun encryptAesGcm(key: ByteArray, plaintext: ByteArray, aad: ByteArray, counter: Long): ByteArray {
        val nonce = buildNonce(counter)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD(aad)
        val ciphertextWithTag = cipher.doFinal(plaintext)
        return ByteBuffer.allocate(12 + ciphertextWithTag.size)
            .put(nonce)
            .put(ciphertextWithTag)
            .array()
    }

    fun decryptAesGcm(key: ByteArray, nonceAndCiphertext: ByteArray, aad: ByteArray): ByteArray {
        require(nonceAndCiphertext.size >= 12 + 16) { "Ciphertext truncated" }
        val nonce = nonceAndCiphertext.copyOfRange(0, 12)
        val body = nonceAndCiphertext.copyOfRange(12, nonceAndCiphertext.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD(aad)
        return cipher.doFinal(body)
    }

    fun randomBytes(count: Int): ByteArray = ByteArray(count).also { secureRandom.nextBytes(it) }

    fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    fun sha256Hex(bytes: ByteArray): String = sha256(bytes).joinToString("") { "%02x".format(it) }

    fun computeSafetyNumber(pubA: ByteArray, pubB: ByteArray): String {
        val ordered = if (compareLex(pubA, pubB) <= 0) pubA + pubB else pubB + pubA
        val digest = sha256(ordered)
        return buildString {
            for (i in 0 until 12 step 2) {
                val value = ((digest[i].toInt() and 0xFF) shl 8) or (digest[i + 1].toInt() and 0xFF)
                append("%05d".format(value % 100000))
                if (i < 10) append(" ")
            }
        }
    }

    private fun buildNonce(counter: Long): ByteArray {
        val buf = ByteBuffer.allocate(12)
        buf.putInt(0)
        buf.putLong(counter)
        return buf.array()
    }

    private fun compareLex(a: ByteArray, b: ByteArray): Int {
        val min = minOf(a.size, b.size)
        for (i in 0 until min) {
            val diff = (a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF)
            if (diff != 0) return diff
        }
        return a.size - b.size
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(KEYSTORE_ALIAS, null)
        if (existing is SecretKey) return existing
        val gen = javax.crypto.KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    private fun wrapWithKeystore(plain: ByteArray): Pair<ByteArray, ByteArray> {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeystoreKey())
        return cipher.doFinal(plain) to cipher.iv
    }

    private fun unwrapWithKeystore(wrapped: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeystoreKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(wrapped)
    }

    companion object {
        private const val KEYSTORE_ALIAS = "nearx_identity_wrap_key_v1"
        private const val KEY_IDENTITY_PUB = "identity_pub"
        private const val KEY_IDENTITY_PRIV_WRAPPED = "identity_priv_wrapped"
        private const val KEY_IDENTITY_PRIV_IV = "identity_priv_iv"

        /**
         * RFC 5869 HKDF-SHA256 extract + expand. Pure JVM implementation so unit tests
         * can execute without Android runtime mocks.
         */
        fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
            val actualSalt = if (salt.isEmpty()) ByteArray(32) else salt
            val prk = hmacSha256(actualSalt, ikm)
            val result = ByteArray(length)
            var t = ByteArray(0)
            var offset = 0
            var counter = 1
            while (offset < length) {
                val input = ByteBuffer.allocate(t.size + info.size + 1)
                    .put(t)
                    .put(info)
                    .put(counter.toByte())
                    .array()
                t = hmacSha256(prk, input)
                val toCopy = minOf(t.size, length - offset)
                System.arraycopy(t, 0, result, offset, toCopy)
                offset += toCopy
                counter++
            }
            prk.fill(0)
            return result
        }

        private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key, "HmacSHA256"))
            return mac.doFinal(data)
        }
    }
}
