package io.github.bananamanoficcialchild.nvpn.core

import org.json.JSONObject
import java.util.Locale

/**
 * Pure-Kotlin physical network signature builder, rescan decision policy, and LRU per-network
 * strategy memory (ported from TUBR's AntiBlockNetworkMonitor.Policy).
 */
object NetworkSignaturePolicy {
    private fun norm(s: String?): String = s?.trim()?.lowercase(Locale.ROOT) ?: ""

    fun cleanSsid(raw: String?): String {
        if (raw == null) return ""
        var s = raw.trim()
        if (s.length >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            s = s.substring(1, s.length - 1).trim()
        }
        val lower = s.lowercase(Locale.ROOT)
        if (lower.isEmpty() || lower == "<unknown ssid>" || lower == "unknown ssid" || lower == "0x") {
            return ""
        }
        return lower
    }

    private fun isIpv4Literal(s: String): Boolean {
        if (s.isEmpty() || s.contains(':')) return false
        var dots = 0
        for (c in s) {
            when {
                c == '.' -> dots++
                c !in '0'..'9' -> return false
            }
        }
        return dots == 3
    }

    private fun joinSortedDns(dnsServers: List<String>?): String {
        if (dnsServers.isNullOrEmpty()) return ""
        val v4 = mutableListOf<String>()
        val all = mutableListOf<String>()
        for (raw in dnsServers) {
            val n = norm(raw)
            if (n.isEmpty()) continue
            if (n !in all) all.add(n)
            if (isIpv4Literal(n) && n !in v4) v4.add(n)
        }
        val chosen = if (v4.isNotEmpty()) v4 else all
        chosen.sort()
        return chosen.joinToString(",")
    }

    fun buildSignature(
        transport: String?,
        operatorCode: String?,
        operatorName: String?,
        wifiSsid: String?,
        dhcpServer: String?,
        interfaceName: String?,
        defaultGateway: String?,
        dnsServers: List<String>?
    ): String {
        val tr = transport?.trim()?.uppercase(Locale.ROOT) ?: ""
        if (tr.isEmpty() || tr == "NONE" || tr == "UNKNOWN") return ""
        if (tr == "CELLULAR") {
            return "CELLULAR|${norm(operatorCode)}|${norm(operatorName)}"
        }
        val dnsJoined = joinSortedDns(dnsServers)
        if (tr == "WIFI") {
            return "WIFI|${cleanSsid(wifiSsid)}|${norm(defaultGateway)}|${norm(dhcpServer)}|$dnsJoined"
        }
        return "$tr|${norm(interfaceName)}|${norm(defaultGateway)}|$dnsJoined"
    }

    fun formatDisplayLabel(sig: String?): String {
        if (sig.isNullOrBlank()) return ""
        val parts = sig.split('|')
        return when (parts.firstOrNull()) {
            "CELLULAR" -> {
                val op = parts.getOrNull(2)?.takeIf { it.isNotBlank() }
                    ?: parts.getOrNull(1)?.takeIf { it.isNotBlank() }
                    ?: "Mobile"
                "Cellular ($op)"
            }
            "WIFI" -> {
                val ssid = parts.getOrNull(1)?.takeIf { it.isNotBlank() }
                val gw = parts.getOrNull(2)?.takeIf { it.isNotBlank() }
                when {
                    ssid != null -> "Wi-Fi ($ssid)"
                    gw != null -> "Wi-Fi ($gw)"
                    else -> "Wi-Fi"
                }
            }
            else -> parts.firstOrNull()?.replaceFirstChar { it.uppercase() } ?: ""
        }
    }

    fun shouldTriggerRescan(
        vpnConnected: Boolean,
        autoAdaptEnabled: Boolean,
        previousVerifiedSig: String?,
        currentSig: String?
    ): Boolean {
        if (!vpnConnected || !autoAdaptEnabled) return false
        if (currentSig.isNullOrBlank() || previousVerifiedSig.isNullOrBlank()) return false
        return previousVerifiedSig != currentSig
    }

    fun lookupNetworkStrategy(existingJson: String?, sig: String?): String? {
        if (existingJson.isNullOrBlank() || sig.isNullOrBlank()) return null
        val trimmed = existingJson.trim()
        return try {
            if (trimmed.startsWith("[")) {
                val arr = org.json.JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    if (item.optString("k", "") == sig) {
                        return item.optString("v", "").takeIf { it.isNotEmpty() }
                    }
                }
                null
            } else {
                val obj = JSONObject(trimmed)
                if (!obj.has(sig)) return null
                obj.optString(sig, "").takeIf { it.isNotEmpty() }
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun updateNetworkStrategyMap(
        existingJson: String?,
        sig: String?,
        strategyId: String?,
        maxEntries: Int = 20
    ): String {
        if (sig.isNullOrBlank() || strategyId.isNullOrBlank()) {
            return existingJson ?: "[]"
        }
        val cap = maxEntries.coerceAtLeast(1)
        val ordered = mutableListOf<Pair<String, String>>()
        val trimmed = existingJson?.trim().orEmpty()
        if (trimmed.isNotEmpty()) {
            try {
                if (trimmed.startsWith("[")) {
                    val arr = org.json.JSONArray(trimmed)
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val k = item.optString("k", "")
                        val v = item.optString("v", "")
                        if (k.isNotEmpty() && v.isNotEmpty() && k != sig) {
                            ordered.add(k to v)
                        }
                    }
                } else {
                    val oldObj = JSONObject(trimmed)
                    val it = oldObj.keys()
                    while (it.hasNext()) {
                        val k = it.next()
                        val v = oldObj.optString(k, "")
                        if (k != sig && v.isNotEmpty()) {
                            ordered.add(k to v)
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        }
        ordered.add(sig to strategyId)
        val start = (ordered.size - cap).coerceAtLeast(0)
        return try {
            val out = org.json.JSONArray()
            for (i in start until ordered.size) {
                val (k, v) = ordered[i]
                out.put(JSONObject().put("k", k).put("v", v))
            }
            out.toString()
        } catch (_: Throwable) {
            "[]"
        }
    }
}
