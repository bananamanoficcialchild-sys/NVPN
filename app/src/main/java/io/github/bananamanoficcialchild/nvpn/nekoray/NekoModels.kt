package io.github.bananamanoficcialchild.nvpn.nekoray

import java.util.UUID

/**
 * Complete NekoRay / NekoBox profile, group, subscription, chain, and routing data models
 * unified with NVPN's built-in zero-server Anti-DPI engine.
 */
enum class ProfileType(val badge: String, val key: String) {
    BUILTIN_ANTIDPI("ANTI-DPI", "builtin_antidpi"),
    VLESS("VLESS", "vless"),
    VMESS("VMESS", "vmess"),
    TROJAN("TROJAN", "trojan"),
    SHADOWSOCKS("SS", "shadowsocks"),
    HYSTERIA2("HY2", "hysteria2"),
    HYSTERIA("HY1", "hysteria"),
    TUIC("TUIC", "tuic"),
    WIREGUARD("WG", "wireguard"),
    ANYTLS("ANYTLS", "anytls"),
    SOCKS("SOCKS", "socks"),
    HTTP("HTTP", "http"),
    SSH("SSH", "ssh"),
    CHAIN("CHAIN", "chain"),
    URLTEST_GROUP("AUTO-FAST", "urltest_group"),
    CUSTOM_OUTBOUND("JSON", "custom_outbound"),
    CUSTOM_CONFIG("CONFIG", "custom_config");

    companion object {
        fun fromKey(key: String?): ProfileType =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: VLESS
    }
}

enum class RoutingPreset(val key: String) {
    BYPASS_RU_AND_LAN("bypass_ru_lan"),
    GLOBAL_PROXY("global"),
    DIRECT_ALL("direct");

    companion object {
        fun fromKey(key: String?): RoutingPreset =
            entries.firstOrNull { it.key == key } ?: BYPASS_RU_AND_LAN
    }
}

enum class RouteMatchType(val key: String) {
    DOMAIN_SUFFIX("domain_suffix"),
    DOMAIN("domain"),
    DOMAIN_KEYWORD("domain_keyword"),
    IP_CIDR("ip_cidr");

    companion object {
        fun fromKey(key: String?): RouteMatchType =
            entries.firstOrNull { it.key == key } ?: DOMAIN_SUFFIX
    }
}

enum class RouteAction(val key: String) {
    PROXY("proxy"),
    DIRECT("direct"),
    BLOCK("block");

    companion object {
        fun fromKey(key: String?): RouteAction =
            entries.firstOrNull { it.key == key } ?: PROXY
    }
}

data class CustomRouteRule(
    val id: String = UUID.randomUUID().toString(),
    val matchType: RouteMatchType,
    val value: String,
    val action: RouteAction,
    val enabled: Boolean = true
)

data class SubscriptionInfo(
    val uploadBytes: Long = 0L,
    val downloadBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val expireEpochSec: Long = 0L,
    val webPageUrl: String = "",
    val supportUrl: String = "",
    val updateIntervalHours: Int = 24
) {
    val usedBytes: Long get() = (uploadBytes + downloadBytes).coerceAtLeast(0L)
    val usedFraction: Float
        get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class ProfileGroup(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val subscriptionUrl: String = "",
    val userAgent: String = DEFAULT_SUB_UA,
    val autoUpdate: Boolean = true,
    val lastUpdatedMs: Long = 0L,
    val subscriptionInfo: SubscriptionInfo? = null,
    val isBuiltIn: Boolean = false
) {
    val isSubscription: Boolean get() = subscriptionUrl.isNotBlank()

    companion object {
        const val GROUP_ID_BUILTIN = "nvpn_builtin"
        const val GROUP_ID_DEFAULT = "default"
        const val DEFAULT_SUB_UA = "NekoBox/Android/1.4.2 (Prefer ClashMeta Format)"
    }
}

data class ProxyProfile(
    val id: String = UUID.randomUUID().toString(),
    val groupId: String = ProfileGroup.GROUP_ID_DEFAULT,
    val name: String,
    val type: ProfileType,
    val server: String = "",
    val port: Int = 443,
    val uuid: String = "",
    val password: String = "",
    val method: String = "",
    val alterId: Int = 0,
    val flow: String = "",
    val security: String = "", // "", "tls", "reality"
    val sni: String = "",
    val alpn: List<String> = emptyList(),
    val fingerprint: String = "chrome",
    val publicKey: String = "",
    val shortId: String = "",
    val spiderX: String = "",
    val transport: String = "tcp", // tcp, ws, grpc, httpupgrade, http, quic
    val path: String = "",
    val host: String = "",
    val serviceName: String = "",
    val headerType: String = "",
    val insecure: Boolean = false,
    val obfs: String = "",
    val obfsPassword: String = "",
    val upMbps: Int = 0,
    val downMbps: Int = 0,
    val congestionControl: String = "bbr",
    val udpRelayMode: String = "native",
    val wgPrivateKey: String = "",
    val wgPeerPublicKey: String = "",
    val wgPresharedKey: String = "",
    val wgAddress: String = "10.0.0.2/32",
    val wgMtu: Int = 1408,
    val wgReserved: List<Int> = emptyList(),
    val sshUser: String = "",
    val sshPrivateKey: String = "",
    val username: String = "",
    val rawJson: String = "",
    val chainIds: List<String> = emptyList(),
    /** When true, dials this remote server through NVPN's local libciadpi.so DPI bypass! */
    val shieldWithAntiDpi: Boolean = false,
    val shareUri: String = "",
    val lastPingMs: Int = -1, // -1 = untested, -2 = timeout/failed, >=0 = ms
    val lastTestedAtMs: Long = 0L
) {
    val displayBadge: String
        get() = when {
            type == ProfileType.VLESS && security.equals("reality", ignoreCase = true) -> "REALITY"
            else -> type.badge
        }

    val endpointLabel: String
        get() = when (type) {
            ProfileType.BUILTIN_ANTIDPI -> "127.0.0.1 · Zero-Server DPI Bypass"
            ProfileType.CHAIN -> "${chainIds.size} hops"
            ProfileType.URLTEST_GROUP -> "Auto-fastest across ${chainIds.size} servers"
            ProfileType.CUSTOM_CONFIG -> "Full sing-box JSON"
            ProfileType.CUSTOM_OUTBOUND -> "Custom Outbound JSON"
            else -> if (server.isNotBlank()) "$server:$port" else type.badge
        }

    companion object {
        const val PROFILE_ID_BUILTIN_ANTIDPI = "nvpn_builtin_antidpi"

        fun builtInAntiDpiProfile(): ProxyProfile = ProxyProfile(
            id = PROFILE_ID_BUILTIN_ANTIDPI,
            groupId = ProfileGroup.GROUP_ID_BUILTIN,
            name = "NVPN Built-in Anti-Block (Zero Server)",
            type = ProfileType.BUILTIN_ANTIDPI,
            server = "127.0.0.1",
            port = 0
        )
    }
}

data class NekoCoreSettings(
    val routingPreset: RoutingPreset = RoutingPreset.BYPASS_RU_AND_LAN,
    val blockAds: Boolean = false,
    val tlsFragment: Boolean = false,
    val muxEnabled: Boolean = false,
    val allowLan: Boolean = false,
    val lanPort: Int = 20808,
    val sniffEnabled: Boolean = true,
    val remoteDns: String = "https://94.140.14.14/dns-query",
    val directDns: String = "https://8.8.8.8/dns-query",
    val urlTestUrl: String = "https://www.gstatic.com/generate_204",
    val shieldAllImportedWithAntiDpi: Boolean = false,
    val turboLowLatency: Boolean = true
)

data class LiveConnectionInfo(
    val id: String,
    val destination: String,
    val network: String,
    val rule: String,
    val outbound: String,
    val uploadBytes: Long,
    val downloadBytes: Long
)
