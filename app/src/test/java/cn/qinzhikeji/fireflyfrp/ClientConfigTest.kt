package cn.qinzhikeji.fireflyfrp

import cn.qinzhikeji.fireflyfrp.data.ClientConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClientConfigTest {
    @Test
    fun parsesLockedConfig() {
        val cfg = ClientConfig.parse(
            """{"serverUrl":"https://api.example.com/","lockServerUrl":true,"pollIntervalSeconds":5,"requestTimeoutSeconds":15,"trustedCertificates":["AA:BB"]}"""
        )
        assertEquals("https://api.example.com", cfg.serverUrl)
        assertTrue(cfg.lockServerUrl)
        assertFalse(cfg.isServerUrlVisible)
        assertEquals(5, cfg.pollIntervalSeconds)
        assertEquals(15, cfg.requestTimeoutSeconds)
        assertEquals(listOf("AA:BB"), cfg.trustedCertificates)
        assertNull(cfg.loadError)
        assertEquals("https://api.example.com", cfg.effectiveServerUrl("http://ignored"))
    }

    @Test
    fun lockedConfigRequiresValidUrl() {
        val cfg = ClientConfig.parse("""{"lockServerUrl":true,"serverUrl":"ftp://x"}""")
        assertNotNull(cfg.loadError)
    }

    @Test
    fun unlockedConfigUsesEnteredUrl() {
        val cfg = ClientConfig.parse("""{}""")
        assertTrue(cfg.isServerUrlVisible)
        assertEquals("http://10.0.0.2:8000", cfg.effectiveServerUrl(" http://10.0.0.2:8000/ "))
        assertTrue(ClientConfig.isValidServerUrl("https://example.com"))
        assertFalse(ClientConfig.isValidServerUrl("example.com"))
    }
}
