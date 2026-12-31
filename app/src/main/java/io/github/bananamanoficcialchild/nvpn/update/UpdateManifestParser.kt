package io.github.bananamanoficcialchild.nvpn.update

import org.json.JSONObject

/**
 * Pure-Kotlin parser for NVPN's GitHub Release update manifest (`nvpn.json`) and GitHub Releases
 * API fallback. Supports TUBR's dual-channel model (stable public releases + optional opt-in
 * `package.developer` channel).
 */
object UpdateManifestParser {
    data class UpdateInfo(
        val versionName: String,
        val versionCode: Int,
        val downloadUrl: String,
        val downloadSizeBytes: Long,
        val changelog: List<String>,
        val isDeveloperBuild: Boolean
    )

    fun parseNvpnManifest(
        jsonText: String,
        currentVersionCode: Int,
        preferredAbis: List<String>,
        developerUpdatesEnabled: Boolean
    ): UpdateInfo? {
        return try {
            val root = JSONObject(jsonText)
            val pkg = root.optJSONObject("package") ?: return null

            // Check optional developer channel first if user opted in.
            if (developerUpdatesEnabled) {
                val dev = pkg.optJSONObject("developer")
                if (dev != null) {
                    val devCode = dev.optInt("versionCode", -1)
                    val devName = dev.optString("versionName", "")
                    val highestPublic = findHighestPublicVersionCode(root)
                    if (devCode > currentVersionCode && devCode > highestPublic && devName.isNotBlank()) {
                        val (url, size) = pickAbiAsset(dev, preferredAbis)
                        if (url != null) {
                            return UpdateInfo(
                                versionName = devName,
                                versionCode = devCode,
                                downloadUrl = url,
                                downloadSizeBytes = size,
                                changelog = readStringList(dev, "changelog"),
                                isDeveloperBuild = true
                            )
                        }
                    }
                }
            }

            // Standard public channel: find highest versionCode entry in root.
            var bestName: String? = null
            var bestCode = -1
            var bestEntry: JSONObject? = null
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (k == "package") continue
                val entry = root.optJSONObject(k) ?: continue
                if (entry.optBoolean("developerOnly", false)) continue
                val vc = entry.optInt("versionCode", -1)
                if (vc > bestCode) {
                    bestCode = vc
                    bestName = k
                    bestEntry = entry
                }
            }
            if (bestCode <= currentVersionCode || bestName == null || bestEntry == null) {
                return null
            }
            val (url, size) = pickAbiAsset(pkg, preferredAbis)
            if (url == null) return null

            UpdateInfo(
                versionName = bestName,
                versionCode = bestCode,
                downloadUrl = url,
                downloadSizeBytes = size,
                changelog = readStringList(bestEntry, "changelog"),
                isDeveloperBuild = false
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun findHighestPublicVersionCode(root: JSONObject): Int {
        var max = -1
        val keys = root.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k == "package") continue
            val entry = root.optJSONObject(k) ?: continue
            if (entry.optBoolean("developerOnly", false)) continue
            val vc = entry.optInt("versionCode", -1)
            if (vc > max) max = vc
        }
        return max
    }

    private fun pickAbiAsset(pkgObj: JSONObject, preferredAbis: List<String>): Pair<String?, Long> {
        for (abi in preferredAbis) {
            val url = firstUrl(pkgObj, "downloadUrlList_$abi")
            if (url != null) {
                return url to pkgObj.optLong("downloadSize_$abi", 0L)
            }
        }
        val universal = firstUrl(pkgObj, "downloadUrlList")
        return universal to pkgObj.optLong("downloadSize", 0L)
    }

    private fun firstUrl(obj: JSONObject, key: String): String? {
        val arr = obj.optJSONArray(key) ?: return null
        if (arr.length() == 0) return null
        return arr.optString(0, "").takeIf { it.startsWith("https://") }
    }

    private fun readStringList(obj: JSONObject, key: String): List<String> {
        val arr = obj.optJSONArray(key) ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "")
                if (s.isNotBlank()) add(s)
            }
        }
    }
}
