package com.esim.keepalive

import com.esim.keepalive.data.AdvancedConfig
import com.esim.keepalive.data.RepoConfig
import com.esim.keepalive.data.TrafficBudgetCalculator
import com.esim.keepalive.data.TrafficFormatter
import com.esim.keepalive.data.TrafficTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepAliveModelsTest {

    @Test
    fun `preset tiers contain expected kb values`() {
        val kbs = TrafficTier.PRESETS.map { it.kb }
        assertEquals(listOf(10, 50, 100, 256, 512, 1024), kbs)
        assertNotNull(TrafficTier.findPreset(100))
        assertNull(TrafficTier.findPreset(77))
    }

    @Test
    fun `repo config builds clean raw github url`() {
        val config = RepoConfig(
            ownerRepo = "alice/esim-keepalive/",
            branch = "main",
            baseUrl = "https://raw.githubusercontent.com/"
        )
        assertTrue(config.isValid())
        assertEquals(
            "https://raw.githubusercontent.com/alice/esim-keepalive/main/payloads/100kb.bin",
            config.buildRawUrl("/payloads/100kb.bin")
        )
        assertEquals(
            "https://raw.githubusercontent.com/alice/esim-keepalive/main/payloads/10kb.bin?t=12345",
            config.buildRawUrl("payloads/10kb.bin", cacheBuster = 12345L)
        )
    }

    @Test
    fun `invalid repo config is rejected`() {
        assertFalse(RepoConfig(ownerRepo = "invalid_repo").isValid())
        assertFalse(RepoConfig(ownerRepo = "alice/repo", branch = "").isValid())
        assertFalse(RepoConfig(ownerRepo = "alice/repo", baseUrl = "ftp://example.com").isValid())
    }

    @Test
    fun `traffic formatter formats bytes kb and mb accurately`() {
        assertEquals("0 B", TrafficFormatter.formatBytes(-5))
        assertEquals("512 B", TrafficFormatter.formatBytes(512))
        assertEquals("10.00 KB", TrafficFormatter.formatBytes(10 * 1024L))
        assertEquals("1.50 MB", TrafficFormatter.formatBytes(1536 * 1024L))
    }

    @Test
    fun `traffic budget calculator subtracts handshake and protocol overhead`() {
        assertEquals(1L, TrafficBudgetCalculator.estimateBodyBytesForTotalTraffic(4 * 1024L))
        val tenKbBody = TrafficBudgetCalculator.estimateBodyBytesForTotalTraffic(10 * 1024L)
        assertTrue(tenKbBody in 5000L..6000L)
        val hundredKbBody = TrafficBudgetCalculator.estimateBodyBytesForTotalTraffic(100 * 1024L)
        assertTrue(hundredKbBody in 92_000L..95_000L)
    }

    @Test
    fun `advanced config sanitizes bounds and applies to budget`() {
        val clamped = AdvancedConfig(
            minOverheadBytes = -100L,
            protocolEfficiency = 1.5,
            cutoffMarginBytes = 999_999L,
            readBufferBytes = 10,
            timeoutSeconds = 200
        ).sanitized()
        assertEquals(0L, clamped.minOverheadBytes)
        assertEquals(1.0, clamped.protocolEfficiency, 0.0001)
        assertEquals(16_384L, clamped.cutoffMarginBytes)
        assertEquals(256, clamped.readBufferBytes)
        assertEquals(60, clamped.timeoutSeconds)

        val customBody = TrafficBudgetCalculator.estimateBodyBytesForTotalTraffic(
            100 * 1024L,
            AdvancedConfig(minOverheadBytes = 2400L, protocolEfficiency = 0.90)
        )
        assertEquals(90_000L, customBody)
    }
}
