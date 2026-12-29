package com.example.companion2

import java.security.MessageDigest
import java.security.SecureRandom

// The optional Settings PIN lock. Pure Kotlin (no Android classes) so it can be unit tested.
//
// Security rules kept here:
//  - the PIN itself is never stored: only a random salt and the salted SHA-256 hash are kept
//  - there is no default PIN and no master key; the lock is simply off until a PIN is set
//  - only 4 to 6 plain ASCII digits are accepted ("^[0-9]{4,6}$")
//  - hashes are compared in constant time (MessageDigest.isEqual)
//  - 5 wrong PINs in a row start a 30-second cooldown
object PinLock {
    const val MIN_LENGTH = 4
    const val MAX_LENGTH = 6
    const val MAX_ATTEMPTS = 5
    const val LOCKOUT_MS = 30_000L
    const val SALT_BYTES = 16

    private val PIN_PATTERN = Regex("^[0-9]{4,6}$")
    private const val HEX = "0123456789abcdef"

    // True only for 4 to 6 ASCII digits: no spaces, letters or full-width digits
    fun isValidPin(pin: String): Boolean = PIN_PATTERN.matches(pin)

    // A fresh random salt as lowercase hex (32 characters for 16 bytes)
    fun generateSalt(): String {
        val bytes = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(bytes)
        return bytes.toHex()
    }

    // SHA-256 of the salt and the PIN together, as lowercase hex.
    // The salt is fixed-length hex, so "salt:pin" is unambiguous.
    fun hashPin(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt.toByteArray(Charsets.UTF_8))
        digest.update(':'.code.toByte())
        digest.update(pin.toByteArray(Charsets.UTF_8))
        return digest.digest().toHex()
    }

    // Constant-time check of a PIN against the stored salt and hash.
    // A missing, malformed or blank value never matches.
    fun verifyPin(pin: String, salt: String, expectedHash: String): Boolean {
        if (!isValidPin(pin) || salt.isBlank() || expectedHash.isBlank()) return false
        val actual = hashPin(pin, salt).toByteArray(Charsets.UTF_8)
        val expected = expectedHash.trim().lowercase().toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(actual, expected)
    }

    // Wrong attempts in a row and the end of a cooldown (milliseconds since 1970)
    data class LockState(val failedAttempts: Int = 0, val lockedUntilMs: Long = 0L)

    // Milliseconds left in the cooldown at nowMs (0 when not locked out)
    fun cooldownRemainingMs(state: LockState, nowMs: Long): Long =
        (state.lockedUntilMs - nowMs).coerceAtLeast(0L)

    fun isLockedOut(state: LockState, nowMs: Long): Boolean = cooldownRemainingMs(state, nowMs) > 0L

    // One more wrong PIN: the 5th in a row starts a 30-second cooldown and resets the count.
    // While a cooldown is running the state stays as it is, so it never gets longer.
    fun recordFailure(state: LockState, nowMs: Long): LockState {
        if (isLockedOut(state, nowMs)) return state
        val attempts = state.failedAttempts + 1
        return if (attempts >= MAX_ATTEMPTS) LockState(0, nowMs + LOCKOUT_MS)
        else LockState(attempts, state.lockedUntilMs)
    }

    // A right PIN clears the failed count and any cooldown
    fun recordSuccess(): LockState = LockState()

    private fun ByteArray.toHex(): String = buildString(size * 2) {
        for (b in this@toHex) {
            val v = b.toInt() and 0xff
            append(HEX[v ushr 4])
            append(HEX[v and 0x0f])
        }
    }
}
