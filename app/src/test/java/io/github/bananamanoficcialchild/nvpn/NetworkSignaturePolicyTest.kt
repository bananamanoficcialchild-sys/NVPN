package io.github.bananamanoficcialchild.nvpn

import io.github.bananamanoficcialchild.nvpn.core.NetworkSignaturePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkSignaturePolicyTest {
    @Test
    fun buildsStableCellularAndWifiSignatures() {
        val cell = NetworkSignaturePolicy.buildSignature(
            transport = "CELLULAR",
            operatorCode = "25001",
            operatorName = "MTS RUS",
            wifiSsid = "",
            dhcpServer = "",
            interfaceName = "rmnet0",
            defaultGateway = "10.0.0.1",
            dnsServers = listOf("8.8.8.8")
        )
        assertEquals("CELLULAR|25001|mts rus", cell)

        val wifi = NetworkSignaturePolicy.buildSignature(
            transport = "WIFI",
            operatorCode = "",
            operatorName = "",
            wifiSsid = "\"HomeWiFi\"",
            dhcpServer = "192.168.1.1",
            interfaceName = "wlan0",
            defaultGateway = "192.168.1.1",
            dnsServers = listOf("2001:4860:4860::8888", "192.168.1.1", "8.8.8.8")
        )
        assertEquals("WIFI|homewifi|192.168.1.1|192.168.1.1|192.168.1.1,8.8.8.8", wifi)
    }

    @Test
    fun rescanTriggersOnlyWhenConnectedAutoAdaptAndNetworkChanges() {
        assertTrue(NetworkSignaturePolicy.shouldTriggerRescan(true, true, "CELLULAR|25001|mts", "WIFI|home|1.1.1.1||"))
        assertFalse(NetworkSignaturePolicy.shouldTriggerRescan(false, true, "CELLULAR|25001|mts", "WIFI|home|1.1.1.1||"))
        assertFalse(NetworkSignaturePolicy.shouldTriggerRescan(true, false, "CELLULAR|25001|mts", "WIFI|home|1.1.1.1||"))
        assertFalse(NetworkSignaturePolicy.shouldTriggerRescan(true, true, "CELLULAR|25001|mts", "CELLULAR|25001|mts"))
    }

    @Test
    fun lruNetworkStrategyMapEvictsOldestBeyondCapacity() {
        var json = "{}"
        json = NetworkSignaturePolicy.updateNetworkStrategyMap(json, "net1", "step_split_dense", 2)
        json = NetworkSignaturePolicy.updateNetworkStrategyMap(json, "net2", "oob1_tlsrec_end", 2)
        json = NetworkSignaturePolicy.updateNetworkStrategyMap(json, "net3", "kernel_mss128_step", 2)
        assertNull(NetworkSignaturePolicy.lookupNetworkStrategy(json, "net1"))
        assertEquals("oob1_tlsrec_end", NetworkSignaturePolicy.lookupNetworkStrategy(json, "net2"))
        assertEquals("kernel_mss128_step", NetworkSignaturePolicy.lookupNetworkStrategy(json, "net3"))
    }
}
