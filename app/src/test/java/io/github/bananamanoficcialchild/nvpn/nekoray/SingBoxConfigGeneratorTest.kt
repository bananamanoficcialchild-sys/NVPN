package io.github.bananamanoficcialchild.nvpn.nekoray

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Verifies sing-box 1.14+ JSON generation for every supported protocol, WireGuard endpoints,
 * multi-hop Proxy Chains, Hybrid Anti-DPI Shielding, Routing Presets, Custom Rules, TLS Fragment,
 * Multiplex (h2mux), Allow LAN, and Clash API.
 *
 * When `nvpn.singbox.bin` (or env `NVPN_SINGBOX_BIN`) points to a real `sing-box` 1.14 binary,
 * runs `sing-box check -c <file>` on EVERY generated config to prove zero schema errors!
 */
class SingBoxConfigGeneratorTest {

    private fun resolveSingBoxBin(): File? {
        val prop = System.getProperty("nvpn.singbox.bin")?.takeIf { it.isNotBlank() }
            ?: System.getenv("NVPN_SINGBOX_BIN")?.takeIf { it.isNotBlank() }
            ?: return null
        val f = File(prop)
        return if (f.exists() && f.canExecute()) f else null
    }

    private fun assertValidSingBoxConfig(label: String, json: String) {
        // Basic structural validation
        val obj = JSONObject(json)
        assertTrue("$label missing inbounds", obj.has("inbounds"))
        assertTrue("$label missing outbounds", obj.has("outbounds"))
        assertTrue("$label missing route", obj.has("route"))

        val bin = resolveSingBoxBin() ?: return
        val tmp = File.createTempFile("nvpn-sb-check-", ".json")
        try {
            tmp.writeText(json)
            val proc = ProcessBuilder(bin.absolutePath, "check", "-c", tmp.absolutePath)
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().use { it.readText() }
            val finished = proc.waitFor(10, TimeUnit.SECONDS)
            assertTrue("$label sing-box check timed out", finished)
            assertEquals("$label failed sing-box check:\n$out\nJSON:\n$json", 0, proc.exitValue())
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun generatesValidConfigsForAllProtocolsWithRealSingBoxCheck() {
        val core = NekoCoreSettings(
            routingPreset = RoutingPreset.BYPASS_RU_AND_LAN,
            blockAds = true,
            tlsFragment = true,
            muxEnabled = true,
            allowLan = true,
            lanPort = 20808,
            sniffEnabled = true
        )
        val rules = listOf(
            CustomRouteRule(matchType = RouteMatchType.DOMAIN_SUFFIX, value = "instagram.com", action = RouteAction.PROXY),
            CustomRouteRule(matchType = RouteMatchType.DOMAIN, value = "gosuslugi.ru", action = RouteAction.DIRECT),
            CustomRouteRule(matchType = RouteMatchType.IP_CIDR, value = "10.99.0.0/16", action = RouteAction.BLOCK)
        )

        val profiles = listOf(
            ProxyProfile(
                id = "vless-reality",
                name = "VLESS REALITY",
                type = ProfileType.VLESS,
                server = "1.2.3.4",
                port = 443,
                uuid = "11111111-2222-3333-4444-555555555555",
                flow = "xtls-rprx-vision",
                security = "reality",
                sni = "www.microsoft.com",
                fingerprint = "chrome",
                publicKey = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
                shortId = "abcd1234",
                shieldWithAntiDpi = true
            ),
            ProxyProfile(
                id = "vless-ws",
                name = "VLESS WS TLS",
                type = ProfileType.VLESS,
                server = "ws.example.com",
                port = 443,
                uuid = "11111111-2222-3333-4444-555555555555",
                security = "tls",
                sni = "ws.example.com",
                transport = "ws",
                path = "/vless",
                host = "ws.example.com"
            ),
            ProxyProfile(
                id = "vmess-grpc",
                name = "VMess gRPC",
                type = ProfileType.VMESS,
                server = "vm.example.com",
                port = 443,
                uuid = "11111111-2222-3333-4444-555555555555",
                security = "tls",
                sni = "vm.example.com",
                transport = "grpc",
                serviceName = "mygrpc"
            ),
            ProxyProfile(
                id = "trojan",
                name = "Trojan",
                type = ProfileType.TROJAN,
                server = "tr.example.com",
                port = 443,
                password = "secret",
                security = "tls",
                sni = "tr.example.com"
            ),
            ProxyProfile(
                id = "ss",
                name = "Shadowsocks",
                type = ProfileType.SHADOWSOCKS,
                server = "ss.example.com",
                port = 8388,
                method = "aes-256-gcm",
                password = "secret"
            ),
            ProxyProfile(
                id = "hy2",
                name = "Hysteria2",
                type = ProfileType.HYSTERIA2,
                server = "hy2.example.com",
                port = 8443,
                password = "secret",
                sni = "hy2.example.com",
                obfs = "salamander",
                obfsPassword = "obfs"
            ),
            ProxyProfile(
                id = "tuic",
                name = "TUIC",
                type = ProfileType.TUIC,
                server = "tuic.example.com",
                port = 443,
                uuid = "11111111-2222-3333-4444-555555555555",
                password = "secret",
                sni = "tuic.example.com"
            ),
            ProxyProfile(
                id = "wg",
                name = "WireGuard",
                type = ProfileType.WIREGUARD,
                server = "162.159.192.1",
                port = 2408,
                wgPrivateKey = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
                wgPeerPublicKey = "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB=",
                wgAddress = "10.0.0.2/32",
                wgMtu = 1408
            ),
            ProxyProfile(
                id = "anytls",
                name = "AnyTLS",
                type = ProfileType.ANYTLS,
                server = "any.example.com",
                port = 443,
                password = "secret",
                sni = "any.example.com"
            ),
            ProxyProfile(
                id = "socks",
                name = "SOCKS5",
                type = ProfileType.SOCKS,
                server = "10.0.0.5",
                port = 1080,
                username = "u",
                password = "p"
            ),
            ProxyProfile(
                id = "http",
                name = "HTTP TLS",
                type = ProfileType.HTTP,
                server = "proxy.example.com",
                port = 443,
                security = "tls",
                sni = "proxy.example.com"
            ),
            ProxyProfile(
                id = "ssh",
                name = "SSH",
                type = ProfileType.SSH,
                server = "ssh.example.com",
                port = 22,
                sshUser = "root",
                password = "pw"
            )
        )

        for (p in profiles) {
            val json = SingBoxConfigGenerator.generate(
                profile = p,
                options = SingBoxConfigGenerator.BuildOptions(
                    socksPort = 10808,
                    dnsPort = 10853,
                    clashApiPort = 19090,
                    antiDpiSocksPort = 18080,
                    allProfiles = profiles,
                    coreSettings = core,
                    customRules = rules
                )
            )
            assertValidSingBoxConfig(p.name, json)
            if (p.id == "vless-reality") {
                assertTrue("Hybrid Anti-DPI detour should be present", json.contains("nvpn-antidpi"))
            }
            if (p.id == "wg") {
                val root = JSONObject(json)
                assertTrue("WireGuard must use sing-box 1.14 endpoints", root.has("endpoints"))
            }
        }

        // Verify Multi-Hop Proxy Chain (SOCKS -> VLESS REALITY) + Hybrid Anti-DPI Shield
        val chain = ProxyProfile(
            id = "chain-1",
            name = "2-Hop Chain",
            type = ProfileType.CHAIN,
            chainIds = listOf("socks", "vless-reality"),
            shieldWithAntiDpi = true
        )
        val chainJson = SingBoxConfigGenerator.generate(
            profile = chain,
            options = SingBoxConfigGenerator.BuildOptions(
                socksPort = 10808,
                dnsPort = 10853,
                clashApiPort = 19090,
                antiDpiSocksPort = 18080,
                allProfiles = profiles + chain,
                coreSettings = core,
                customRules = rules
            )
        )
        assertValidSingBoxConfig("2-Hop Chain", chainJson)
        assertTrue(chainJson.contains("\"hop-0\""))
        assertTrue(chainJson.contains("\"nvpn-antidpi\""))

        // Verify Auto-Fastest urltest group (Mavix Turbo) + TCP Fast Open
        val autoFast = ProxyProfile(
            id = "auto-fast-1",
            name = "Mavix Auto-Fastest",
            type = ProfileType.URLTEST_GROUP,
            chainIds = listOf("vless-reality", "trojan", "hy2")
        )
        val autoFastJson = SingBoxConfigGenerator.generate(
            profile = autoFast,
            options = SingBoxConfigGenerator.BuildOptions(
                socksPort = 10808,
                dnsPort = 10853,
                clashApiPort = 19090,
                allProfiles = profiles + autoFast,
                coreSettings = core.copy(turboLowLatency = true),
                customRules = rules
            )
        )
        assertValidSingBoxConfig("Auto-Fastest Group", autoFastJson)
        assertTrue(autoFastJson.contains("\"urltest\""))
        assertTrue(autoFastJson.contains("\"tcp_fast_open\": true"))
    }
}
