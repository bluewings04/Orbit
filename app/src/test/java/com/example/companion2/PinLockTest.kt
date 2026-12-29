package com.example.companion2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The Settings PIN lock: 4-6 ASCII digits, a salted SHA-256 hash (never the PIN itself),
// constant-time verification, and a 30-second cooldown after 5 wrong tries in a row.
class PinLockTest {
    @Test fun pinsAreFourToSixAsciiDigits() {
        for (pin in listOf("1234", "0000", "987654", "12345", "123456")) {
            assertTrue("should be valid: $pin", PinLock.isValidPin(pin))
        }
        for (pin in listOf("", " ", "123", "1234567", "12a4", "12 34", " 1234", "1234 ", "-1234",
            "１２３４", "١٢٣٤", "abcd")) {
            assertFalse("should be rejected: $pin", PinLock.isValidPin(pin))
        }
    }

    @Test fun theHashIsSaltedSha256NotThePin() {
        val salt = PinLock.generateSalt()
        val hash = PinLock.hashPin("2468", salt)
        assertEquals(64, hash.length)
        assertTrue(hash.all { it in "0123456789abcdef" })
        assertFalse(hash.contains("2468"))
        // Known SHA-256 vector: sha256("salt:2468")
        val hex = "0123456789abcdef"
        val expected = java.security.MessageDigest.getInstance("SHA-256")
            .digest("$salt:2468".toByteArray(Charsets.UTF_8))
            .joinToString("") { b ->
                val v = b.toInt() and 0xff
                "${hex[v ushr 4]}${hex[v and 0x0f]}"
            }
        assertEquals(expected, hash)
        // Same PIN, different salt: different hash
        assertNotEquals(hash, PinLock.hashPin("2468", PinLock.generateSalt()))
        // Different PIN, same salt: different hash
        assertNotEquals(hash, PinLock.hashPin("2469", salt))
    }

    @Test fun verifyAcceptsOnlyTheRightPin() {
        val salt = PinLock.generateSalt()
        val hash = PinLock.hashPin("13579", salt)
        assertTrue(PinLock.verifyPin("13579", salt, hash))
        assertFalse(PinLock.verifyPin("13578", salt, hash))
        assertFalse(PinLock.verifyPin("13579", PinLock.generateSalt(), hash))
        assertFalse(PinLock.verifyPin("1357", salt, hash))
        assertFalse(PinLock.verifyPin("13579", "", hash))
        assertFalse(PinLock.verifyPin("13579", salt, ""))
        assertFalse(PinLock.verifyPin("", salt, hash))
    }

    @Test fun saltsAreRandomAndLongEnough() {
        val a = PinLock.generateSalt()
        val b = PinLock.generateSalt()
        assertEquals(PinLock.SALT_BYTES * 2, a.length)
        assertTrue(a.all { it in "0123456789abcdef" })
        assertNotEquals(a, b)
    }

    @Test fun fiveWrongAttemptsStartAThirtySecondCooldown() {
        val t0 = 1_000_000L
        var state = PinLock.LockState()
        for (i in 1..4) {
            state = PinLock.recordFailure(state, t0)
            assertEquals(i, state.failedAttempts)
            assertEquals(0L, state.lockedUntilMs)
            assertFalse(PinLock.isLockedOut(state, t0))
        }
        state = PinLock.recordFailure(state, t0)
        assertEquals(0, state.failedAttempts)          // count starts over after the cooldown starts
        assertEquals(t0 + PinLock.LOCKOUT_MS, state.lockedUntilMs)
        assertTrue(PinLock.isLockedOut(state, t0))
        assertEquals(30_000L, PinLock.cooldownRemainingMs(state, t0))
        assertEquals(1L, PinLock.cooldownRemainingMs(state, t0 + 29_999L))
        assertTrue(PinLock.isLockedOut(state, t0 + 29_999L))
        assertEquals(0L, PinLock.cooldownRemainingMs(state, t0 + 30_000L))
        assertFalse(PinLock.isLockedOut(state, t0 + 30_000L))
        // Failures during a cooldown don't extend it
        val during = PinLock.recordFailure(state, t0 + 10_000L)
        assertEquals(state, during)
        // After the cooldown, counting starts again from the first try
        val after = PinLock.recordFailure(state, t0 + 30_000L)
        assertEquals(1, after.failedAttempts)
    }

    @Test fun aRightPinClearsTheCountAndCooldown() {
        var state = PinLock.LockState()
        repeat(3) { state = PinLock.recordFailure(state, 100L) }
        assertEquals(3, state.failedAttempts)
        val cleared = PinLock.recordSuccess()
        assertEquals(PinLock.LockState(), cleared)
        assertEquals(0, cleared.failedAttempts)
        assertEquals(0L, cleared.lockedUntilMs)
    }
}
