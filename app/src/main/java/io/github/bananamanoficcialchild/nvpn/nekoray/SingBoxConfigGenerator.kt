package io.github.bananamanoficcialchild.nvpn.nekoray

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/**
 * Generates strict sing-box 1.14+ JSON configurations for every NekoRay/NekoBox profile type:
 * VLESS (TCP/WS/gRPC/HTTPUpgrade/H2/QUIC + TLS/REALITY), VMess, Trojan, Shadowsocks,
 * Hysteria2, Hysteria1, TUIC, WireGuard (as 1.14 `endpoints`), AnyTLS, SOCKS5, HTTP, SSH,
 * Multi-Hop Proxy Chains, Custom Outbound JSON, and Custom Full sing-box Configs.
 *
 * Also supports NVPN's unique Hybrid Anti-DPI Shield (`detour: "nvpn-antidpi"` pointing to
 * local `libciadpi.so` on 127.0.0.1:<ciadpiPort>) so even DPI-throttled/blocked VPN servers
 * punch through Russian cellular DPI.
 */
object SingBoxConfigGenerator {

    val RUSSIAN_DIRECT_SUFFIXES: List<String> = listOf(
        "ru", "su", "xn--p1ai",
        "yandex.com", "yandex.net", "yastatic.net",
        "vk.com", "vk.me", "vkuservideo.net", "userapi.com",
        "ozonusercontent.com", "wbstatic.net", "wbbasket.ru", "avito.st",
        "boosty.to", "habr.com"
    )

    private val AD_BLOCK_SUFFIXES: List<String> = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "ads.youtube.com",
        "an.yandex.ru",
        "mc.yandex.ru",
        "adfox.ru",
        "ads.vk.com",
        "top-fwz1.mail.ru",
        "ad.mail.ru",
        "app-measurement.com",
        "adsrvr.org",
        "taboola.com",
        "outbrain.com",
        "criteo.com",
        "unityads.unity3d.com",
        "applovin.com",
        "vungle.com",
        "ironsrc.com",
        "mopub.com"
    )

    data class BuildOptions(
        val socksPort: Int,
        val dnsPort: Int = 0,
        val clashApiPort: Int = 0,
        val antiDpiSocksPort: Int = 0,
        val allProfiles: List<ProxyProfile> = emptyList(),
        val coreSettings: NekoCoreSettings = NekoCoreSettings(),
        val customRules: List<CustomRouteRule> = emptyList(),
        val logLevel: String = "info",
        val urlTestOnly: Boolean = false
    )

    fun supportsAntiDpiShield(profile: ProxyProfile, allProfiles: List<ProxyProfile> = emptyList()): Boolean {
        return when (profile.type) {
            ProfileType.VLESS,
            ProfileType.VMESS,
            ProfileType.TROJAN,
            ProfileType.SHADOWSOCKS,
            ProfileType.ANYTLS,
            ProfileType.SOCKS,
            ProfileType.HTTP,
            ProfileType.SSH -> {
                !profile.transport.equals("quic", ignoreCase = true)
            }
            ProfileType.CHAIN -> {
                val firstId = profile.chainIds.firstOrNull() ?: return false
                val first = allProfiles.firstOrNull { it.id == firstId } ?: return false
                supportsAntiDpiShield(first, allProfiles)
            }
            else -> false
        }
    }

    fun generate(profile: ProxyProfile, options: BuildOptions): String {
        if (profile.type == ProfileType.CUSTOM_CONFIG && profile.rawJson.isNotBlank()) {
            return patchCustomFullConfig(profile.rawJson, options)
        }

        val root = JSONObject()
        root.put("log", JSONObject().apply {
            put("level", options.logLevel)
            put("timestamp", true)
        })

        // 1. Outbounds & Endpoints (WireGuard uses top-level `endpoints` in sing-box 1.14+)
        val outbounds = JSONArray()
        val endpoints = JSONArray()

        val useAntiDpiDetour = options.antiDpiSocksPort > 0 &&
            (profile.shieldWithAntiDpi || options.coreSettings.shieldAllImportedWithAntiDpi) &&
            supportsAntiDpiShield(profile, options.allProfiles)

        if (useAntiDpiDetour) {
            outbounds.put(JSONObject().apply {
                put("type", "socks")
                put("tag", "nvpn-antidpi")
                put("server", "127.0.0.1")
                put("server_port", options.antiDpiSocksPort)
                put("version", "5")
            })
        }

        val baseDetour = if (useAntiDpiDetour) "nvpn-antidpi" else null

        when (profile.type) {
            ProfileType.CHAIN -> appendChain(profile, options.allProfiles, options.coreSettings, baseDetour, outbounds, endpoints)
            ProfileType.URLTEST_GROUP -> appendUrlTestGroup(profile, options.allProfiles, options.coreSettings, baseDetour, outbounds, endpoints)
            else -> appendSingleProfile(
                profile = profile,
                tag = "proxy",
                detourTag = baseDetour,
                coreSettings = options.coreSettings,
                outbounds = outbounds,
                endpoints = endpoints
            )
        }

        outbounds.put(JSONObject().apply {
            put("type", "direct")
            put("tag", "direct")
        })

        // 2. DNS (sing-box 1.14+ typed server objects)
        root.put("dns", buildDnsConfig(options))

        // 3. Inbounds
        val inbounds = JSONArray()
        inbounds.put(JSONObject().apply {
            put("type", "mixed")
            put("tag", "mixed-in")
            put("listen", "127.0.0.1")
            put("listen_port", options.socksPort)
        })
        if (options.dnsPort > 0) {
            inbounds.put(JSONObject().apply {
                put("type", "direct")
                put("tag", "dns-in")
                put("listen", "127.0.0.1")
                put("listen_port", options.dnsPort)
            })
        }
        if (!options.urlTestOnly && options.coreSettings.allowLan && options.coreSettings.lanPort in 1024..65535) {
            inbounds.put(JSONObject().apply {
                put("type", "mixed")
                put("tag", "lan-in")
                put("listen", "0.0.0.0")
                put("listen_port", options.coreSettings.lanPort)
            })
        }
        root.put("inbounds", inbounds)
        root.put("outbounds", outbounds)
        if (endpoints.length() > 0) {
            root.put("endpoints", endpoints)
        }

        // 4. Route
        root.put("route", buildRouteConfig(options))

        // 5. Experimental Clash API (live connections & traffic inspector)
        if (!options.urlTestOnly && options.clashApiPort > 0) {
            root.put("experimental", JSONObject().apply {
                put("clash_api", JSONObject().apply {
                    put("external_controller", "127.0.0.1:${options.clashApiPort}")
                })
            })
        }

        return root.toString(2)
    }

    private fun patchCustomFullConfig(rawJson: String, options: BuildOptions): String {
        val root = JSONObject(rawJson)
        val inbounds = root.optJSONArray("inbounds") ?: JSONArray()
        val patchedInbounds = JSONArray()
        patchedInbounds.put(JSONObject().apply {
            put("type", "mixed")
            put("tag", "nvpn-mixed-in")
            put("listen", "127.0.0.1")
            put("listen_port", options.socksPort)
        })
        if (options.dnsPort > 0) {
            patchedInbounds.put(JSONObject().apply {
                put("type", "direct")
                put("tag", "nvpn-dns-in")
                put("listen", "127.0.0.1")
                put("listen_port", options.dnsPort)
            })
        }
        // Keep non-TUN inbounds from the custom config so we don't collide with Android VpnService.
        for (i in 0 until inbounds.length()) {
            val ib = inbounds.optJSONObject(i) ?: continue
            if (!ib.optString("type").equals("tun", ignoreCase = true)) {
                patchedInbounds.put(ib)
            }
        }
        root.put("inbounds", patchedInbounds)

        if (options.dnsPort > 0) {
            val route = root.optJSONObject("route") ?: JSONObject().also { root.put("route", it) }
            val rules = route.optJSONArray("rules") ?: JSONArray()
            val newRules = JSONArray()
            newRules.put(JSONObject().apply {
                put("inbound", JSONArray().put("nvpn-dns-in"))
                put("action", "hijack-dns")
            })
            for (i in 0 until rules.length()) {
                newRules.put(rules.get(i))
            }
            route.put("rules", newRules)
        }

        if (!options.urlTestOnly && options.clashApiPort > 0) {
            val exp = root.optJSONObject("experimental") ?: JSONObject().also { root.put("experimental", it) }
            if (!exp.has("clash_api")) {
                exp.put("clash_api", JSONObject().apply {
                    put("external_controller", "127.0.0.1:${options.clashApiPort}")
                })
            }
        }
        return root.toString(2)
    }

    private fun appendChain(
        chainProfile: ProxyProfile,
        allProfiles: List<ProxyProfile>,
        coreSettings: NekoCoreSettings,
        baseDetour: String?,
        outbounds: JSONArray,
        endpoints: JSONArray
    ) {
        val hops = chainProfile.chainIds.mapNotNull { id ->
            allProfiles.firstOrNull {
                it.id == id && it.type != ProfileType.BUILTIN_ANTIDPI && it.type != ProfileType.CHAIN
            }
        }
        if (hops.isEmpty()) {
            throw IllegalArgumentException("Proxy chain '${chainProfile.name}' has no valid hops")
        }
        var prevTag: String? = baseDetour
        hops.forEachIndexed { idx, hop ->
            val tag = if (idx == hops.lastIndex) "proxy" else "hop-$idx"
            appendSingleProfile(
                profile = hop,
                tag = tag,
                detourTag = prevTag,
                coreSettings = coreSettings,
                outbounds = outbounds,
                endpoints = endpoints
            )
            prevTag = tag
        }
    }

    private fun appendUrlTestGroup(
        groupProfile: ProxyProfile,
        allProfiles: List<ProxyProfile>,
        coreSettings: NekoCoreSettings,
        baseDetour: String?,
        outbounds: JSONArray,
        endpoints: JSONArray
    ) {
        val members = groupProfile.chainIds.mapNotNull { id ->
            allProfiles.firstOrNull {
                it.id == id &&
                    it.type != ProfileType.BUILTIN_ANTIDPI &&
                    it.type != ProfileType.CHAIN &&
                    it.type != ProfileType.URLTEST_GROUP &&
                    it.type != ProfileType.CUSTOM_CONFIG
            }
        }
        if (members.isEmpty()) {
            throw IllegalArgumentException("Auto-Fastest group '${groupProfile.name}' has no valid servers")
        }
        val memberTags = JSONArray()
        val tempOutbounds = mutableListOf<JSONObject>()
        members.forEachIndexed { idx, member ->
            val tag = "node-$idx"
            memberTags.put(tag)
            val det = if (baseDetour != null && supportsAntiDpiShield(member, allProfiles)) baseDetour else null
            val bucket = JSONArray()
            appendSingleProfile(
                profile = member,
                tag = tag,
                detourTag = det,
                coreSettings = coreSettings,
                outbounds = bucket,
                endpoints = endpoints
            )
            for (i in 0 until bucket.length()) {
                tempOutbounds.add(bucket.getJSONObject(i))
            }
        }
        outbounds.put(JSONObject().apply {
            put("type", "urltest")
            put("tag", "proxy")
            put("outbounds", memberTags)
            put("url", coreSettings.urlTestUrl.ifBlank { "https://www.gstatic.com/generate_204" })
            put("interval", "3m")
            put("tolerance", 40)
            put("interrupt_exist_connections", false)
        })
        for (ob in tempOutbounds) {
            outbounds.put(ob)
        }
    }

    private fun appendSingleProfile(
        profile: ProxyProfile,
        tag: String,
        detourTag: String?,
        coreSettings: NekoCoreSettings,
        outbounds: JSONArray,
        endpoints: JSONArray
    ) {
        if (profile.type == ProfileType.WIREGUARD) {
            endpoints.put(buildWireGuardEndpoint(profile, tag, detourTag))
            return
        }
        if (profile.type == ProfileType.CUSTOM_OUTBOUND) {
            val obj = JSONObject(profile.rawJson.ifBlank { "{}" })
            obj.put("tag", tag)
            if (detourTag != null && !obj.has("detour")) {
                obj.put("detour", detourTag)
            }
            if (obj.optString("type").equals("wireguard", ignoreCase = true) && obj.has("peers")) {
                endpoints.put(obj)
            } else {
                outbounds.put(obj)
            }
            return
        }

        val ob = when (profile.type) {
            ProfileType.VLESS -> buildVlessOutbound(profile, coreSettings)
            ProfileType.VMESS -> buildVmessOutbound(profile, coreSettings)
            ProfileType.TROJAN -> buildTrojanOutbound(profile, coreSettings)
            ProfileType.SHADOWSOCKS -> buildShadowsocksOutbound(profile, coreSettings)
            ProfileType.HYSTERIA2 -> buildHysteria2Outbound(profile)
            ProfileType.HYSTERIA -> buildHysteria1Outbound(profile)
            ProfileType.TUIC -> buildTuicOutbound(profile)
            ProfileType.ANYTLS -> buildAnyTlsOutbound(profile, coreSettings)
            ProfileType.SOCKS -> buildSocksOutbound(profile)
            ProfileType.HTTP -> buildHttpOutbound(profile, coreSettings)
            ProfileType.SSH -> buildSshOutbound(profile)
            else -> throw IllegalArgumentException("Unsupported sing-box profile type: ${profile.type}")
        }
        ob.put("tag", tag)
        if (detourTag != null) {
            ob.put("detour", detourTag)
        }
        if (coreSettings.turboLowLatency && isTcpDialerType(profile.type)) {
            if (profile.type != ProfileType.ANYTLS) {
                ob.put("tcp_fast_open", true)
            }
            ob.put("connect_timeout", "4s")
        }
        outbounds.put(ob)
    }

    private fun isTcpDialerType(type: ProfileType): Boolean = when (type) {
        ProfileType.VLESS,
        ProfileType.VMESS,
        ProfileType.TROJAN,
        ProfileType.SHADOWSOCKS,
        ProfileType.ANYTLS,
        ProfileType.SOCKS,
        ProfileType.HTTP,
        ProfileType.SSH -> true
        else -> false
    }

    private fun buildVlessOutbound(p: ProxyProfile, cs: NekoCoreSettings): JSONObject {
        val ob = JSONObject().apply {
            put("type", "vless")
            put("server", p.server)
            put("server_port", p.port)
            put("uuid", p.uuid)
            if (p.flow.isNotBlank()) {
                put("flow", p.flow)
            }
        }
        val sec = p.security.lowercase()
        if (sec == "tls" || sec == "reality") {
            ob.put("tls", buildTlsObject(p, isReality = sec == "reality", cs = cs, allowFragment = true))
        }
        buildTransportObject(p)?.let { ob.put("transport", it) }
        // sing-box forbids multiplex with xtls-rprx-vision flow
        if (cs.muxEnabled && p.flow.isBlank()) {
            ob.put("multiplex", buildMuxObject())
        }
        return ob
    }

    private fun buildVmessOutbound(p: ProxyProfile, cs: NekoCoreSettings): JSONObject {
        val ob = JSONObject().apply {
            put("type", "vmess")
            put("server", p.server)
            put("server_port", p.port)
            put("uuid", p.uuid)
            put("security", p.method.ifBlank { "auto" })
            put("alter_id", p.alterId)
        }
        if (p.security.equals("tls", ignoreCase = true)) {
            ob.put("tls", buildTlsObject(p, isReality = false, cs = cs, allowFragment = true))
        }
        buildTransportObject(p)?.let { ob.put("transport", it) }
        if (cs.muxEnabled) {
            ob.put("multiplex", buildMuxObject())
        }
        return ob
    }

    private fun buildTrojanOutbound(p: ProxyProfile, cs: NekoCoreSettings): JSONObject {
        val ob = JSONObject().apply {
            put("type", "trojan")
            put("server", p.server)
            put("server_port", p.port)
            put("password", p.password)
        }
        val sec = p.security.lowercase()
        if (sec != "none") {
            ob.put("tls", buildTlsObject(p, isReality = sec == "reality", cs = cs, allowFragment = true))
        }
        buildTransportObject(p)?.let { ob.put("transport", it) }
        if (cs.muxEnabled) {
            ob.put("multiplex", buildMuxObject())
        }
        return ob
    }

    private fun buildShadowsocksOutbound(p: ProxyProfile, cs: NekoCoreSettings): JSONObject {
        val ob = JSONObject().apply {
            put("type", "shadowsocks")
            put("server", p.server)
            put("server_port", p.port)
            put("method", p.method.ifBlank { "aes-256-gcm" })
            put("password", p.password)
        }
        if (cs.muxEnabled) {
            ob.put("multiplex", buildMuxObject())
        }
        return ob
    }

    private fun buildHysteria2Outbound(p: ProxyProfile): JSONObject {
        val ob = JSONObject().apply {
            put("type", "hysteria2")
            put("server", p.server)
            put("server_port", p.port)
            put("password", p.password)
            if (p.upMbps > 0) put("up_mbps", p.upMbps)
            if (p.downMbps > 0) put("down_mbps", p.downMbps)
            if (p.obfs.isNotBlank() && p.obfsPassword.isNotBlank()) {
                put("obfs", JSONObject().apply {
                    put("type", p.obfs)
                    put("password", p.obfsPassword)
                })
            }
            put("tls", JSONObject().apply {
                put("enabled", true)
                put("server_name", p.sni.ifBlank { p.server })
                if (p.insecure) put("insecure", true)
                if (p.alpn.isNotEmpty()) put("alpn", JSONArray(p.alpn))
            })
        }
        return ob
    }

    private fun buildHysteria1Outbound(p: ProxyProfile): JSONObject {
        return JSONObject().apply {
            put("type", "hysteria")
            put("server", p.server)
            put("server_port", p.port)
            put("up_mbps", if (p.upMbps > 0) p.upMbps else 50)
            put("down_mbps", if (p.downMbps > 0) p.downMbps else 100)
            if (p.password.isNotBlank()) put("auth_str", p.password)
            if (p.obfs.isNotBlank()) put("obfs", p.obfs)
            put("tls", JSONObject().apply {
                put("enabled", true)
                put("server_name", p.sni.ifBlank { p.server })
                if (p.insecure) put("insecure", true)
                if (p.alpn.isNotEmpty()) put("alpn", JSONArray(p.alpn))
            })
        }
    }

    private fun buildTuicOutbound(p: ProxyProfile): JSONObject {
        return JSONObject().apply {
            put("type", "tuic")
            put("server", p.server)
            put("server_port", p.port)
            put("uuid", p.uuid)
            put("password", p.password)
            put("congestion_control", p.congestionControl.ifBlank { "bbr" })
            put("udp_relay_mode", p.udpRelayMode.ifBlank { "native" })
            put("tls", JSONObject().apply {
                put("enabled", true)
                put("server_name", p.sni.ifBlank { p.server })
                if (p.insecure) put("insecure", true)
                put("alpn", JSONArray(p.alpn.ifEmpty { listOf("h3") }))
            })
        }
    }

    private fun buildAnyTlsOutbound(p: ProxyProfile, cs: NekoCoreSettings): JSONObject {
        return JSONObject().apply {
            put("type", "anytls")
            put("server", p.server)
            put("server_port", p.port)
            put("password", p.password)
            put("tls", buildTlsObject(p, isReality = false, cs = cs, allowFragment = true))
        }
    }

    private fun buildSocksOutbound(p: ProxyProfile): JSONObject {
        return JSONObject().apply {
            put("type", "socks")
            put("server", p.server)
            put("server_port", p.port)
            put("version", "5")
            if (p.username.isNotBlank()) put("username", p.username)
            if (p.password.isNotBlank()) put("password", p.password)
        }
    }

    private fun buildHttpOutbound(p: ProxyProfile, cs: NekoCoreSettings): JSONObject {
        return JSONObject().apply {
            put("type", "http")
            put("server", p.server)
            put("server_port", p.port)
            if (p.username.isNotBlank()) put("username", p.username)
            if (p.password.isNotBlank()) put("password", p.password)
            if (p.security.equals("tls", ignoreCase = true)) {
                put("tls", buildTlsObject(p, isReality = false, cs = cs, allowFragment = true))
            }
        }
    }

    private fun buildSshOutbound(p: ProxyProfile): JSONObject {
        return JSONObject().apply {
            put("type", "ssh")
            put("server", p.server)
            put("server_port", p.port)
            put("user", p.sshUser.ifBlank { p.username.ifBlank { "root" } })
            if (p.password.isNotBlank()) put("password", p.password)
            if (p.sshPrivateKey.isNotBlank()) put("private_key", p.sshPrivateKey)
        }
    }

    private fun buildWireGuardEndpoint(p: ProxyProfile, tag: String, detourTag: String?): JSONObject {
        val addrs = p.wgAddress.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { if (it.contains("/")) it else if (it.contains(":")) "$it/128" else "$it/32" }
            .ifEmpty { listOf("10.0.0.2/32") }

        val peer = JSONObject().apply {
            put("address", p.server)
            put("port", p.port)
            put("public_key", p.wgPeerPublicKey)
            if (p.wgPresharedKey.isNotBlank()) {
                put("pre_shared_key", p.wgPresharedKey)
            }
            if (p.wgReserved.size == 3) {
                put("reserved", JSONArray(p.wgReserved))
            }
            put("allowed_ips", JSONArray().put("0.0.0.0/0").put("::/0"))
        }
        return JSONObject().apply {
            put("type", "wireguard")
            put("tag", tag)
            put("address", JSONArray(addrs))
            put("private_key", p.wgPrivateKey)
            if (p.wgMtu in 576..65535) {
                put("mtu", p.wgMtu)
            }
            put("peers", JSONArray().put(peer))
            if (detourTag != null) {
                put("detour", detourTag)
            }
        }
    }

    private fun buildTlsObject(
        p: ProxyProfile,
        isReality: Boolean,
        cs: NekoCoreSettings,
        allowFragment: Boolean
    ): JSONObject {
        return JSONObject().apply {
            put("enabled", true)
            put("server_name", p.sni.ifBlank { p.host.ifBlank { p.server } })
            if (p.insecure && !isReality) {
                put("insecure", true)
            }
            if (p.alpn.isNotEmpty() && !isReality) {
                put("alpn", JSONArray(p.alpn))
            }
            val fp = p.fingerprint.ifBlank { if (isReality) "chrome" else "" }
            if (fp.isNotBlank()) {
                put("utls", JSONObject().apply {
                    put("enabled", true)
                    put("fingerprint", fp)
                })
            }
            if (isReality) {
                put("reality", JSONObject().apply {
                    put("enabled", true)
                    put("public_key", p.publicKey)
                    put("short_id", p.shortId)
                })
            }
            if (allowFragment && cs.tlsFragment && !p.transport.equals("quic", ignoreCase = true)) {
                put("fragment", true)
                put("fragment_fallback_delay", "500ms")
            }
        }
    }

    private fun buildTransportObject(p: ProxyProfile): JSONObject? {
        return when (p.transport.lowercase()) {
            "ws" -> JSONObject().apply {
                put("type", "ws")
                if (p.path.isNotBlank()) put("path", p.path)
                if (p.host.isNotBlank()) {
                    put("headers", JSONObject().apply { put("Host", p.host) })
                }
            }
            "grpc" -> JSONObject().apply {
                put("type", "grpc")
                if (p.serviceName.isNotBlank()) {
                    put("service_name", p.serviceName)
                } else if (p.path.isNotBlank()) {
                    put("service_name", p.path.trimStart('/'))
                }
            }
            "httpupgrade" -> JSONObject().apply {
                put("type", "httpupgrade")
                if (p.path.isNotBlank()) put("path", p.path)
                if (p.host.isNotBlank()) put("host", p.host)
            }
            "http", "h2" -> JSONObject().apply {
                put("type", "http")
                if (p.path.isNotBlank()) put("path", p.path)
                if (p.host.isNotBlank()) {
                    put("host", JSONArray().put(p.host))
                }
            }
            "quic" -> JSONObject().apply {
                put("type", "quic")
            }
            else -> null
        }
    }

    private fun buildMuxObject(): JSONObject = JSONObject().apply {
        put("enabled", true)
        put("protocol", "h2mux")
        put("max_connections", 4)
        put("padding", true)
    }

    private fun buildDnsConfig(options: BuildOptions): JSONObject {
        val servers = JSONArray()
        servers.put(
            parseDnsServer(
                url = options.coreSettings.remoteDns.ifBlank { "https://94.140.14.14/dns-query" },
                tag = "remote_dns",
                detour = if (options.coreSettings.routingPreset == RoutingPreset.DIRECT_ALL) null else "proxy"
            )
        )
        servers.put(
            parseDnsServer(
                url = options.coreSettings.directDns.ifBlank { "https://8.8.8.8/dns-query" },
                tag = "direct_dns",
                detour = null
            )
        )

        val dnsRules = JSONArray()
        if (!options.urlTestOnly && options.coreSettings.routingPreset == RoutingPreset.BYPASS_RU_AND_LAN) {
            dnsRules.put(JSONObject().apply {
                put("domain_suffix", JSONArray(RUSSIAN_DIRECT_SUFFIXES))
                put("server", "direct_dns")
            })
        }
        if (!options.urlTestOnly) {
            val directSuffixes = options.customRules
                .filter { it.enabled && it.action == RouteAction.DIRECT && it.matchType == RouteMatchType.DOMAIN_SUFFIX }
                .map { it.value.trim().trimStart('.') }
                .filter { it.isNotEmpty() }
            if (directSuffixes.isNotEmpty()) {
                dnsRules.put(JSONObject().apply {
                    put("domain_suffix", JSONArray(directSuffixes))
                    put("server", "direct_dns")
                })
            }
        }

        return JSONObject().apply {
            put("servers", servers)
            if (dnsRules.length() > 0) {
                put("rules", dnsRules)
            }
            put("final", if (options.coreSettings.routingPreset == RoutingPreset.DIRECT_ALL) "direct_dns" else "remote_dns")
            put("strategy", "ipv4_only")
        }
    }

    private fun parseDnsServer(url: String, tag: String, detour: String?): JSONObject {
        val trimmed = url.trim()
        val obj = JSONObject().put("tag", tag)
        when {
            trimmed.startsWith("https://", ignoreCase = true) -> {
                val u = runCatching { URI(trimmed) }.getOrNull()
                obj.put("type", "https")
                obj.put("server", u?.host ?: "94.140.14.14")
                obj.put("server_port", if (u != null && u.port > 0) u.port else 443)
                obj.put("path", u?.rawPath?.takeIf { it.isNotEmpty() } ?: "/dns-query")
            }
            trimmed.startsWith("tls://", ignoreCase = true) -> {
                val u = runCatching { URI(trimmed) }.getOrNull()
                obj.put("type", "tls")
                obj.put("server", u?.host ?: "94.140.14.14")
                obj.put("server_port", if (u != null && u.port > 0) u.port else 853)
            }
            trimmed.startsWith("tcp://", ignoreCase = true) -> {
                val u = runCatching { URI(trimmed) }.getOrNull()
                obj.put("type", "tcp")
                obj.put("server", u?.host ?: "8.8.8.8")
                obj.put("server_port", if (u != null && u.port > 0) u.port else 53)
            }
            else -> {
                val hostPort = trimmed.removePrefix("udp://").split(":")
                obj.put("type", "udp")
                obj.put("server", hostPort.firstOrNull().orEmpty().ifBlank { "8.8.8.8" })
                obj.put("server_port", hostPort.getOrNull(1)?.toIntOrNull() ?: 53)
            }
        }
        if (detour != null) {
            obj.put("detour", detour)
        }
        return obj
    }

    private fun buildRouteConfig(options: BuildOptions): JSONObject {
        val rules = JSONArray()
        if (options.dnsPort > 0) {
            rules.put(JSONObject().apply {
                put("inbound", JSONArray().put("dns-in"))
                put("action", "hijack-dns")
            })
        }
        if (options.coreSettings.sniffEnabled) {
            rules.put(JSONObject().apply {
                put("action", "sniff")
            })
        }
        rules.put(JSONObject().apply {
            put("protocol", "dns")
            put("action", "hijack-dns")
        })

        if (!options.urlTestOnly) {
            // Private/LAN IPs always direct to avoid loops.
            rules.put(JSONObject().apply {
                put("ip_is_private", true)
                put("outbound", "direct")
            })

            // User custom rules (evaluated in priority order before presets).
            for (r in options.customRules.filter { it.enabled && it.value.isNotBlank() }) {
                val cleaned = r.value.trim().let {
                    if (r.matchType == RouteMatchType.DOMAIN_SUFFIX) it.trimStart('.') else it
                }
                if (cleaned.isEmpty()) continue
                val ruleObj = JSONObject().apply {
                    put(r.matchType.key, JSONArray().put(cleaned))
                    when (r.action) {
                        RouteAction.PROXY -> put("outbound", "proxy")
                        RouteAction.DIRECT -> put("outbound", "direct")
                        RouteAction.BLOCK -> put("action", "reject")
                    }
                }
                rules.put(ruleObj)
            }

            if (options.coreSettings.blockAds) {
                rules.put(JSONObject().apply {
                    put("domain_suffix", JSONArray(AD_BLOCK_SUFFIXES))
                    put("action", "reject")
                })
            }

            if (options.coreSettings.routingPreset == RoutingPreset.BYPASS_RU_AND_LAN) {
                rules.put(JSONObject().apply {
                    put("domain_suffix", JSONArray(RUSSIAN_DIRECT_SUFFIXES))
                    put("outbound", "direct")
                })
            }
        }

        return JSONObject().apply {
            put("rules", rules)
            put("final", if (!options.urlTestOnly && options.coreSettings.routingPreset == RoutingPreset.DIRECT_ALL) "direct" else "proxy")
            put("default_domain_resolver", "direct_dns")
        }
    }
}
