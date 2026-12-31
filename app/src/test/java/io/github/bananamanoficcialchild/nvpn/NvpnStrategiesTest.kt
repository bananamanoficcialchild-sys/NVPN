package io.github.bananamanoficcialchild.nvpn

import io.github.bananamanoficcialchild.nvpn.core.NvpnStrategies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NvpnStrategiesTest {
    @Test
    fun topFiveStrategiesMatchRussianCellularBenchmarkV2() {
        assertEquals(5, NvpnStrategies.ALL.size)
        assertEquals(
            listOf(
                "step_split_dense",
                "step_split_wide",
                "oob1_tlsrec_end",
                "kernel_mss128_step",
                "auto_chain"
            ),
            NvpnStrategies.ALL.map { it.id }
        )
        assertEquals("step_split_dense", NvpnStrategies.defaultStrategy().id)
    }

    @Test
    fun everyStrategyEnforcesMandatoryIpv4Prefix() {
        val expectedPrefix = listOf(
            "ciadpi", "-i", "127.0.0.1", "-X", "-N", "-U",
            "-c", "512", "-u", "1800", "-T", "2.5:65536", "-W", "1.5:1:65536"
        )
        for (s in NvpnStrategies.ALL) {
            assertEquals(expectedPrefix, s.fullArgs.take(expectedPrefix.size))
            assertTrue("Strategy ${s.id} must enforce -X IPv4-only", "-X" in s.fullArgs)
            assertFalse("Strategy ${s.id} must not use failed fake/TTL flags", s.fullArgs.any { it.startsWith("-f") || it.startsWith("-t") })
        }
        assertTrue("--tubr-mss" in NvpnStrategies.byId("kernel_mss128_step").fullArgs)
        assertTrue(NvpnStrategies.byId("auto_chain").hasAutoGroups())
        assertFalse(NvpnStrategies.byId("step_split_dense").hasAutoGroups())
    }

    @Test
    fun orderedWithPreferredFirstPutsSelectedAtHead() {
        val ordered = NvpnStrategies.orderedWithPreferredFirst("oob1_tlsrec_end")
        assertEquals(5, ordered.size)
        assertEquals("oob1_tlsrec_end", ordered.first().id)
        assertEquals(5, ordered.map { it.id }.toSet().size)
    }
}
