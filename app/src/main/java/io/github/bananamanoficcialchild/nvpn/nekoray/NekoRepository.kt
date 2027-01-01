package io.github.bananamanoficcialchild.nvpn.nekoray

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Persistent JSON store for all NekoRay groups, profiles, routing rules, active profile selection,
 * and core settings, plus full NekoRay-style Backup & Restore JSON export/import.
 *
 * Always guarantees the pinned built-in `NVPN Built-in Anti-Block (Zero Server)` profile exists.
 */
object NekoRepository {
    private const val STORE_FILE = "nvpn_nekoray_store.json"

    data class StoreSnapshot(
        val groups: List<ProfileGroup>,
        val profiles: List<ProxyProfile>,
        val activeProfileId: String,
        val customRules: List<CustomRouteRule>,
        val coreSettings: NekoCoreSettings
    ) {
        fun activeProfile(): ProxyProfile =
            profiles.firstOrNull { it.id == activeProfileId } ?: ProxyProfile.builtInAntiDpiProfile()
    }

    private fun storeFile(context: Context): File =
        File((context.applicationContext ?: context).filesDir, STORE_FILE)

    @Synchronized
    fun load(context: Context): StoreSnapshot {
        val file = storeFile(context)
        val parsed = if (file.exists()) {
            try {
                fromJson(file.readText())
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
        return normalize(parsed)
    }

    @Synchronized
    fun save(context: Context, snapshot: StoreSnapshot) {
        val normalized = normalize(snapshot)
        val file = storeFile(context)
        val tmp = File(file.parentFile, "$STORE_FILE.tmp")
        tmp.writeText(toJson(normalized))
        tmp.renameTo(file)
    }

    private fun normalize(raw: StoreSnapshot?): StoreSnapshot {
        val groups = (raw?.groups ?: emptyList()).toMutableList()
        if (groups.none { it.id == ProfileGroup.GROUP_ID_BUILTIN }) {
            groups.add(
                0,
                ProfileGroup(
                    id = ProfileGroup.GROUP_ID_BUILTIN,
                    name = "Built-in Anti-Block",
                    isBuiltIn = true
                )
            )
        }
        if (groups.none { it.id == ProfileGroup.GROUP_ID_DEFAULT }) {
            groups.add(
                1,
                ProfileGroup(
                    id = ProfileGroup.GROUP_ID_DEFAULT,
                    name = "Imported"
                )
            )
        }
        val profiles = (raw?.profiles ?: emptyList()).toMutableList()
        if (profiles.none { it.id == ProxyProfile.PROFILE_ID_BUILTIN_ANTIDPI }) {
            profiles.add(0, ProxyProfile.builtInAntiDpiProfile())
        }
        val activeId = raw?.activeProfileId?.takeIf { id -> profiles.any { it.id == id } }
            ?: ProxyProfile.PROFILE_ID_BUILTIN_ANTIDPI
        return StoreSnapshot(
            groups = groups,
            profiles = profiles,
            activeProfileId = activeId,
            customRules = raw?.customRules ?: emptyList(),
            coreSettings = raw?.coreSettings ?: NekoCoreSettings()
        )
    }

    fun toJson(snap: StoreSnapshot): String {
        val root = JSONObject()
        root.put("version", 2)
        root.put("activeProfileId", snap.activeProfileId)

        val groupsArr = JSONArray()
        for (g in snap.groups) {
            groupsArr.put(JSONObject().apply {
                put("id", g.id)
                put("name", g.name)
                put("subscriptionUrl", g.subscriptionUrl)
                put("userAgent", g.userAgent)
                put("autoUpdate", g.autoUpdate)
                put("lastUpdatedMs", g.lastUpdatedMs)
                put("isBuiltIn", g.isBuiltIn)
                g.subscriptionInfo?.let { si ->
                    put("subInfo", JSONObject().apply {
                        put("upload", si.uploadBytes)
                        put("download", si.downloadBytes)
                        put("total", si.totalBytes)
                        put("expire", si.expireEpochSec)
                        put("webPageUrl", si.webPageUrl)
                        put("supportUrl", si.supportUrl)
                        put("interval", si.updateIntervalHours)
                    })
                }
            })
        }
        root.put("groups", groupsArr)

        val profilesArr = JSONArray()
        for (p in snap.profiles) {
            profilesArr.put(JSONObject().apply {
                put("id", p.id)
                put("groupId", p.groupId)
                put("name", p.name)
                put("type", p.type.key)
                put("server", p.server)
                put("port", p.port)
                put("uuid", p.uuid)
                put("password", p.password)
                put("method", p.method)
                put("alterId", p.alterId)
                put("flow", p.flow)
                put("security", p.security)
                put("sni", p.sni)
                put("alpn", JSONArray(p.alpn))
                put("fingerprint", p.fingerprint)
                put("publicKey", p.publicKey)
                put("shortId", p.shortId)
                put("spiderX", p.spiderX)
                put("transport", p.transport)
                put("path", p.path)
                put("host", p.host)
                put("serviceName", p.serviceName)
                put("headerType", p.headerType)
                put("insecure", p.insecure)
                put("obfs", p.obfs)
                put("obfsPassword", p.obfsPassword)
                put("upMbps", p.upMbps)
                put("downMbps", p.downMbps)
                put("congestionControl", p.congestionControl)
                put("udpRelayMode", p.udpRelayMode)
                put("wgPrivateKey", p.wgPrivateKey)
                put("wgPeerPublicKey", p.wgPeerPublicKey)
                put("wgPresharedKey", p.wgPresharedKey)
                put("wgAddress", p.wgAddress)
                put("wgMtu", p.wgMtu)
                put("wgReserved", JSONArray(p.wgReserved))
                put("sshUser", p.sshUser)
                put("sshPrivateKey", p.sshPrivateKey)
                put("username", p.username)
                put("rawJson", p.rawJson)
                put("chainIds", JSONArray(p.chainIds))
                put("shieldWithAntiDpi", p.shieldWithAntiDpi)
                put("shareUri", p.shareUri)
                put("lastPingMs", p.lastPingMs)
                put("lastTestedAtMs", p.lastTestedAtMs)
            })
        }
        root.put("profiles", profilesArr)

        val rulesArr = JSONArray()
        for (r in snap.customRules) {
            rulesArr.put(JSONObject().apply {
                put("id", r.id)
                put("matchType", r.matchType.key)
                put("value", r.value)
                put("action", r.action.key)
                put("enabled", r.enabled)
            })
        }
        root.put("customRules", rulesArr)

        val cs = snap.coreSettings
        root.put("coreSettings", JSONObject().apply {
            put("routingPreset", cs.routingPreset.key)
            put("blockAds", cs.blockAds)
            put("tlsFragment", cs.tlsFragment)
            put("muxEnabled", cs.muxEnabled)
            put("allowLan", cs.allowLan)
            put("lanPort", cs.lanPort)
            put("sniffEnabled", cs.sniffEnabled)
            put("remoteDns", cs.remoteDns)
            put("directDns", cs.directDns)
            put("urlTestUrl", cs.urlTestUrl)
            put("shieldAllImportedWithAntiDpi", cs.shieldAllImportedWithAntiDpi)
            put("turboLowLatency", cs.turboLowLatency)
        })
        return root.toString(2)
    }

    fun fromJson(text: String): StoreSnapshot? {
        return try {
            val root = JSONObject(text)
            val groups = mutableListOf<ProfileGroup>()
            val gArr = root.optJSONArray("groups") ?: JSONArray()
            for (i in 0 until gArr.length()) {
                val o = gArr.optJSONObject(i) ?: continue
                val si = o.optJSONObject("subInfo")?.let {
                    SubscriptionInfo(
                        uploadBytes = it.optLong("upload", 0L),
                        downloadBytes = it.optLong("download", 0L),
                        totalBytes = it.optLong("total", 0L),
                        expireEpochSec = it.optLong("expire", 0L),
                        webPageUrl = it.optString("webPageUrl", ""),
                        supportUrl = it.optString("supportUrl", ""),
                        updateIntervalHours = it.optInt("interval", 24)
                    )
                }
                groups.add(
                    ProfileGroup(
                        id = o.optString("id"),
                        name = o.optString("name", "Group"),
                        subscriptionUrl = o.optString("subscriptionUrl", ""),
                        userAgent = o.optString("userAgent", ProfileGroup.DEFAULT_SUB_UA),
                        autoUpdate = o.optBoolean("autoUpdate", true),
                        lastUpdatedMs = o.optLong("lastUpdatedMs", 0L),
                        subscriptionInfo = si,
                        isBuiltIn = o.optBoolean("isBuiltIn", false)
                    )
                )
            }

            val profiles = mutableListOf<ProxyProfile>()
            val pArr = root.optJSONArray("profiles") ?: JSONArray()
            for (i in 0 until pArr.length()) {
                val o = pArr.optJSONObject(i) ?: continue
                profiles.add(
                    ProxyProfile(
                        id = o.optString("id"),
                        groupId = o.optString("groupId", ProfileGroup.GROUP_ID_DEFAULT),
                        name = o.optString("name", "Profile"),
                        type = ProfileType.fromKey(o.optString("type")),
                        server = o.optString("server", ""),
                        port = o.optInt("port", 443),
                        uuid = o.optString("uuid", ""),
                        password = o.optString("password", ""),
                        method = o.optString("method", ""),
                        alterId = o.optInt("alterId", 0),
                        flow = o.optString("flow", ""),
                        security = o.optString("security", ""),
                        sni = o.optString("sni", ""),
                        alpn = readStrArray(o.optJSONArray("alpn")),
                        fingerprint = o.optString("fingerprint", "chrome"),
                        publicKey = o.optString("publicKey", ""),
                        shortId = o.optString("shortId", ""),
                        spiderX = o.optString("spiderX", ""),
                        transport = o.optString("transport", "tcp"),
                        path = o.optString("path", ""),
                        host = o.optString("host", ""),
                        serviceName = o.optString("serviceName", ""),
                        headerType = o.optString("headerType", ""),
                        insecure = o.optBoolean("insecure", false),
                        obfs = o.optString("obfs", ""),
                        obfsPassword = o.optString("obfsPassword", ""),
                        upMbps = o.optInt("upMbps", 0),
                        downMbps = o.optInt("downMbps", 0),
                        congestionControl = o.optString("congestionControl", "bbr"),
                        udpRelayMode = o.optString("udpRelayMode", "native"),
                        wgPrivateKey = o.optString("wgPrivateKey", ""),
                        wgPeerPublicKey = o.optString("wgPeerPublicKey", ""),
                        wgPresharedKey = o.optString("wgPresharedKey", ""),
                        wgAddress = o.optString("wgAddress", "10.0.0.2/32"),
                        wgMtu = o.optInt("wgMtu", 1408),
                        wgReserved = readIntArray(o.optJSONArray("wgReserved")),
                        sshUser = o.optString("sshUser", ""),
                        sshPrivateKey = o.optString("sshPrivateKey", ""),
                        username = o.optString("username", ""),
                        rawJson = o.optString("rawJson", ""),
                        chainIds = readStrArray(o.optJSONArray("chainIds")),
                        shieldWithAntiDpi = o.optBoolean("shieldWithAntiDpi", false),
                        shareUri = o.optString("shareUri", ""),
                        lastPingMs = o.optInt("lastPingMs", -1),
                        lastTestedAtMs = o.optLong("lastTestedAtMs", 0L)
                    )
                )
            }

            val rules = mutableListOf<CustomRouteRule>()
            val rArr = root.optJSONArray("customRules") ?: JSONArray()
            for (i in 0 until rArr.length()) {
                val o = rArr.optJSONObject(i) ?: continue
                rules.add(
                    CustomRouteRule(
                        id = o.optString("id"),
                        matchType = RouteMatchType.fromKey(o.optString("matchType")),
                        value = o.optString("value", ""),
                        action = RouteAction.fromKey(o.optString("action")),
                        enabled = o.optBoolean("enabled", true)
                    )
                )
            }

            val csObj = root.optJSONObject("coreSettings")
            val cs = if (csObj != null) {
                NekoCoreSettings(
                    routingPreset = RoutingPreset.fromKey(csObj.optString("routingPreset")),
                    blockAds = csObj.optBoolean("blockAds", false),
                    tlsFragment = csObj.optBoolean("tlsFragment", false),
                    muxEnabled = csObj.optBoolean("muxEnabled", false),
                    allowLan = csObj.optBoolean("allowLan", false),
                    lanPort = csObj.optInt("lanPort", 20808),
                    sniffEnabled = csObj.optBoolean("sniffEnabled", true),
                    remoteDns = csObj.optString("remoteDns", "https://94.140.14.14/dns-query"),
                    directDns = csObj.optString("directDns", "https://8.8.8.8/dns-query"),
                    urlTestUrl = csObj.optString("urlTestUrl", "https://www.gstatic.com/generate_204"),
                    shieldAllImportedWithAntiDpi = csObj.optBoolean("shieldAllImportedWithAntiDpi", false),
                    turboLowLatency = csObj.optBoolean("turboLowLatency", true)
                )
            } else {
                NekoCoreSettings()
            }

            normalize(
                StoreSnapshot(
                    groups = groups,
                    profiles = profiles,
                    activeProfileId = root.optString("activeProfileId", ProxyProfile.PROFILE_ID_BUILTIN_ANTIDPI),
                    customRules = rules,
                    coreSettings = cs
                )
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun readStrArray(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return List(arr.length()) { arr.optString(it, "") }.filter { it.isNotEmpty() }
    }

    private fun readIntArray(arr: JSONArray?): List<Int> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optString(it).toIntOrNull() }
    }
}
