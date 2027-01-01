package io.github.bananamanoficcialchild.nvpn.nekoray

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Base64

class NekoUriParserTest {

    @Test
    fun parsesVlessRealityAndRoundTripsShareUri() {
        val uri = "vless://11111111-2222-3333-4444-555555555555@de1.mavix.example:443" +
            "?encryption=none&flow=xtls-rprx-vision&security=reality&sni=www.microsoft.com" +
            "&fp=chrome&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&sid=abcd1234&type=tcp#Mavix%20DE"
        val res = NekoUriParser.parseAny(uri)
        assertTrue(res is NekoUriParser.ImportResult.Profiles)
        val p = (res as NekoUriParser.ImportResult.Profiles).items.single()
        assertEquals(ProfileType.VLESS, p.type)
        assertEquals("Mavix DE", p.name)
        assertEquals("de1.mavix.example", p.server)
        assertEquals(443, p.port)
        assertEquals("11111111-2222-3333-4444-555555555555", p.uuid)
        assertEquals("reality", p.security)
        assertEquals("xtls-rprx-vision", p.flow)
        assertEquals("www.microsoft.com", p.sni)
        assertEquals("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", p.publicKey)
        assertEquals("abcd1234", p.shortId)
        assertEquals("REALITY", p.displayBadge)

        val exported = NekoUriParser.toShareUri(p)
        assertNotNull(exported)
        val reparsed = (NekoUriParser.parseAny(exported!!) as NekoUriParser.ImportResult.Profiles).items.single()
        assertEquals(p.server, reparsed.server)
        assertEquals(p.uuid, reparsed.uuid)
        assertEquals(p.publicKey, reparsed.publicKey)
        assertEquals(p.shortId, reparsed.shortId)
    }

    @Test
    fun parsesVmessTrojanShadowsocksHy2TuicAnytlsWireGuard() {
        val vmessJson = """{"v":"2","ps":"VMess NL","add":"nl.example.com","port":"443","id":"11111111-2222-3333-4444-555555555555","aid":"0","scy":"auto","net":"ws","path":"/ws","host":"nl.example.com","tls":"tls","sni":"nl.example.com"}"""
        val vmessB64 = Base64.getEncoder().encodeToString(vmessJson.toByteArray(StandardCharsets.UTF_8))
        val ssUser = Base64.getEncoder().encodeToString("aes-256-gcm:secretpass".toByteArray(StandardCharsets.UTF_8))

        val multiLine = listOf(
            "vmess://$vmessB64",
            "trojan://mypass@tr.example.com:443?security=tls&sni=tr.example.com&type=grpc&serviceName=grpc0#Trojan%20FI",
            "ss://$ssUser@ss.example.com:8388#SS%20JP",
            "hy2://hy2pass@hy.example.com:8443?sni=hy.example.com&obfs=salamander&obfs-password=obfspw&insecure=1#Hysteria2",
            "tuic://11111111-2222-3333-4444-555555555555:tuicpw@tuic.example.com:443?congestion_control=bbr&alpn=h3#TUIC",
            "anytls://anypw@any.example.com:443?sni=any.example.com#AnyTLS",
            "wireguard://privkey123@wg.example.com:51820?address=10.7.0.2/32&publickey=pubkey456&mtu=1408#WG%20Server"
        ).joinToString("\n")

        val b64Sub = Base64.getEncoder().encodeToString(multiLine.toByteArray(StandardCharsets.UTF_8))
        val res = NekoUriParser.parseAny(b64Sub)
        assertTrue(res is NekoUriParser.ImportResult.Profiles)
        val items = (res as NekoUriParser.ImportResult.Profiles).items
        assertEquals(7, items.size)
        assertEquals(
            listOf(
                ProfileType.VMESS,
                ProfileType.TROJAN,
                ProfileType.SHADOWSOCKS,
                ProfileType.HYSTERIA2,
                ProfileType.TUIC,
                ProfileType.ANYTLS,
                ProfileType.WIREGUARD
            ),
            items.map { it.type }
        )
        assertEquals("salamander", items[3].obfs)
        assertEquals("obfspw", items[3].obfsPassword)
        assertEquals("10.7.0.2/32", items[6].wgAddress)
        assertEquals("pubkey456", items[6].wgPeerPublicKey)
    }

    @Test
    fun parsesWireGuardConfFile() {
        val conf = """
            [Interface]
            PrivateKey = cHJpdmF0ZWtleQ==
            Address = 10.66.66.2/32
            MTU = 1380

            [Peer]
            PublicKey = cHVibGlja2V5
            PresharedKey = cHNr
            Endpoint = wg.example.org:51820
            AllowedIPs = 0.0.0.0/0
        """.trimIndent()
        val res = NekoUriParser.parseAny(conf)
        assertTrue(res is NekoUriParser.ImportResult.Profiles)
        val p = (res as NekoUriParser.ImportResult.Profiles).items.single()
        assertEquals(ProfileType.WIREGUARD, p.type)
        assertEquals("wg.example.org", p.server)
        assertEquals(51820, p.port)
        assertEquals(1380, p.wgMtu)
        assertEquals("cHJpdmF0ZWtleQ==", p.wgPrivateKey)
        assertEquals("cHVibGlja2V5", p.wgPeerPublicKey)
        assertEquals("cHNr", p.wgPresharedKey)
    }

    @Test
    fun unwrapsMavixAndTelegramBotDeepLinks() {
        val target = "https://sub.mavix.example/api/v1/client/subscribe?token=abc123"
        val subB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(target.toByteArray(StandardCharsets.UTF_8))

        val cases = listOf(
            "sub://$subB64#Mavix",
            "v2raytun://import/$target",
            "happ://add/$target",
            "hiddify://import/$target",
            "nekobox://import?url=https%3A%2F%2Fsub.mavix.example%2Fapi%2Fv1%2Fclient%2Fsubscribe%3Ftoken%3Dabc123",
            "nekoray://import?url=https%3A%2F%2Fsub.mavix.example%2Fapi%2Fv1%2Fclient%2Fsubscribe%3Ftoken%3Dabc123"
        )
        for (link in cases) {
            val res = NekoUriParser.parseAny(link)
            assertTrue("Expected SubscriptionUrl for $link, got $res", res is NekoUriParser.ImportResult.SubscriptionUrl)
            assertEquals(target, (res as NekoUriParser.ImportResult.SubscriptionUrl).url)
        }
    }

    @Test
    fun parsesClashYamlProxiesBlock() {
        val yaml = """
            proxies:
              - name: "Mavix NL"
                type: vless
                server: nl.mavix.example
                port: 443
                uuid: 11111111-2222-3333-4444-555555555555
                tls: true
                servername: www.cloudflare.com
                network: ws
              - name: "Mavix HY2"
                type: hysteria2
                server: fi.mavix.example
                port: 8443
                password: secret
                sni: fi.mavix.example
        """.trimIndent()
        val res = NekoUriParser.parseAny(yaml)
        assertTrue(res is NekoUriParser.ImportResult.Profiles)
        val items = (res as NekoUriParser.ImportResult.Profiles).items
        assertEquals(2, items.size)
        assertEquals(ProfileType.VLESS, items[0].type)
        assertEquals("Mavix NL", items[0].name)
        assertEquals(ProfileType.HYSTERIA2, items[1].type)
        assertEquals("Mavix HY2", items[1].name)
    }

    @Test
    fun parsesSubscriptionUserInfoAndBase64Title() {
        val title = NekoSubscriptionFetcher.parseProfileTitle("base64:" + Base64.getEncoder().encodeToString("Mavix VPN Pro".toByteArray()))
        assertEquals("Mavix VPN Pro", title)

        val info = NekoSubscriptionFetcher.parseSubscriptionHeaders(
            userInfoHeader = "upload=1073741824; download=2147483648; total=10737418240; expire=1800000000",
            intervalHeader = "12"
        )
        assertNotNull(info)
        assertEquals(3L * 1024L * 1024L * 1024L, info!!.usedBytes)
        assertEquals(10L * 1024L * 1024L * 1024L, info.totalBytes)
        assertEquals(12, info.updateIntervalHours)
    }

    @Test
    fun backupJsonRoundTripPreservesBuiltInProfileAndCustomRules() {
        val imported = ProxyProfile(
            id = "p-1",
            name = "Mavix DE",
            type = ProfileType.VLESS,
            server = "de.example.com",
            port = 443,
            uuid = "11111111-2222-3333-4444-555555555555",
            security = "reality",
            shieldWithAntiDpi = true
        )
        val snap = NekoRepository.StoreSnapshot(
            groups = listOf(ProfileGroup(id = ProfileGroup.GROUP_ID_DEFAULT, name = "Imported")),
            profiles = listOf(imported),
            activeProfileId = "p-1",
            customRules = listOf(CustomRouteRule(matchType = RouteMatchType.DOMAIN_SUFFIX, value = "instagram.com", action = RouteAction.PROXY)),
            coreSettings = NekoCoreSettings(blockAds = true, tlsFragment = true, muxEnabled = true, allowLan = true)
        )
        val json = NekoRepository.toJson(snap)
        val restored = NekoRepository.fromJson(json)
        assertNotNull(restored)
        assertTrue(restored!!.profiles.any { it.id == ProxyProfile.PROFILE_ID_BUILTIN_ANTIDPI })
        assertTrue(restored.profiles.any { it.id == "p-1" && it.shieldWithAntiDpi })
        assertEquals(1, restored.customRules.size)
        assertTrue(restored.coreSettings.blockAds)
        assertTrue(restored.coreSettings.tlsFragment)
        assertTrue(restored.coreSettings.allowLan)
    }
}
