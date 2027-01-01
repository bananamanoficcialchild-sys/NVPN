package io.github.bananamanoficcialchild.nvpn.nekoray

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64

/**
 * Universal NekoRay / NekoBox / v2rayNG / Mavix VPN / Clash / WireGuard / sing-box importer
 * and share-URI generator.
 *
 * Parses:
 * - Share URIs: vless://, vmess://, trojan://, ss://, hy2://, hysteria2://, hysteria://,
 *   tuic://, wireguard://, wg://, anytls://, socks://, socks5://, http://, https://, ssh://
 * - Deep links: nekoray://, nekobox://, v2rayng://, v2rayn://, v2raytun://, hiddify://,
 *   happ://, clash://, sn://, sub://, nvpn://
 * - Base64 subscription payloads (standard & URL-safe, padded or unpadded)
 * - Clash / Mihomo YAML `proxies:` blocks
 * - WireGuard `[Interface]` / `[Peer]` `.conf` files
 * - Full sing-box JSON configs, JSON outbound arrays, and V2Ray JSON outbounds
 */
object NekoUriParser {

    sealed class ImportResult {
        data class Profiles(val items: List<ProxyProfile>) : ImportResult()
        data class SubscriptionUrl(val url: String, val suggestedName: String? = null) : ImportResult()
        data class Error(val message: String) : ImportResult()
    }

    private const val INCY_CRYPT1_PREFIX = "incy://crypt1/"
    // Public K1 key from MIT-licensed @incy/link-encoder (SHA-256 fp: b6bf708471cc90043232967660aade86a50b4e57929db2e53c5fa34db624c08c)
    private const val INCY_CRYPT1_KEY_B64 = "9tQOoMioiZ18aC0Jug1BZd/is91F5rs+JcsjPPAMJGI="

    data class IncyDecoded(val url: String, val name: String? = null)

    /**
     * Decrypts an `incy://crypt1/<payload>` deep link using the official MIT-licensed
     * `@incy/link-encoder` AES-256-GCM wire format:
     *   `base64url(iv[12] || ciphertext || tag[16])` -> `{"n":"...","url":"https://...","v":1}`.
     */
    fun decryptIncyCrypt1(rawInput: String): IncyDecoded? {
        val trimmed = rawInput.trim()
        if (!trimmed.startsWith(INCY_CRYPT1_PREFIX, ignoreCase = true)) return null
        val payload = trimmed.substring(INCY_CRYPT1_PREFIX.length).substringBefore('#').trimEnd('/').trim()
        if (payload.isEmpty()) return null
        return try {
            val padded = payload + "=".repeat((4 - payload.length % 4) % 4)
            val wire = Base64.getUrlDecoder().decode(padded)
            if (wire.size < 12 + 16 + 1) return null
            val iv = wire.copyOfRange(0, 12)
            val ctAndTag = wire.copyOfRange(12, wire.size)
            val keyBytes = Base64.getDecoder().decode(INCY_CRYPT1_KEY_B64)
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                javax.crypto.Cipher.DECRYPT_MODE,
                javax.crypto.spec.SecretKeySpec(keyBytes, "AES"),
                javax.crypto.spec.GCMParameterSpec(128, iv)
            )
            val plaintext = String(cipher.doFinal(ctAndTag), StandardCharsets.UTF_8)
            val obj = JSONObject(plaintext)
            val url = obj.optString("url", "").trim()
            if (url.isEmpty()) return null
            val name = obj.optString("n", "").trim().takeIf { it.isNotEmpty() }
            IncyDecoded(url = url, name = name)
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Unwraps deep-link schemes used by INCY (`incy://crypt1/`, `incy://import/`, `incy://add/`),
     * Mavix VPN, Telegram bots, NekoRay, NekoBox, v2rayNG, v2rayTun, Hiddify, Happ, and Clash
     * into either a subscription URL or raw profile input.
     */
    fun unwrapDeepLink(rawInput: String): String {
        val trimmed = rawInput.trim()
        val lower = trimmed.lowercase()

        // INCY encrypted deep link: incy://crypt1/<base64url>
        if (lower.startsWith(INCY_CRYPT1_PREFIX)) {
            decryptIncyCrypt1(trimmed)?.let { return it.url }
        }

        // INCY plain wrappers: incy://import/<url> or incy://add/<uri_or_url>
        if (lower.startsWith("incy://import/")) {
            return trimmed.substring("incy://import/".length).trim()
        }
        if (lower.startsWith("incy://add/")) {
            return trimmed.substring("incy://add/".length).trim()
        }

        // Direct sub:// base64-encoded subscription URL
        if (lower.startsWith("sub://")) {
            val body = trimmed.substring(6).substringBefore('#').trim()
            val decoded = decodeBase64Flexible(body)
            if (decoded != null && (decoded.startsWith("http://") || decoded.startsWith("https://"))) {
                return decoded.trim()
            }
        }

        // Deep-link wrapper schemes: nekoray://, nekobox://, v2raytun://, v2rayng://, hiddify://, happ://, clash://, sn://, nvpn://, incy://
        val wrapperSchemes = listOf(
            "nekoray://", "nekobox://", "v2raytun://", "v2rayng://", "v2rayn://",
            "hiddify://", "happ://", "clash://", "sn://", "nvpn://", "incy://"
        )
        if (wrapperSchemes.any { lower.startsWith(it) }) {
            // Check ?url=... or ?import=... query parameter
            val qIdx = trimmed.indexOf('?')
            if (qIdx >= 0) {
                val params = parseQueryParams(trimmed.substring(qIdx + 1).substringBefore('#'))
                val embeddedUrl = params["url"] ?: params["import"] ?: params["config"] ?: params["sub"]
                if (!embeddedUrl.isNullOrBlank()) {
                    return embeddedUrl.trim()
                }
            }
            // Handle happ://add/https://... or v2raytun://import/https://... or nekobox://import/https://...
            val httpIdx = trimmed.indexOf("https://")
            if (httpIdx > 0) return trimmed.substring(httpIdx).trim()
            val plainHttpIdx = trimmed.indexOf("http://")
            if (plainHttpIdx > 0) return trimmed.substring(plainHttpIdx).trim()
        }
        return trimmed
    }

    /** Universal entry point for clipboard, file, QR code, or deep-link import. */
    fun parseAny(rawInput: String, groupId: String = ProfileGroup.GROUP_ID_DEFAULT): ImportResult {
        val rawTrimmed = rawInput.trim()
        val incyDecoded = if (rawTrimmed.startsWith(INCY_CRYPT1_PREFIX, ignoreCase = true)) {
            decryptIncyCrypt1(rawTrimmed)
                ?: return ImportResult.Error("Invalid or corrupted incy://crypt1 link")
        } else {
            null
        }
        val unwrapped = (incyDecoded?.url ?: unwrapDeepLink(rawTrimmed)).trim()
        if (unwrapped.isEmpty()) return ImportResult.Error("Empty input")

        // 1. Standalone HTTP(S) subscription URL (single line, not a proxy link with user@host)
        if (!unwrapped.contains('\n') &&
            (unwrapped.startsWith("https://", ignoreCase = true) || unwrapped.startsWith("http://", ignoreCase = true)) &&
            !unwrapped.substringAfter("://").substringBefore('/').contains('@')
        ) {
            val hostName = incyDecoded?.name ?: try {
                URI(unwrapped).host?.removePrefix("www.")?.removePrefix("sub.")
            } catch (_: Exception) {
                null
            }
            return ImportResult.SubscriptionUrl(unwrapped, suggestedName = hostName)
        }

        // 2. WireGuard .conf format
        if (unwrapped.contains("[Interface]", ignoreCase = true) && unwrapped.contains("[Peer]", ignoreCase = true)) {
            val wg = parseWireGuardConf(unwrapped, groupId)
            return if (wg != null) ImportResult.Profiles(listOf(wg)) else ImportResult.Error("Invalid WireGuard config")
        }

        // 3. JSON format (full sing-box config, single outbound, or JSON array of outbounds)
        if (unwrapped.startsWith("{") || unwrapped.startsWith("[")) {
            val jsonProfiles = parseJsonConfig(unwrapped, groupId)
            if (jsonProfiles.isNotEmpty()) return ImportResult.Profiles(jsonProfiles)
        }

        // 4. Clash / Mihomo YAML format
        if (unwrapped.contains("\nproxies:") || unwrapped.startsWith("proxies:")) {
            val clashProfiles = parseClashYaml(unwrapped, groupId)
            if (clashProfiles.isNotEmpty()) return ImportResult.Profiles(clashProfiles)
        }

        // 5. Direct multi-line share links
        val direct = parseLines(unwrapped, groupId)
        if (direct.isNotEmpty()) return ImportResult.Profiles(direct)

        // 6. Base64-encoded subscription blob (standard NekoRay / Mavix / v2rayN response)
        val decoded = decodeBase64Flexible(unwrapped)
        if (decoded != null) {
            if (decoded.trim().startsWith("{") || decoded.trim().startsWith("[")) {
                val jsonProfiles = parseJsonConfig(decoded.trim(), groupId)
                if (jsonProfiles.isNotEmpty()) return ImportResult.Profiles(jsonProfiles)
            }
            if (decoded.contains("proxies:")) {
                val clashProfiles = parseClashYaml(decoded, groupId)
                if (clashProfiles.isNotEmpty()) return ImportResult.Profiles(clashProfiles)
            }
            val fromB64 = parseLines(decoded, groupId)
            if (fromB64.isNotEmpty()) return ImportResult.Profiles(fromB64)
        }

        return ImportResult.Error("No recognized VPN links, subscription URL, Clash YAML, WireGuard .conf, or JSON found")
    }

    fun parseLines(text: String, groupId: String = ProfileGroup.GROUP_ID_DEFAULT): List<ProxyProfile> {
        val out = mutableListOf<ProxyProfile>()
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            parseSingleUri(line, groupId)?.let { out.add(it) }
        }
        return out
    }

    fun parseSingleUri(rawUri: String, groupId: String = ProfileGroup.GROUP_ID_DEFAULT): ProxyProfile? {
        val line = rawUri.trim()
        val scheme = line.substringBefore("://", "").lowercase()
        return try {
            when (scheme) {
                "vless" -> parseVless(line, groupId)
                "vmess" -> parseVmess(line, groupId)
                "trojan" -> parseTrojan(line, groupId)
                "ss" -> parseShadowsocks(line, groupId)
                "hy2", "hysteria2" -> parseHysteria2(line, groupId)
                "hysteria" -> parseHysteria1(line, groupId)
                "tuic" -> parseTuic(line, groupId)
                "wireguard", "wg" -> parseWireGuardUri(line, groupId)
                "anytls" -> parseAnyTls(line, groupId)
                "socks", "socks5", "socks4", "socks4a" -> parseSocks(line, groupId)
                "http", "https" -> parseHttpProxy(line, groupId)
                "ssh" -> parseSsh(line, groupId)
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseVless(raw: String, groupId: String): ProxyProfile? {
        val parts = splitUri(raw) ?: return null
        val params = parseQueryParams(parts.query)
        val name = parts.fragment.ifBlank { "${parts.host}:${parts.port}" }
        val security = (params["security"] ?: "").lowercase()
        val transport = normalizeTransport(params["type"] ?: params["net"] ?: "tcp")
        return ProxyProfile(
            groupId = groupId,
            name = name,
            type = ProfileType.VLESS,
            server = parts.host,
            port = parts.port,
            uuid = parts.userInfo,
            flow = params["flow"] ?: "",
            security = security,
            sni = params["sni"] ?: params["peer"] ?: "",
            alpn = splitCsv(params["alpn"]),
            fingerprint = params["fp"]?.ifBlank { "chrome" } ?: "chrome",
            publicKey = params["pbk"] ?: "",
            shortId = params["sid"] ?: "",
            spiderX = params["spx"] ?: "",
            transport = transport,
            path = params["path"] ?: "",
            host = params["host"] ?: "",
            serviceName = params["serviceName"] ?: params["servicename"] ?: "",
            headerType = params["headerType"] ?: "",
            insecure = isTruthy(params["allowInsecure"] ?: params["insecure"]),
            shareUri = raw
        )
    }

    private fun parseVmess(raw: String, groupId: String): ProxyProfile? {
        val body = raw.substringAfter("://").trim()
        // Standard V2RayN Base64 JSON format: vmess://eyJ2IjoiMiIs...
        val decoded = decodeBase64Flexible(body.substringBefore('#'))
        if (decoded != null && decoded.trim().startsWith("{")) {
            val j = JSONObject(decoded)
            val host = j.optString("add", "").trim()
            val port = j.optString("port", "443").toIntOrNull() ?: j.optInt("port", 443)
            if (host.isEmpty()) return null
            val tlsVal = j.optString("tls", "").lowercase()
            return ProxyProfile(
                groupId = groupId,
                name = j.optString("ps", "").ifBlank { "$host:$port" },
                type = ProfileType.VMESS,
                server = host,
                port = port,
                uuid = j.optString("id", ""),
                alterId = j.optString("aid", "0").toIntOrNull() ?: j.optInt("aid", 0),
                method = j.optString("scy", "auto").ifBlank { "auto" },
                security = if (tlsVal == "tls" || tlsVal == "1" || tlsVal == "true") "tls" else "",
                sni = j.optString("sni", "").ifBlank { j.optString("host", "") },
                alpn = splitCsv(j.optString("alpn", "")),
                fingerprint = j.optString("fp", "chrome").ifBlank { "chrome" },
                transport = normalizeTransport(j.optString("net", "tcp")),
                path = j.optString("path", ""),
                host = j.optString("host", ""),
                headerType = j.optString("type", ""),
                insecure = isTruthy(j.optString("skip-cert-verify", "")),
                shareUri = raw
            )
        }
        // Standard URI format: vmess://uuid@host:port?...#name
        val parts = splitUri(raw) ?: return null
        val params = parseQueryParams(parts.query)
        return ProxyProfile(
            groupId = groupId,
            name = parts.fragment.ifBlank { "${parts.host}:${parts.port}" },
            type = ProfileType.VMESS,
            server = parts.host,
            port = parts.port,
            uuid = parts.userInfo,
            method = params["encryption"] ?: params["scy"] ?: "auto",
            security = (params["security"] ?: params["tls"] ?: "").lowercase(),
            sni = params["sni"] ?: "",
            alpn = splitCsv(params["alpn"]),
            fingerprint = params["fp"] ?: "chrome",
            transport = normalizeTransport(params["type"] ?: "tcp"),
            path = params["path"] ?: "",
            host = params["host"] ?: "",
            serviceName = params["serviceName"] ?: "",
            insecure = isTruthy(params["allowInsecure"] ?: params["insecure"]),
            shareUri = raw
        )
    }

    private fun parseTrojan(raw: String, groupId: String): ProxyProfile? {
        val parts = splitUri(raw) ?: return null
        val params = parseQueryParams(parts.query)
        val sec = (params["security"] ?: "tls").lowercase()
        return ProxyProfile(
            groupId = groupId,
            name = parts.fragment.ifBlank { "${parts.host}:${parts.port}" },
            type = ProfileType.TROJAN,
            server = parts.host,
            port = parts.port,
            password = parts.userInfo,
            security = sec.ifBlank { "tls" },
            sni = params["sni"] ?: params["peer"] ?: parts.host,
            alpn = splitCsv(params["alpn"]),
            fingerprint = params["fp"]?.ifBlank { "chrome" } ?: "chrome",
            publicKey = params["pbk"] ?: "",
            shortId = params["sid"] ?: "",
            transport = normalizeTransport(params["type"] ?: "tcp"),
            path = params["path"] ?: "",
            host = params["host"] ?: "",
            serviceName = params["serviceName"] ?: "",
            insecure = isTruthy(params["allowInsecure"] ?: params["insecure"]),
            shareUri = raw
        )
    }

    private fun parseShadowsocks(raw: String, groupId: String): ProxyProfile? {
        val withoutScheme = raw.substringAfter("://")
        val fragment = urlDecode(withoutScheme.substringAfter('#', ""))
        val mainPart = withoutScheme.substringBefore('#').substringBefore('?')
        val query = withoutScheme.substringBefore('#').substringAfter('?', "")
        val params = parseQueryParams(query)

        val method: String
        val password: String
        val host: String
        val port: Int

        if (mainPart.contains('@')) {
            val userRaw = mainPart.substringBefore('@')
            val hostPort = mainPart.substringAfter('@')
            val hp = splitHostPort(hostPort) ?: return null
            host = hp.first
            port = hp.second
            val decodedUser = if (userRaw.contains(':')) {
                urlDecode(userRaw)
            } else {
                decodeBase64Flexible(userRaw) ?: urlDecode(userRaw)
            }
            val colon = decodedUser.indexOf(':')
            if (colon <= 0) return null
            method = decodedUser.substring(0, colon)
            password = decodedUser.substring(colon + 1)
        } else {
            // Legacy ss://base64(method:password@host:port)#name
            val decoded = decodeBase64Flexible(mainPart) ?: return null
            val at = decoded.lastIndexOf('@')
            if (at <= 0) return null
            val userPart = decoded.substring(0, at)
            val hp = splitHostPort(decoded.substring(at + 1)) ?: return null
            val colon = userPart.indexOf(':')
            if (colon <= 0) return null
            method = userPart.substring(0, colon)
            password = userPart.substring(colon + 1)
            host = hp.first
            port = hp.second
        }

        return ProxyProfile(
            groupId = groupId,
            name = fragment.ifBlank { "$host:$port" },
            type = ProfileType.SHADOWSOCKS,
            server = host,
            port = port,
            method = method,
            password = password,
            obfs = params["plugin"] ?: "",
            shareUri = raw
        )
    }

    private fun parseHysteria2(raw: String, groupId: String): ProxyProfile? {
        val parts = splitUri(raw) ?: return null
        val params = parseQueryParams(parts.query)
        return ProxyProfile(
            groupId = groupId,
            name = parts.fragment.ifBlank { "${parts.host}:${parts.port}" },
            type = ProfileType.HYSTERIA2,
            server = parts.host,
            port = parts.port,
            password = parts.userInfo,
            security = "tls",
            sni = params["sni"] ?: parts.host,
            alpn = splitCsv(params["alpn"]),
            obfs = params["obfs"] ?: "",
            obfsPassword = params["obfs-password"] ?: "",
            upMbps = params["upmbps"]?.toIntOrNull() ?: params["up"]?.toIntOrNull() ?: 0,
            downMbps = params["downmbps"]?.toIntOrNull() ?: params["down"]?.toIntOrNull() ?: 0,
            insecure = isTruthy(params["insecure"]),
            shareUri = raw
        )
    }

    private fun parseHysteria1(raw: String, groupId: String): ProxyProfile? {
        val parts = splitUri(raw) ?: return null
        val params = parseQueryParams(parts.query)
        return ProxyProfile(
            groupId = groupId,
            name = parts.fragment.ifBlank { "${parts.host}:${parts.port}" },
            type = ProfileType.HYSTERIA,
            server = parts.host,
            port = parts.port,
            password = params["auth"] ?: parts.userInfo,
            security = "tls",
            sni = params["peer"] ?: params["sni"] ?: parts.host,
            alpn = splitCsv(params["alpn"]),
            obfsPassword = params["obfsParam"] ?: "",
            upMbps = params["upmbps"]?.toIntOrNull() ?: 50,
            downMbps = params["downmbps"]?.toIntOrNull() ?: 100,
            insecure = isTruthy(params["insecure"]),
            shareUri = raw
        )
    }

    private fun parseTuic(raw: String, groupId: String): ProxyProfile? {
        val parts = splitUri(raw) ?: return null
        val params = parseQueryParams(parts.query)
        val uuid = parts.userInfo.substringBefore(':')
        val password = parts.userInfo.substringAfter(':', "")
        return ProxyProfile(
            groupId = groupId,
            name = parts.fragment.ifBlank { "${parts.host}:${parts.port}" },
            type = ProfileType.TUIC,
            server = parts.host,
            port = parts.port,
            uuid = uuid,
            password = password,
            security = "tls",
            sni = params["sni"] ?: parts.host,
            alpn = splitCsv(params["alpn"]).ifEmpty { listOf("h3") },
            congestionControl = params["congestion_control"] ?: "bbr",
            udpRelayMode = params["udp_relay_mode"] ?: "native",
            insecure = isTruthy(params["allow_insecure"] ?: params["insecure"]),
            shareUri = raw
        )
    }

    private fun parseWireGuardUri(raw: String, groupId: String): ProxyProfile? {
        val parts = splitUri(raw) ?: return null
        val params = parseQueryParams(parts.query)
        val reserved = splitCsv(params["reserved"]).mapNotNull { it.toIntOrNull() }
        return ProxyProfile(
            groupId = groupId,
            name = parts.fragment.ifBlank { "${parts.host}:${parts.port}" },
            type = ProfileType.WIREGUARD,
            server = parts.host,
            port = parts.port,
            wgPrivateKey = parts.userInfo,
            wgPeerPublicKey = params["publickey"] ?: params["public_key"] ?: "",
            wgPresharedKey = params["presharedkey"] ?: params["preshared_key"] ?: "",
            wgAddress = params["address"] ?: "10.0.0.2/32",
            wgMtu = params["mtu"]?.toIntOrNull() ?: 1408,
            wgReserved = reserved,
            shareUri = raw
        )
    }

    private fun parseWireGuardConf(conf: String, groupId: String): ProxyProfile? {
        var privKey = ""
        var addr = "10.0.0.2/32"
        var mtu = 1408
        var pubKey = ""
        var psk = ""
        var endpoint = ""
        var reserved = emptyList<Int>()
        for (rawLine in conf.lineSequence()) {
            val line = rawLine.substringBefore('#').trim()
            val eq = line.indexOf('=')
            if (eq <= 0) continue
            val k = line.substring(0, eq).trim().lowercase()
            val v = line.substring(eq + 1).trim()
            when (k) {
                "privatekey" -> privKey = v
                "address" -> addr = v
                "mtu" -> mtu = v.toIntOrNull() ?: 1408
                "publickey" -> pubKey = v
                "presharedkey" -> psk = v
                "endpoint" -> endpoint = v
                "reserved" -> reserved = v.trim('[', ']').split(',').mapNotNull { it.trim().toIntOrNull() }
            }
        }
        val hp = splitHostPort(endpoint) ?: return null
        if (privKey.isBlank() || pubKey.isBlank()) return null
        return ProxyProfile(
            groupId = groupId,
            name = "WireGuard ${hp.first}",
            type = ProfileType.WIREGUARD,
            server = hp.first,
            port = hp.second,
            wgPrivateKey = privKey,
            wgPeerPublicKey = pubKey,
            wgPresharedKey = psk,
            wgAddress = addr,
            wgMtu = mtu,
            wgReserved = reserved
        )
    }

    private fun parseAnyTls(raw: String, groupId: String): ProxyProfile? {
        val parts = splitUri(raw) ?: return null
        val params = parseQueryParams(parts.query)
        return ProxyProfile(
            groupId = groupId,
            name = parts.fragment.ifBlank { "${parts.host}:${parts.port}" },
            type = ProfileType.ANYTLS,
            server = parts.host,
            port = parts.port,
            password = parts.userInfo,
            security = "tls",
            sni = params["sni"] ?: parts.host,
            alpn = splitCsv(params["alpn"]),
            fingerprint = params["fp"] ?: "chrome",
            insecure = isTruthy(params["insecure"]),
            shareUri = raw
        )
    }

    private fun parseSocks(raw: String, groupId: String): ProxyProfile? {
        val parts = splitUri(raw) ?: return null
        val decodedUser = if (parts.userInfo.isNotBlank() && !parts.userInfo.contains(':')) {
            decodeBase64Flexible(parts.userInfo) ?: parts.userInfo
        } else {
            parts.userInfo
        }
        val user = decodedUser.substringBefore(':', "")
        val pass = decodedUser.substringAfter(':', "")
        return ProxyProfile(
            groupId = groupId,
            name = parts.fragment.ifBlank { "SOCKS ${parts.host}:${parts.port}" },
            type = ProfileType.SOCKS,
            server = parts.host,
            port = parts.port,
            username = if (decodedUser.contains(':')) user else "",
            password = if (decodedUser.contains(':')) pass else "",
            shareUri = raw
        )
    }

    private fun parseHttpProxy(raw: String, groupId: String): ProxyProfile? {
        val parts = splitUri(raw) ?: return null
        val isHttps = raw.startsWith("https://", ignoreCase = true)
        val user = parts.userInfo.substringBefore(':', "")
        val pass = parts.userInfo.substringAfter(':', "")
        return ProxyProfile(
            groupId = groupId,
            name = parts.fragment.ifBlank { "HTTP ${parts.host}:${parts.port}" },
            type = ProfileType.HTTP,
            server = parts.host,
            port = parts.port,
            username = if (parts.userInfo.contains(':')) user else "",
            password = if (parts.userInfo.contains(':')) pass else "",
            security = if (isHttps) "tls" else "",
            shareUri = raw
        )
    }

    private fun parseSsh(raw: String, groupId: String): ProxyProfile? {
        val parts = splitUri(raw) ?: return null
        val user = parts.userInfo.substringBefore(':')
        val pass = parts.userInfo.substringAfter(':', "")
        return ProxyProfile(
            groupId = groupId,
            name = parts.fragment.ifBlank { "SSH ${parts.host}:${parts.port}" },
            type = ProfileType.SSH,
            server = parts.host,
            port = parts.port,
            sshUser = user,
            password = pass,
            shareUri = raw
        )
    }

    /** Parses sing-box JSON configs, outbound arrays, or single custom outbound JSON. */
    private fun parseJsonConfig(jsonStr: String, groupId: String): List<ProxyProfile> {
        return try {
            val trimmed = jsonStr.trim()
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                return parseOutboundsArray(arr, groupId)
            }
            val obj = JSONObject(trimmed)
            if (obj.has("outbounds") && !obj.has("route") && !obj.has("inbounds")) {
                val list = parseOutboundsArray(obj.getJSONArray("outbounds"), groupId)
                if (list.isNotEmpty()) return list
            }
            if (obj.has("outbounds") || obj.has("route") || obj.has("inbounds")) {
                // Full sing-box config import (NekoRay Custom Config!)
                val name = obj.optString("remarks", "").ifBlank { "Custom sing-box Config" }
                return listOf(
                    ProxyProfile(
                        groupId = groupId,
                        name = name,
                        type = ProfileType.CUSTOM_CONFIG,
                        rawJson = trimmed
                    )
                )
            }
            if (obj.has("type") && obj.has("server")) {
                val tag = obj.optString("tag", "").ifBlank { obj.optString("server", "Custom Outbound") }
                return listOf(
                    ProxyProfile(
                        groupId = groupId,
                        name = tag,
                        type = ProfileType.CUSTOM_OUTBOUND,
                        server = obj.optString("server", ""),
                        port = obj.optInt("server_port", 443),
                        rawJson = trimmed
                    )
                )
            }
            emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun parseOutboundsArray(arr: JSONArray, groupId: String): List<ProxyProfile> {
        val out = mutableListOf<ProxyProfile>()
        val skipTypes = setOf("direct", "block", "dns", "selector", "urltest")
        for (i in 0 until arr.length()) {
            val ob = arr.optJSONObject(i) ?: continue
            val t = ob.optString("type", "").lowercase()
            if (t.isEmpty() || t in skipTypes) continue
            val tag = ob.optString("tag", "").ifBlank { "${t.uppercase()} #${i + 1}" }
            out.add(
                ProxyProfile(
                    groupId = groupId,
                    name = tag,
                    type = ProfileType.CUSTOM_OUTBOUND,
                    server = ob.optString("server", ""),
                    port = ob.optInt("server_port", 443),
                    rawJson = ob.toString()
                )
            )
        }
        return out
    }

    /** Lightweight Clash / Mihomo YAML `proxies:` block parser (no heavy YAML dependency needed). */
    private fun parseClashYaml(yaml: String, groupId: String): List<ProxyProfile> {
        val lines = yaml.lines()
        val startIdx = lines.indexOfFirst { it.trim() == "proxies:" }
        if (startIdx < 0) return emptyList()

        val items = mutableListOf<Map<String, String>>()
        var current: MutableMap<String, String>? = null
        var inSubBlock = ""

        for (i in (startIdx + 1) until lines.size) {
            val raw = lines[i]
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val indent = raw.takeWhile { it == ' ' }.length
            if (indent == 0 && !trimmed.startsWith("-")) break // Next top-level YAML key

            if (trimmed.startsWith("- {") && trimmed.endsWith("}")) {
                // Inline JSON-like Clash proxy entry: - {name: foo, type: vless, ...}
                val map = parseInlineYamlMap(trimmed.removePrefix("-").trim())
                if (map.isNotEmpty()) items.add(map)
                current = null
                inSubBlock = ""
                continue
            }

            if (trimmed.startsWith("- ")) {
                current?.let { if (it.isNotEmpty()) items.add(it) }
                current = mutableMapOf()
                inSubBlock = ""
                val kv = trimmed.removePrefix("- ").trim()
                parseYamlKv(kv)?.let { (k, v) -> current[k] = v }
            } else if (current != null) {
                if (trimmed.endsWith(":")) {
                    inSubBlock = trimmed.removeSuffix(":").trim().lowercase()
                } else {
                    parseYamlKv(trimmed)?.let { (k, v) ->
                        val fullKey = if (inSubBlock.isNotEmpty() && indent >= 6) "$inSubBlock.$k" else k
                        if (indent <= 4) inSubBlock = ""
                        current[fullKey] = v
                    }
                }
            }
        }
        current?.let { if (it.isNotEmpty()) items.add(it) }

        return items.mapNotNull { m -> clashMapToProfile(m, groupId) }
    }

    private fun parseInlineYamlMap(raw: String): Map<String, String> {
        val inner = raw.trim().removePrefix("{").removeSuffix("}")
        val map = mutableMapOf<String, String>()
        for (part in inner.split(',')) {
            parseYamlKv(part.trim())?.let { (k, v) -> map[k] = v }
        }
        return map
    }

    private fun parseYamlKv(line: String): Pair<String, String>? {
        val colon = line.indexOf(':')
        if (colon <= 0) return null
        val key = line.substring(0, colon).trim().lowercase()
        val value = line.substring(colon + 1).trim().trim('"', '\'')
        return key to value
    }

    private fun clashMapToProfile(m: Map<String, String>, groupId: String): ProxyProfile? {
        val typeStr = (m["type"] ?: "").lowercase()
        val server = m["server"] ?: return null
        val port = m["port"]?.toIntOrNull() ?: 443
        val name = m["name"]?.ifBlank { "$server:$port" } ?: "$server:$port"
        val sni = m["servername"] ?: m["sni"] ?: ""
        val fp = m["client-fingerprint"] ?: "chrome"
        val insecure = isTruthy(m["skip-cert-verify"])
        val pbk = m["reality-opts.public-key"] ?: m["public-key"] ?: ""
        val sid = m["reality-opts.short-id"] ?: m["short-id"] ?: ""
        val sec = when {
            pbk.isNotBlank() -> "reality"
            isTruthy(m["tls"]) || typeStr in setOf("trojan", "hysteria2", "tuic") -> "tls"
            else -> ""
        }
        val net = normalizeTransport(m["network"] ?: "tcp")
        val path = m["ws-opts.path"] ?: m["ws-path"] ?: ""
        val host = m["ws-opts.host"] ?: m["host"] ?: ""
        val svc = m["grpc-opts.grpc-service-name"] ?: ""

        return when (typeStr) {
            "vless" -> ProxyProfile(
                groupId = groupId, name = name, type = ProfileType.VLESS,
                server = server, port = port, uuid = m["uuid"] ?: return null,
                flow = m["flow"] ?: "", security = sec, sni = sni, fingerprint = fp,
                publicKey = pbk, shortId = sid, transport = net, path = path,
                host = host, serviceName = svc, insecure = insecure
            )
            "vmess" -> ProxyProfile(
                groupId = groupId, name = name, type = ProfileType.VMESS,
                server = server, port = port, uuid = m["uuid"] ?: return null,
                alterId = m["alterid"]?.toIntOrNull() ?: 0, method = m["cipher"] ?: "auto",
                security = sec, sni = sni, fingerprint = fp, transport = net,
                path = path, host = host, insecure = insecure
            )
            "trojan" -> ProxyProfile(
                groupId = groupId, name = name, type = ProfileType.TROJAN,
                server = server, port = port, password = m["password"] ?: return null,
                security = sec.ifBlank { "tls" }, sni = sni.ifBlank { server }, fingerprint = fp,
                transport = net, path = path, host = host, serviceName = svc, insecure = insecure
            )
            "ss" -> ProxyProfile(
                groupId = groupId, name = name, type = ProfileType.SHADOWSOCKS,
                server = server, port = port, method = m["cipher"] ?: return null,
                password = m["password"] ?: return null
            )
            "hysteria2" -> ProxyProfile(
                groupId = groupId, name = name, type = ProfileType.HYSTERIA2,
                server = server, port = port, password = m["password"] ?: return null,
                security = "tls", sni = sni.ifBlank { server },
                obfs = m["obfs"] ?: "", obfsPassword = m["obfs-password"] ?: "",
                insecure = insecure
            )
            "tuic" -> ProxyProfile(
                groupId = groupId, name = name, type = ProfileType.TUIC,
                server = server, port = port, uuid = m["uuid"] ?: return null,
                password = m["password"] ?: "", security = "tls", sni = sni.ifBlank { server },
                congestionControl = m["congestion-controller"] ?: "bbr",
                udpRelayMode = m["udp-relay-mode"] ?: "native", insecure = insecure
            )
            "wireguard" -> ProxyProfile(
                groupId = groupId, name = name, type = ProfileType.WIREGUARD,
                server = server, port = port,
                wgPrivateKey = m["private-key"] ?: return null,
                wgPeerPublicKey = m["public-key"] ?: return null,
                wgPresharedKey = m["pre-shared-key"] ?: "",
                wgAddress = m["ip"]?.let { if ('/' in it) it else "$it/32" } ?: "10.0.0.2/32",
                wgMtu = m["mtu"]?.toIntOrNull() ?: 1408
            )
            "socks5" -> ProxyProfile(
                groupId = groupId, name = name, type = ProfileType.SOCKS,
                server = server, port = port, username = m["username"] ?: "", password = m["password"] ?: ""
            )
            "http" -> ProxyProfile(
                groupId = groupId, name = name, type = ProfileType.HTTP,
                server = server, port = port, username = m["username"] ?: "", password = m["password"] ?: "",
                security = sec
            )
            else -> null
        }
    }

    /** Generates a standard NekoRay / v2rayN share URI for exporting or QR code rendering. */
    fun toShareUri(p: ProxyProfile): String {
        if (p.shareUri.isNotBlank()) return p.shareUri
        val frag = urlEncode(p.name)
        val hostFmt = if (p.server.contains(':')) "[${p.server}]" else p.server
        return when (p.type) {
            ProfileType.VLESS -> {
                val q = buildList {
                    if (p.security.isNotBlank()) add("security=${urlEncode(p.security)}")
                    if (p.flow.isNotBlank()) add("flow=${urlEncode(p.flow)}")
                    if (p.sni.isNotBlank()) add("sni=${urlEncode(p.sni)}")
                    if (p.fingerprint.isNotBlank()) add("fp=${urlEncode(p.fingerprint)}")
                    if (p.publicKey.isNotBlank()) add("pbk=${urlEncode(p.publicKey)}")
                    if (p.shortId.isNotBlank()) add("sid=${urlEncode(p.shortId)}")
                    if (p.transport.isNotBlank()) add("type=${urlEncode(p.transport)}")
                    if (p.path.isNotBlank()) add("path=${urlEncode(p.path)}")
                    if (p.host.isNotBlank()) add("host=${urlEncode(p.host)}")
                    if (p.serviceName.isNotBlank()) add("serviceName=${urlEncode(p.serviceName)}")
                    if (p.alpn.isNotEmpty()) add("alpn=${urlEncode(p.alpn.joinToString(","))}")
                }.joinToString("&")
                "vless://${urlEncode(p.uuid)}@$hostFmt:${p.port}?$q#$frag"
            }
            ProfileType.VMESS -> {
                val j = JSONObject().apply {
                    put("v", "2")
                    put("ps", p.name)
                    put("add", p.server)
                    put("port", p.port.toString())
                    put("id", p.uuid)
                    put("aid", p.alterId.toString())
                    put("scy", p.method.ifBlank { "auto" })
                    put("net", p.transport.ifBlank { "tcp" })
                    put("type", p.headerType.ifBlank { "none" })
                    put("host", p.host)
                    put("path", p.path)
                    put("tls", if (p.security == "tls") "tls" else "")
                    put("sni", p.sni)
                    put("fp", p.fingerprint)
                }
                "vmess://" + Base64.getEncoder().encodeToString(j.toString().toByteArray(StandardCharsets.UTF_8))
            }
            ProfileType.TROJAN -> {
                val q = buildList {
                    if (p.sni.isNotBlank()) add("sni=${urlEncode(p.sni)}")
                    if (p.transport != "tcp") add("type=${urlEncode(p.transport)}")
                    if (p.path.isNotBlank()) add("path=${urlEncode(p.path)}")
                    if (p.host.isNotBlank()) add("host=${urlEncode(p.host)}")
                }.joinToString("&")
                "trojan://${urlEncode(p.password)}@$hostFmt:${p.port}?$q#$frag"
            }
            ProfileType.SHADOWSOCKS -> {
                val cred = Base64.getUrlEncoder().withoutPadding()
                    .encodeToString("${p.method}:${p.password}".toByteArray(StandardCharsets.UTF_8))
                "ss://$cred@$hostFmt:${p.port}#$frag"
            }
            ProfileType.HYSTERIA2 -> {
                val q = buildList {
                    if (p.sni.isNotBlank()) add("sni=${urlEncode(p.sni)}")
                    if (p.obfs.isNotBlank()) add("obfs=${urlEncode(p.obfs)}")
                    if (p.obfsPassword.isNotBlank()) add("obfs-password=${urlEncode(p.obfsPassword)}")
                    if (p.insecure) add("insecure=1")
                }.joinToString("&")
                "hysteria2://${urlEncode(p.password)}@$hostFmt:${p.port}?$q#$frag"
            }
            ProfileType.TUIC -> {
                "tuic://${urlEncode(p.uuid)}:${urlEncode(p.password)}@$hostFmt:${p.port}?sni=${urlEncode(p.sni)}&congestion_control=${p.congestionControl}#$frag"
            }
            ProfileType.WIREGUARD -> {
                "wireguard://${urlEncode(p.wgPrivateKey)}@$hostFmt:${p.port}?publickey=${urlEncode(p.wgPeerPublicKey)}&address=${urlEncode(p.wgAddress)}&mtu=${p.wgMtu}#$frag"
            }
            ProfileType.ANYTLS -> "anytls://${urlEncode(p.password)}@$hostFmt:${p.port}?sni=${urlEncode(p.sni)}#$frag"
            ProfileType.SOCKS -> {
                val auth = if (p.username.isNotBlank()) "${urlEncode(p.username)}:${urlEncode(p.password)}@" else ""
                "socks5://$auth$hostFmt:${p.port}#$frag"
            }
            ProfileType.HTTP -> {
                val sch = if (p.security == "tls") "https" else "http"
                val auth = if (p.username.isNotBlank()) "${urlEncode(p.username)}:${urlEncode(p.password)}@" else ""
                "$sch://$auth$hostFmt:${p.port}#$frag"
            }
            ProfileType.SSH -> "ssh://${urlEncode(p.sshUser)}:${urlEncode(p.password)}@$hostFmt:${p.port}#$frag"
            ProfileType.CUSTOM_OUTBOUND, ProfileType.CUSTOM_CONFIG -> p.rawJson
            else -> p.name
        }
    }

    private data class UriParts(
        val userInfo: String,
        val host: String,
        val port: Int,
        val query: String,
        val fragment: String
    )

    private fun splitUri(raw: String): UriParts? {
        val afterScheme = raw.substringAfter("://", "")
        if (afterScheme.isEmpty()) return null
        val fragment = urlDecode(afterScheme.substringAfter('#', ""))
        val beforeFrag = afterScheme.substringBefore('#')
        val query = beforeFrag.substringAfter('?', "")
        val authority = beforeFrag.substringBefore('?').substringBefore('/')
        val atIdx = authority.lastIndexOf('@')
        val userInfo = if (atIdx >= 0) urlDecode(authority.substring(0, atIdx)) else ""
        val hostPort = if (atIdx >= 0) authority.substring(atIdx + 1) else authority
        val hp = splitHostPort(hostPort) ?: return null
        return UriParts(userInfo, hp.first, hp.second, query, fragment)
    }

    private fun splitHostPort(hostPort: String): Pair<String, Int>? {
        val s = hostPort.trim()
        if (s.isEmpty()) return null
        if (s.startsWith("[")) {
            val close = s.indexOf(']')
            if (close < 0) return null
            val host = s.substring(1, close)
            val port = s.substring(close + 1).removePrefix(":").toIntOrNull() ?: 443
            return host to port
        }
        val colon = s.lastIndexOf(':')
        return if (colon > 0) {
            val host = s.substring(0, colon)
            val port = s.substring(colon + 1).toIntOrNull() ?: return null
            host to port
        } else {
            s to 443
        }
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val out = linkedMapOf<String, String>()
        for (pair in query.split('&')) {
            if (pair.isBlank()) continue
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = urlDecode(pair.substring(0, eq))
                val v = urlDecode(pair.substring(eq + 1))
                out[k] = v
            }
        }
        return out
    }

    private fun normalizeTransport(raw: String): String = when (raw.trim().lowercase()) {
        "ws", "websocket" -> "ws"
        "grpc" -> "grpc"
        "httpupgrade" -> "httpupgrade"
        "h2", "http" -> "http"
        "quic" -> "quic"
        else -> "tcp"
    }

    private fun splitCsv(raw: String?): List<String> =
        raw?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

    private fun isTruthy(v: String?): Boolean {
        val s = v?.trim()?.lowercase() ?: return false
        return s == "1" || s == "true" || s == "yes"
    }

    private fun urlDecode(s: String): String = try {
        URLDecoder.decode(s.replace("+", "%2B"), "UTF-8")
    } catch (_: Throwable) {
        s
    }

    private fun urlEncode(s: String): String = try {
        URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    } catch (_: Throwable) {
        s
    }

    fun decodeBase64Flexible(raw: String): String? {
        val clean = raw.replace("\\s+".toRegex(), "").replace('-', '+').replace('_', '/')
        if (clean.length < 4) return null
        val padded = when (clean.length % 4) {
            2 -> "$clean=="
            3 -> "$clean="
            else -> clean
        }
        return try {
            val bytes = Base64.getDecoder().decode(padded)
            String(bytes, StandardCharsets.UTF_8)
        } catch (_: Throwable) {
            null
        }
    }
}
