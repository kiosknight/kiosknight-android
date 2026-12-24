package com.kiosknight.app

import com.kiosknight.app.data.KioskConfig
import com.kiosknight.app.data.KioskMode
import com.kiosknight.app.security.PinHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KioskConfigTest {

    @Test
    fun jsonRoundTripPreservesFields() {
        val salt = PinHasher.newSalt()
        val original = KioskConfig(
            mode = KioskMode.URL,
            urls = listOf("https://example.com", "https://example.org/dashboard"),
            rotationIntervalSeconds = 20,
            pinHash = PinHasher.hash("4321", salt),
            pinSalt = salt
        )
        val restored = KioskConfig.fromJson(original.toJson())
        assertEquals(original, restored)
    }

    @Test
    fun invalidJsonFallsBackToDefaults() {
        val config = KioskConfig.fromJson("not json")
        assertEquals(KioskMode.URL, config.mode)
        assertFalse(config.isValid())
    }

    @Test
    fun urlNormalization() {
        assertEquals("https://example.com", KioskConfig.normalizeUrl("example.com"))
        assertEquals("http://example.com/path", KioskConfig.normalizeUrl("  http://example.com/path  "))
        assertEquals("ftp://example.com", KioskConfig.normalizeUrl("ftp://example.com"))
        assertEquals("", KioskConfig.normalizeUrl("   "))
        assertTrue(KioskConfig.isHttpUrl("https://example.com"))
        assertFalse(KioskConfig.isHttpUrl("ftp://example.com"))
        assertFalse(KioskConfig.isHttpUrl("https://"))
    }

    @Test
    fun urlModeValidation() {
        val salt = PinHasher.newSalt()
        val base = KioskConfig(
            mode = KioskMode.URL,
            pinHash = PinHasher.hash("1234", salt),
            pinSalt = salt
        )
        assertTrue(base.validationErrors().any { it.contains("URL") })

        val valid = base.copy(urls = listOf("https://example.com"))
        assertTrue(valid.validationErrors().isEmpty())

        val tooFast = valid.copy(rotationIntervalSeconds = 2)
        assertTrue(tooFast.validationErrors().any { it.contains("interval") })
    }

    @Test
    fun appModeRequiresTargetAndPin() {
        val config = KioskConfig(mode = KioskMode.APP, targetPackage = "")
        val errors = config.validationErrors()
        assertTrue(errors.any { it.contains("PIN") })
        assertTrue(errors.any { it.contains("app") })

        val salt = PinHasher.newSalt()
        val valid = KioskConfig(
            mode = KioskMode.APP,
            targetPackage = "com.example.app",
            pinHash = PinHasher.hash("1234", salt),
            pinSalt = salt
        )
        assertTrue(valid.validationErrors().isEmpty())
    }

    @Test
    fun normalizedUrlsFilterBlankAndAddScheme() {
        val config = KioskConfig(urls = listOf(" example.com ", "", "http://example.org/path", "   "))
        assertEquals(listOf("https://example.com", "http://example.org/path"), config.normalizedUrls)
    }

    @Test
    fun urlModeRejectsNonHttpSchemes() {
        val salt = PinHasher.newSalt()
        val config = KioskConfig(
            mode = KioskMode.URL,
            urls = listOf("ftp://example.com"),
            pinHash = PinHasher.hash("1234", salt),
            pinSalt = salt
        )
        assertTrue(config.validationErrors().any { it.contains("http") })
    }

    @Test
    fun rotationIntervalIsClampedWhenLoaded() {
        val low = KioskConfig.fromJson("""{"rotationIntervalSeconds": 1}""")
        val high = KioskConfig.fromJson("""{"rotationIntervalSeconds": 99999}""")
        assertEquals(KioskConfig.MIN_ROTATION_SECONDS, low.rotationIntervalSeconds)
        assertEquals(KioskConfig.MAX_ROTATION_SECONDS, high.rotationIntervalSeconds)
    }

    @Test
    fun unknownModeFallsBackToUrl() {
        val config = KioskConfig.fromJson("""{"mode":"UNKNOWN"}""")
        assertEquals(KioskMode.URL, config.mode)
    }
}
