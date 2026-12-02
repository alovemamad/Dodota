package ir.mmd.dodota.util

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.io.encoding.Base64

object SecurityHelper {

    private const val LEGACY_SALT = "DODOTA_FINANCE_SECURE_SALT_2026"
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val PBKDF2_KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val PIN_PREFIX = "pbkdf2_v1"
    private const val RECOVERY_PREFIX = "pbkdf2_rc_v1"

    /**
     * Hashes a 4 to 6 digit PIN using PBKDF2WithHmacSHA256 with a unique per-user 16-byte random salt.
     */
    fun hashPin(pin: String): String {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val derived = derivePbkdf2(pin.toCharArray(), salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS)
        val saltB64 = Base64.encode(salt)
        val hashB64 = Base64.encode(derived)
        return "$PIN_PREFIX\$$PBKDF2_ITERATIONS\$$saltB64\$$hashB64"
    }

    /**
     * Verifies if the entered PIN matches the stored hash (PBKDF2 or legacy salted SHA-256).
     */
    fun verifyPin(pin: String, storedHash: String): Boolean {
        if (storedHash.isBlank() || pin.isBlank()) return false
        return if (storedHash.startsWith("$PIN_PREFIX\$")) {
            verifyPbkdf2(pin, storedHash, PIN_PREFIX)
        } else {
            val expectedLegacy = legacySha256(pin).toByteArray(Charsets.UTF_8)
            val actualBytes = storedHash.trim().toByteArray(Charsets.UTF_8)
            MessageDigest.isEqual(expectedLegacy, actualBytes)
        }
    }

    /**
     * Returns true if the stored hash uses the legacy SHA-256 scheme and should be upgraded to PBKDF2 on unlock.
     */
    fun needsPinRehash(storedHash: String): Boolean {
        return storedHash.isNotBlank() && !storedHash.startsWith("$PIN_PREFIX\$")
    }

    /**
     * Hashes the emergency recovery code using PBKDF2WithHmacSHA256 so it is never persisted in plaintext.
     */
    fun hashRecoveryCode(code: String): String {
        val normalized = code.trim().uppercase()
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val derived = derivePbkdf2(normalized.toCharArray(), salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS)
        val saltB64 = Base64.encode(salt)
        val hashB64 = Base64.encode(derived)
        return "$RECOVERY_PREFIX\$$PBKDF2_ITERATIONS\$$saltB64\$$hashB64"
    }

    fun isRecoveryCodeHashed(storedValue: String): Boolean {
        return storedValue.startsWith("$RECOVERY_PREFIX\$")
    }

    /**
     * Verifies an entered emergency recovery code against either a PBKDF2 hash or legacy plaintext value.
     */
    fun verifyRecoveryCode(enteredCode: String, storedValue: String): Boolean {
        val normalizedEntered = enteredCode.trim().uppercase()
        if (normalizedEntered.isBlank() || storedValue.isBlank()) return false
        return if (storedValue.startsWith("$RECOVERY_PREFIX\$")) {
            verifyPbkdf2(normalizedEntered, storedValue, RECOVERY_PREFIX)
        } else {
            val a = normalizedEntered.toByteArray(Charsets.UTF_8)
            val b = storedValue.trim().uppercase().toByteArray(Charsets.UTF_8)
            MessageDigest.isEqual(a, b)
        }
    }

    private fun verifyPbkdf2(input: String, encoded: String, expectedPrefix: String): Boolean {
        val parts = encoded.split('$')
        if (parts.size != 4 || parts[0] != expectedPrefix) return false
        val iterations = parts[1].toIntOrNull() ?: return false
        if (iterations < 10_000) return false
        return try {
            val salt = Base64.decode(parts[2])
            val expectedHash = Base64.decode(parts[3])
            val actualHash = derivePbkdf2(input.toCharArray(), salt, iterations, expectedHash.size * 8)
            MessageDigest.isEqual(actualHash, expectedHash)
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun derivePbkdf2(chars: CharArray, salt: ByteArray, iterations: Int, keyBits: Int): ByteArray {
        val spec = PBEKeySpec(chars, salt, iterations, keyBits)
        return try {
            val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun legacySha256(pin: String): String {
        val input = "$LEGACY_SALT:$pin"
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * Generates a secure human-readable Recovery Code (e.g. DODOTA-7X9K-3M2W).
     */
    fun generateRecoveryCode(): String {
        val charPool = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
        val random = SecureRandom()
        fun randomSegment(length: Int): String {
            return (1..length)
                .map { charPool[random.nextInt(charPool.length)] }
                .joinToString("")
        }
        return "DODOTA-${randomSegment(4)}-${randomSegment(4)}"
    }
}
