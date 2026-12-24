package com.kiosknight.app

import com.kiosknight.app.security.PinHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    @Test
    fun hashAndVerifyRoundTrip() {
        val salt = PinHasher.newSalt()
        val hash = PinHasher.hash("2468", salt)
        assertTrue(PinHasher.verify("2468", salt, hash))
        assertFalse(PinHasher.verify("2469", salt, hash))
        assertFalse(PinHasher.verify("2468", PinHasher.newSalt(), hash))
        assertFalse(PinHasher.verify("", salt, hash))
    }

    @Test
    fun saltIsRandom() {
        assertNotEquals(PinHasher.newSalt(), PinHasher.newSalt())
    }

    @Test
    fun pinRules() {
        assertTrue(PinHasher.isAcceptablePin("1234"))
        assertTrue(PinHasher.isAcceptablePin("12345678"))
        assertFalse(PinHasher.isAcceptablePin("123"))
        assertFalse(PinHasher.isAcceptablePin("123456789"))
        assertFalse(PinHasher.isAcceptablePin("12a4"))
        assertFalse(PinHasher.isAcceptablePin(""))
    }

    @Test
    fun hashIsDeterministicForSameSalt() {
        val salt = PinHasher.newSalt()
        assertEquals(PinHasher.hash("1357", salt), PinHasher.hash("1357", salt))
        assertNotEquals(PinHasher.hash("1357", salt), PinHasher.hash("1358", salt))
    }

    @Test
    fun malformedSaltOrHashIsRejected() {
        val salt = PinHasher.newSalt()
        val hash = PinHasher.hash("2468", salt)
        assertFalse(PinHasher.verify("2468", "not-base64!", hash))
        assertFalse(PinHasher.verify("2468", salt, "not-base64!"))
        assertFalse(PinHasher.verify("2468", "", hash))
        assertFalse(PinHasher.verify("2468", salt, ""))
    }
}
