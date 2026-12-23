package com.kiosknight.app

import com.kiosknight.app.license.LicenseManager
import com.kiosknight.app.license.LicenseResult
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

class LicenseManagerTest {

    private val urlEncoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()

    private fun newKeyPair(): KeyPair {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        return generator.generateKeyPair()
    }

    private fun publicKeyBase64(keyPair: KeyPair): String =
        Base64.getEncoder().encodeToString(keyPair.public.encoded)

    private fun sign(keyPair: KeyPair, payload: JSONObject): String {
        val payloadB64 = urlEncoder.encodeToString(payload.toString().toByteArray(Charsets.UTF_8))
        val signed = "KN1.$payloadB64".toByteArray(Charsets.US_ASCII)
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(keyPair.private)
        signer.update(signed)
        return "KN1.$payloadB64.${urlEncoder.encodeToString(signer.sign())}"
    }

    private fun payload(androidId: String? = null, expiresAt: Long? = null): JSONObject {
        return JSONObject().apply {
            put("v", 1)
            put("id", "KN-TEST-0001")
            put("plan", "multi-device")
            put("maxDevices", 5)
            put("issuedAt", 1_700_000_000L)
            if (androidId != null) put("androidId", androidId)
            if (expiresAt != null) put("expiresAt", expiresAt)
        }
    }

    @Test
    fun acceptsValidSignedKey() {
        val keys = newKeyPair()
        val token = sign(keys, payload())
        val result = LicenseManager.verify(
            token,
            nowEpochSeconds = 1_800_000_000L,
            publicKeyBase64 = publicKeyBase64(keys)
        )
        assertTrue(result is LicenseResult.Valid)
        val info = (result as LicenseResult.Valid).info
        assertEquals("KN-TEST-0001", info.licenseId)
        assertEquals(5, info.maxDevices)
        assertEquals("multi-device", info.plan)
    }

    @Test
    fun rejectsTamperedPayload() {
        val keys = newKeyPair()
        val token = sign(keys, payload())
        val parts = token.split('.')
        val tamperedPayload = urlEncoder.encodeToString(
            payload().put("maxDevices", 999).toString().toByteArray(Charsets.UTF_8)
        )
        val tampered = "KN1.$tamperedPayload.${parts[2]}"
        val result = LicenseManager.verify(
            tampered,
            publicKeyBase64 = publicKeyBase64(keys)
        )
        assertTrue(result is LicenseResult.Invalid)
    }

    @Test
    fun rejectsWrongSigningKey() {
        val keys = newKeyPair()
        val otherKeys = newKeyPair()
        val token = sign(keys, payload())
        val result = LicenseManager.verify(
            token,
            publicKeyBase64 = publicKeyBase64(otherKeys)
        )
        assertTrue(result is LicenseResult.Invalid)
    }

    @Test
    fun rejectsExpiredKey() {
        val keys = newKeyPair()
        val token = sign(keys, payload(expiresAt = 1_700_000_100L))
        val result = LicenseManager.verify(
            token,
            nowEpochSeconds = 1_800_000_000L,
            publicKeyBase64 = publicKeyBase64(keys)
        )
        assertTrue(result is LicenseResult.Invalid)
        assertTrue((result as LicenseResult.Invalid).reason.contains("expired"))
    }

    @Test
    fun enforcesDeviceBinding() {
        val keys = newKeyPair()
        val token = sign(keys, payload(androidId = "device-a"))
        val good = LicenseManager.verify(
            token,
            androidId = "device-a",
            publicKeyBase64 = publicKeyBase64(keys)
        )
        assertTrue(good is LicenseResult.Valid)

        val bad = LicenseManager.verify(
            token,
            androidId = "device-b",
            publicKeyBase64 = publicKeyBase64(keys)
        )
        assertTrue(bad is LicenseResult.Invalid)
    }

    @Test
    fun rejectsGarbage() {
        val keys = newKeyPair()
        val result = LicenseManager.verify(
            "not-a-key",
            publicKeyBase64 = publicKeyBase64(keys)
        )
        assertTrue(result is LicenseResult.Invalid)
        assertTrue(LicenseManager.verify("", publicKeyBase64 = publicKeyBase64(keys)) is LicenseResult.Invalid)
    }
}
