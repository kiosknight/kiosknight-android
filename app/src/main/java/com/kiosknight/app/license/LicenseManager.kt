package com.kiosknight.app.license

import org.json.JSONObject
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

data class LicenseInfo(
    val licenseId: String,
    val plan: String,
    val maxDevices: Int,
    val issuedAt: Long,
    val expiresAt: Long?,
    val androidId: String?
)

sealed class LicenseResult {
    data class Valid(val info: LicenseInfo) : LicenseResult()
    data class Invalid(val reason: String) : LicenseResult()
}

/**
 * Offline license key verification.
 *
 * Key format: KN1.<base64url(payload JSON)>.<base64url(ECDSA-P256 SHA-256 DER signature)>
 * The signature covers the ASCII string "KN1.<payload>".
 *
 * Payload:
 *   v: 1
 *   id: unique license id
 *   plan: "multi-device"
 *   maxDevices: maximum number of tablets unlocked by the plan
 *   issuedAt: epoch seconds
 *   expiresAt: optional epoch seconds; omitted/null = never expires
 *   androidId: optional Android ID this key is bound to
 *
 * Signing is done outside the app with the KioskKnight private key (tools/issue_license.py).
 */
object LicenseManager {
    const val TOKEN_PREFIX = "KN1"

    /** ECDSA P-256 public key (X.509 SubjectPublicKeyInfo, base64). Private key is NOT in this repo. */
    const val PRODUCTION_PUBLIC_KEY_B64 =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEZhnVDIWMt1j6mWDcYTwuqY89pXpTchPgj9gRklLRj+2nr5NCt3MLHD+/quhh7m+JppSi6eMWWgrLhASLpDIUxA=="

    private val urlDecoder: Base64.Decoder = Base64.getUrlDecoder()

    fun verify(
        token: String,
        androidId: String? = null,
        nowEpochSeconds: Long = System.currentTimeMillis() / 1000L,
        publicKeyBase64: String = PRODUCTION_PUBLIC_KEY_B64
    ): LicenseResult {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) return LicenseResult.Invalid("Enter a license key.")
        val parts = trimmed.split('.')
        if (parts.size != 3 || parts[0] != TOKEN_PREFIX) {
            return LicenseResult.Invalid("This is not a KioskKnight license key.")
        }
        return try {
            val payloadBytes = urlDecoder.decode(parts[1])
            val signatureBytes = urlDecoder.decode(parts[2])
            val signedBytes = "${parts[0]}.${parts[1]}".toByteArray(Charsets.US_ASCII)

            val publicKeyBytes = Base64.getDecoder().decode(publicKeyBase64)
            val publicKey = KeyFactory.getInstance("EC")
                .generatePublic(X509EncodedKeySpec(publicKeyBytes))
            val verifier = Signature.getInstance("SHA256withECDSA")
            verifier.initVerify(publicKey)
            verifier.update(signedBytes)
            if (!verifier.verify(signatureBytes)) {
                return LicenseResult.Invalid("License key signature is invalid.")
            }

            val json = JSONObject(String(payloadBytes, Charsets.UTF_8))
            if (json.optInt("v", 0) != 1) {
                return LicenseResult.Invalid("Unsupported license key version.")
            }
            val licenseId = json.optString("id", "").trim()
            if (licenseId.isEmpty()) {
                return LicenseResult.Invalid("License key is missing an ID.")
            }
            val maxDevices = json.optInt("maxDevices", 0)
            if (maxDevices < 1) {
                return LicenseResult.Invalid("License key does not allow any devices.")
            }
            val issuedAt = json.optLong("issuedAt", 0L)
            val expiresAt = if (json.has("expiresAt") && !json.isNull("expiresAt")) {
                json.optLong("expiresAt", 0L)
            } else {
                null
            }
            if (expiresAt != null && expiresAt > 0L && nowEpochSeconds > expiresAt) {
                return LicenseResult.Invalid("License key has expired.")
            }
            val boundAndroidId = json.optString("androidId", "").trim().ifEmpty { null }
            if (boundAndroidId != null && androidId != null && boundAndroidId != androidId) {
                return LicenseResult.Invalid("This license key is registered to a different device.")
            }
            LicenseResult.Valid(
                LicenseInfo(
                    licenseId = licenseId,
                    plan = json.optString("plan", "multi-device"),
                    maxDevices = maxDevices,
                    issuedAt = issuedAt,
                    expiresAt = expiresAt,
                    androidId = boundAndroidId
                )
            )
        } catch (_: Exception) {
            LicenseResult.Invalid("License key is invalid or corrupted.")
        }
    }
}
