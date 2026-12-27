package com.nearx

import com.nearx.pairing.QrPairingManager
import com.nearx.pairing.QrValidationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QrPairingManagerTest {

    @Test
    fun validFreshTokenPassesThenReplayIsRejected() {
        val manager = QrPairingManager()
        val now = 1_700_000_000_000L
        val payload = manager.generatePayload(
            peerId = "NX-PEER2",
            displayName = "Arjun",
            btAddress = "AA:BB:CC:DD:EE:FF",
            publicKeyFingerprint = "12345 67890",
            ttlMillis = 60_000L,
            nowMs = now
        )
        val encoded = manager.encodePayload(payload)

        val first = manager.validateScannedText(encoded, localPeerId = "NX-LOCAL", nowMs = now + 5_000L)
        assertTrue(first is QrValidationResult.Valid)
        assertEquals("Arjun", (first as QrValidationResult.Valid).payload.displayName)

        val replay = manager.validateScannedText(encoded, localPeerId = "NX-LOCAL", nowMs = now + 6_000L)
        assertTrue(replay is QrValidationResult.Invalid)
    }

    @Test
    fun expiredTokenAndSelfPairingAreRejected() {
        val manager = QrPairingManager()
        val now = 1_700_000_000_000L
        val payload = manager.generatePayload("NX-SELF", "Me", "00:11:22:33:44:55", "FP", ttlMillis = 10_000L, nowMs = now)
        val encoded = manager.encodePayload(payload)

        val selfAttempt = manager.validateScannedText(encoded, localPeerId = "NX-SELF", nowMs = now + 1_000L)
        assertTrue(selfAttempt is QrValidationResult.Invalid)

        val expired = manager.validateScannedText(encoded, localPeerId = "NX-OTHER", nowMs = now + 20_000L)
        assertTrue(expired is QrValidationResult.Invalid)
    }
}
