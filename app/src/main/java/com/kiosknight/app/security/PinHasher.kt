package com.kiosknight.app.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** PBKDF2-HMAC-SHA256 PIN hashing. Only the salt and hash are persisted. */
object PinHasher {
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder: Base64.Decoder = Base64.getUrlDecoder()

    fun isAcceptablePin(pin: String): Boolean = pin.length in 4..8 && pin.all { it.isDigit() }

    fun newSalt(): String {
        val bytes = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(bytes)
        return encoder.encodeToString(bytes)
    }

    fun hash(pin: String, saltBase64: String): String {
        val salt = decoder.decode(saltBase64)
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        val derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec)
            .encoded
        return encoder.encodeToString(derived)
    }

    fun verify(pin: String, saltBase64: String, expectedHash: String): Boolean {
        if (pin.isEmpty() || saltBase64.isEmpty() || expectedHash.isEmpty()) return false
        return try {
            val actual = decoder.decode(hash(pin, saltBase64))
            val expected = decoder.decode(expectedHash)
            MessageDigest.isEqual(actual, expected)
        } catch (_: Exception) {
            false
        }
    }
}
