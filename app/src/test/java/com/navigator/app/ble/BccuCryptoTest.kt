package com.navigator.app.ble

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BccuCryptoTest {

    private val key = ByteArray(16) { it.toByte() }
    private val iv = ByteArray(16) { (it * 7).toByte() }

    @Test fun everyLengthSurvivesTheRoundTrip() {
        for (n in 0..40) {
            val payload = ByteArray(n) { (it + 1).toByte() }
            val message = BccuCrypto.encryptData(payload, key, iv)
            assertEquals(0, message.size % 16)
            assertArrayEquals(payload, BccuCrypto.decryptData(message, key, iv))
            assertArrayEquals(payload, BccuCrypto.decryptDataOrNull(message, key, iv))
        }
    }

    @Test fun damagedMessagesAreRefused() {
        assertNull(BccuCrypto.decryptDataOrNull(ByteArray(0), key, iv))
        assertNull(BccuCrypto.decryptDataOrNull(ByteArray(16), key, iv))
        assertNull(BccuCrypto.decryptDataOrNull(ByteArray(33), key, iv))
    }

    @Test fun invalidPaddingIsRefused() {
        val plain = ByteArray(32).also { it[31] = 77 }
        assertNull(BccuCrypto.decryptDataOrNull(BccuCrypto.aes(plain, key, iv, true), key, iv))
    }

    @Test fun sixteenDistinctKeys() {
        val parts = List(4) { p -> ByteArray(16) { (p * 16 + it).toByte() } }
        val keys = BccuCrypto.deriveSessionKeys(parts[0], parts[1], parts[2], parts[3])
        assertEquals(16, keys.size)
        assertEquals(16, keys.map { it.toList() }.toSet().size)
    }
}
