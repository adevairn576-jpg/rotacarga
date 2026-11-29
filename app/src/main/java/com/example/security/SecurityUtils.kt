package com.example.security

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.pow

object SecurityUtils {

    private val random = SecureRandom()
    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun generateSaltHex(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashPassword(password: String, saltHex: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$saltHex:$password".toByteArray(Charsets.UTF_8)
        return digest.digest(input).joinToString("") { "%02x".format(it) }
    }

    fun verifyPassword(password: String, saltHex: String, expectedHash: String): Boolean {
        val actual = hashPassword(password, saltHex)
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.UTF_8),
            expectedHash.toByteArray(Charsets.UTF_8)
        )
    }

    fun generateTotpSecret(length: Int = 16): String {
        return buildString {
            repeat(length) {
                append(BASE32_ALPHABET[random.nextInt(BASE32_ALPHABET.length)])
            }
        }
    }

    fun generateBackupCode(): String {
        val part1 = 1000 + random.nextInt(9000)
        val part2 = 1000 + random.nextInt(9000)
        return "RC-$part1-$part2"
    }

    /**
     * Generates a 6-digit RFC-6238 TOTP code rotating every 30 seconds.
     */
    fun generateTotpCode(secret: String, timeMillis: Long = System.currentTimeMillis()): String {
        val counter = timeMillis / 30_000L
        return hotp(secret, counter)
    }

    fun remainingSecondsInWindow(timeMillis: Long = System.currentTimeMillis()): Int {
        val elapsed = ((timeMillis / 1000L) % 30L).toInt()
        return 30 - elapsed
    }

    /**
     * Validates a 6-digit TOTP code allowing +/- 1 time window (30s drift tolerance)
     * or matching the user's backup recovery code.
     */
    fun verifyTwoFactorCode(
        code: String,
        secret: String,
        backupCode: String,
        timeMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val normalized = code.trim().uppercase()
        if (normalized == backupCode.uppercase()) return true
        if (normalized.length != 6 || normalized.any { !it.isDigit() }) return false

        val counter = timeMillis / 30_000L
        return (-1L..1L).any { offset ->
            hotp(secret, counter + offset) == normalized
        }
    }

    private fun hotp(secret: String, counter: Long): String {
        val keyBytes = secret.toByteArray(Charsets.UTF_8)
        val data = ByteBuffer.allocate(8).putLong(counter).array()
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA1"))
        val hmac = mac.doFinal(data)
        val offset = hmac.last().toInt() and 0x0F
        val binary =
            ((hmac[offset].toInt() and 0x7F) shl 24) or
                ((hmac[offset + 1].toInt() and 0xFF) shl 16) or
                ((hmac[offset + 2].toInt() and 0xFF) shl 8) or
                (hmac[offset + 3].toInt() and 0xFF)
        val otp = binary % 10.0.pow(6).toInt()
        return otp.toString().padStart(6, '0')
    }
}
