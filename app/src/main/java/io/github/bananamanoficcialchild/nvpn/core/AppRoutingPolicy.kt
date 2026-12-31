package io.github.bananamanoficcialchild.nvpn.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure-Kotlin per-app split tunneling policy and Russian app auto-detection.
 *
 * Designed with an extensible [AppRouteMode] enum so each app can be set to:
 * - [AppRouteMode.BYPASS_DPI]: route through NVPN's local ciadpi DPI-splitting engine
 * - [AppRouteMode.DIRECT]: bypass the VPN tunnel at the Android OS level (zero overhead)
 * - [AppRouteMode.EXTERNAL_SOCKS5]: reserved hook for future external SOCKS5 / MASQUE relay
 *   profiles (e.g. for hard IP-blocked apps like Telegram)
 */
object AppRoutingPolicy {
    enum class TunnelMode(val key: String) {
        /** Default: route ALL apps through NVPN except apps marked Direct. */
        EXCLUDE_SELECTED("exclude"),
        /** Include-only: route ONLY apps marked Bypass through NVPN. */
        INCLUDE_ONLY("include");

        companion object {
            fun fromKey(key: String?): TunnelMode =
                entries.firstOrNull { it.key == key } ?: EXCLUDE_SELECTED
        }
    }

    enum class AppRouteMode(val key: String) {
        BYPASS_DPI("bypass_dpi"),
        DIRECT("direct"),
        /** Reserved extensible hook for future per-app external SOCKS5/MASQUE relay profiles. */
        EXTERNAL_SOCKS5("external_socks5");

        companion object {
            fun fromKey(key: String?): AppRouteMode =
                entries.firstOrNull { it.key == key } ?: BYPASS_DPI
        }
    }

    data class RelayProfile(
        val id: String,
        val name: String,
        val host: String,
        val port: Int,
        val protocol: String = "socks5" // Future: "socks5" | "masque"
    )

    data class AppRouteRule(
        val packageName: String,
        val mode: AppRouteMode,
        val relayProfileId: String? = null
    )

    /**
     * Exact package names & package prefixes for major Russian services that should stay 100%
     * direct (Russian banks, Gosuslugi, marketplaces, Yandex ecosystem, VK/Mail, telecoms,
     * delivery, classifieds, and local streaming).
     */
    val RUSSIAN_PACKAGE_PREFIXES: List<String> = listOf(
        // Yandex ecosystem (Market, Go, Maps, Browser, Lavka, Eda, Music, Mail, Start, Key, Disk)
        "ru.yandex.",
        "com.yandex.",
        // Sber ecosystem (SberBank Online, SberPay, SberMarket/Kuper, MegaMarket, SberSound)
        "ru.sberbank",
        "ru.sber",
        "com.sber",
        "ru.instamart",
        "ru.kuper",
        // T-Bank / Tinkoff
        "com.idamob.tinkoff",
        "ru.tinkoff.",
        "ru.tbank.",
        "com.tbank.",
        // Alfa-Bank, VTB, Gazprombank, Raiffeisen, Sovcombank, Pochta Bank, PSB, Rosbank, Otkritie, SBP
        "ru.alfabank.",
        "ru.vtb",
        "ru.vtb24.",
        "ru.gazprombank.",
        "ru.raiffeisen.",
        "ru.raiffeisennews",
        "ru.sovcom",
        "ru.halvacard",
        "ru.pochtabank.",
        "ru.psbank.",
        "ru.rosbank.",
        "ru.openbank.",
        "ru.mts.bank",
        "ru.ozon.bank",
        "ru.nspk.sbpay",
        "ru.nspk.mirpay",
        "ru.yoomoney",
        "ru.yoo.",
        // Gosuslugi & Russian government / tax / city services
        "ru.rostel",
        "ru.gosuslugi.",
        "ru.nalog.",
        "ru.mos.",
        "ru.russianpost.",
        "ru.rzd.",
        "ru.aeroflot.",
        // Marketplaces & retail (Ozon, Wildberries, Avito, Lamoda, DNS, M.Video, Eldorado, Magnits, X5)
        "ru.ozon.",
        "com.wildberries.",
        "ru.wildberries.",
        "com.avito.",
        "ru.avito.",
        "com.lamoda.",
        "ru.dns.",
        "ru.mvideo.",
        "ru.eldorado.",
        "ru.magnit.",
        "ru.pyaterochka.",
        "ru.perekrestok.",
        "ru.x5.",
        "ru.samokat.",
        "ru.vprok.",
        "ru.lenta.",
        "ru.citilink.",
        "ru.cdek.",
        "ru.boxberry.",
        "ru.cian.",
        "ru.domclick.",
        // VK / Mail.ru / OK.ru / RuStore / Rutube / Kinopoisk / 2GIS
        "com.vkontakte.",
        "com.vk.",
        "ru.vk.",
        "ru.mail.",
        "ru.ok.",
        "ru.rustore.",
        "ru.rutube.",
        "ru.kinopoisk",
        "ru.dublgis.",
        "com.duolingo.ru", // not matching regular duolingo
        "ru.ivi.",
        "ru.more.play",
        "ru.okko.",
        "ru.wink.",
        "ru.premier.",
        "ru.litres.",
        "ru.headhunter.",
        "ru.hh.",
        // Russian mobile carriers & ISPs (MTS, MegaFon, Beeline, T2/Tele2, Rostelecom, Yota)
        "ru.mts.",
        "ru.megafon.",
        "ru.beeline.",
        "ru.tele2.",
        "ru.t2.",
        "ru.rt.",
        "ru.yota.",
        "ru.domru."
    )

    val RUSSIAN_EXACT_PACKAGES: Set<String> = setOf(
        "ru.beru.android",
        "ru.sberbankmobile",
        "com.idamob.tinkoff.android",
        "ru.alfabank.mobile.android",
        "ru.vtb24.mobilebanking.android",
        "ru.rostel",
        "ru.ozon.app.android",
        "com.wildberries.ru",
        "com.avito.android",
        "com.vkontakte.android",
        "ru.ok.android",
        "ru.mail.mailapp",
        "ru.dublgis.dgismobile",
        "ru.yandex.taxi",
        "ru.yandex.yandexmaps",
        "ru.yandex.yandexnavi",
        "ru.yandex.music",
        "ru.yandex.mail",
        "ru.yandex.disk",
        "ru.yandex.searchplugin",
        "com.yandex.browser",
        "ru.foodfox.client",
        "ru.kinopoisk",
        "ru.rutube.app",
        "ru.vk.store",
        "ru.nspk.sbpay",
        "ru.nspk.mirpay"
    )

    fun isRussianServicePackage(packageName: String): Boolean {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return false
        if (pkg in RUSSIAN_EXACT_PACKAGES) return true
        return RUSSIAN_PACKAGE_PREFIXES.any { prefix ->
            pkg == prefix.removeSuffix(".") || pkg.startsWith(prefix)
        }
    }

    /**
     * Auto-detects all installed Russian services from [installedPackages] while never selecting
     * NVPN's own package.
     */
    fun detectInstalledRussianApps(installedPackages: Collection<String>, selfPackage: String): Set<String> {
        val result = linkedSetOf<String>()
        for (pkg in installedPackages) {
            if (pkg != selfPackage && isRussianServicePackage(pkg)) {
                result.add(pkg)
            }
        }
        return result
    }

    /**
     * Computes which packages should be passed to VpnService.Builder:
     * - In [TunnelMode.EXCLUDE_SELECTED]: returns `disallowedPackages` (ALWAYS includes [selfPackage]
     *   plus every app marked DIRECT) and empty `allowedPackages`.
     * - In [TunnelMode.INCLUDE_ONLY]: returns `allowedPackages` (apps marked BYPASS_DPI, NEVER
     *   including [selfPackage]) and empty `disallowedPackages`.
     */
    data class VpnBuilderAppLists(
        val allowedPackages: Set<String>,
        val disallowedPackages: Set<String>
    )

    fun resolveVpnAppLists(
        tunnelMode: TunnelMode,
        directPackages: Set<String>,
        includedPackages: Set<String>,
        selfPackage: String
    ): VpnBuilderAppLists {
        return when (tunnelMode) {
            TunnelMode.EXCLUDE_SELECTED -> {
                val disallowed = linkedSetOf<String>()
                disallowed.add(selfPackage)
                for (pkg in directPackages) {
                    if (pkg.isNotBlank()) disallowed.add(pkg)
                }
                VpnBuilderAppLists(allowedPackages = emptySet(), disallowedPackages = disallowed)
            }
            TunnelMode.INCLUDE_ONLY -> {
                val allowed = linkedSetOf<String>()
                for (pkg in includedPackages) {
                    if (pkg.isNotBlank() && pkg != selfPackage) {
                        allowed.add(pkg)
                    }
                }
                VpnBuilderAppLists(allowedPackages = allowed, disallowedPackages = emptySet())
            }
        }
    }

    fun serializeRules(rules: Map<String, AppRouteRule>): String {
        val arr = JSONArray()
        for ((_, rule) in rules.entries.sortedBy { it.key }) {
            val obj = JSONObject()
            obj.put("pkg", rule.packageName)
            obj.put("mode", rule.mode.key)
            if (!rule.relayProfileId.isNullOrBlank()) {
                obj.put("relay", rule.relayProfileId)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    fun deserializeRules(json: String?): Map<String, AppRouteRule> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            val arr = JSONArray(json)
            val out = linkedMapOf<String, AppRouteRule>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val pkg = obj.optString("pkg", "").trim()
                if (pkg.isEmpty()) continue
                val mode = AppRouteMode.fromKey(obj.optString("mode", ""))
                val relay = obj.optString("relay", "").takeIf { it.isNotBlank() }
                out[pkg] = AppRouteRule(pkg, mode, relay)
            }
            out
        } catch (_: Throwable) {
            emptyMap()
        }
    }
}
