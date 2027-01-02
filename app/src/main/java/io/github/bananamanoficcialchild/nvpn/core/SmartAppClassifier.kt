package io.github.bananamanoficcialchild.nvpn.core

/**
 * On-device Intelligent App Classifier & Natural-Language Mini AI Assistant for NVPN split tunneling.
 *
 * Combines:
 * 1. Android PackageManager metadata (`ApplicationInfo.category`, `FLAG_IS_GAME`).
 * 2. A growing curated library of exact packages, publisher prefixes, and EN/RU heuristics
 *    classifying each app's real-world behavior in Russia (`BREAKS_WITH_VPN`,
 *    `UNCHANGED_IN_RUSSIA`, `NEEDS_VPN_IN_RUSSIA`).
 * 3. A fast offline natural-language assistant supporting English & Russian commands
 *    (e.g. "deselect all games", "deselect every app that doesn't change its behavior in Russia",
 *    "only keep blocked apps and browsers", "exclude Russian banks and delivery").
 * 4. One-tap installed app-list export so users can share app lists from multiple phones to
 *    continuously expand [CURATED_EXACT_PACKAGES] in future NVPN updates.
 */
object SmartAppClassifier {
    // Mirrors android.content.pm.ApplicationInfo.CATEGORY_* so this class stays pure-Kotlin & unit-testable.
    const val CAT_UNDEFINED = -1
    const val CAT_GAME = 0
    const val CAT_AUDIO = 1
    const val CAT_VIDEO = 2
    const val CAT_IMAGE = 3
    const val CAT_SOCIAL = 4
    const val CAT_NEWS = 5
    const val CAT_MAPS = 6
    const val CAT_PRODUCTIVITY = 7

    enum class AppCategory(val shortLabel: String) {
        RUSSIAN_SERVICE("Russian service"),
        BANKING_FINANCE("Banking & Pay"),
        SHOPPING_DELIVERY("Shopping & Delivery"),
        GAME_UNBLOCKED("Game (works in RU)"),
        GAME_GEO_BLOCKED("Game (geo-blocked in RU)"),
        BLOCKED_VIDEO_AUDIO("Video & Music"),
        BLOCKED_SOCIAL("Social"),
        BLOCKED_AI_WORK("AI & Creative"),
        BLOCKED_MESSENGER("Messenger"),
        BROWSER("Browser"),
        LOCAL_UTILITY("Local utility"),
        OTHER_UNBLOCKED("General (works in RU)")
    }

    enum class RussiaBehavior {
        /** Russian banks, gov, marketplaces, Yandex — breaks or degrades behind VPN. */
        BREAKS_WITH_VPN,
        /** Local tools, unblocked games, global apps that behave identically in Russia. */
        UNCHANGED_IN_RUSSIA,
        /** Blocked, throttled, or geo-restricted in Russia — benefits from NVPN. */
        NEEDS_VPN_IN_RUSSIA
    }

    data class AppMetadata(
        val packageName: String,
        val label: String,
        val isSystem: Boolean = false,
        val androidCategory: Int = CAT_UNDEFINED,
        val isGameFlag: Boolean = false
    )

    data class Classification(
        val category: AppCategory,
        val russiaBehavior: RussiaBehavior
    )

    data class AiPlanGroup(
        val label: String,
        val routeViaNvpn: Boolean,
        val packages: List<String>
    )

    data class AiPlan(
        val summary: String,
        val setToDirect: Set<String>,
        val setToNvpn: Set<String>,
        val groups: List<AiPlanGroup>
    ) {
        val totalAffected: Int get() = setToDirect.size + setToNvpn.size
        val isEmpty: Boolean get() = totalAffected == 0
    }

    // -------------------------------------------------------------------------
    // Growing Curated App Library (v2 — expanded from user phone list: 220 apps)
    // -------------------------------------------------------------------------

    private val BANKING_PREFIXES = listOf(
        "ru.sberbank", "ru.sber", "com.sber",
        "com.idamob.tinkoff", "ru.tinkoff.", "ru.tbank.", "com.tbank.",
        "ru.alfabank.", "ru.vtb", "ru.vtb24.", "ru.gazprombank.",
        "ru.raiffeisen.", "ru.raiffeisennews", "ru.sovcom", "ru.halvacard",
        "ru.pochtabank.", "ru.psbank.", "ru.rosbank.", "ru.openbank.",
        "ru.mts.bank", "ru.ozon.bank", "ru.nspk.sbpay", "ru.nspk.mirpay",
        "ru.yoomoney", "ru.yoo.", "com.qiwi.", "ru.mw.", "ru.ubrr.",
        "ru.bspb.", "ru.akbars.", "ru.uralsib.", "ru.mkb.", "ru.rshb.",
        "ru.homecredit.", "ru.otpbank.", "ru.rencredit.", "ru.bcs.",
        "com.yandex.bank",
        "com.jccsmart", "com.google.android.apps.walletnfcrel",
        "com.revolut.", "com.paypal.", "com.binance.", "com.bybit.", "com.okinc."
    )

    private val SHOPPING_DELIVERY_PREFIXES = listOf(
        "ru.ozon.", "com.wildberries.", "ru.wildberries.", "com.avito.", "ru.avito.",
        "com.lamoda.", "ru.dns.", "ru.mvideo.", "ru.eldorado.", "ru.magnit.",
        "ru.pyaterochka.", "ru.perekrestok.", "ru.x5.", "ru.samokat.", "ru.sbcs.store",
        "ru.vprok.", "ru.lenta.", "ru.citilink.", "ru.cdek.", "ru.boxberry.", "ru.instamart",
        "ru.kuper", "ru.foodfox.", "ru.beru.", "ru.dodopizza.", "ru.dodo.",
        "com.apegroup.mcdonaldsrussia",
        "ru.vkusvill.", "ru.fixprice.", "ru.sportmaster.", "ru.detmir.", "ru.letu.",
        "ru.goldapple.", "ru.apteka.", "ru.eapteka.", "ru.yandex.taxi",
        "ru.yandex.lavka", "ru.yandex.eda", "ru.yandex.market", "com.alibaba.aliexpress",
        "ru.aliexpress.", "com.joom", "com.shein", "com.temu", "com.einnovation.temu",
        "com.amazon.mShop.", "com.wolt.android", "com.ideas2life.foodymobile",
        "com.lidl.eci.lidlplus", "com.mcdonalds.mobileapp", "com.larixon.bazaraki",
        "com.bestsecret.main", "com.niobiumlabs.android.apps.skroutz"
    )

    private val RUSSIAN_SERVICE_EXTRA_EXACT = listOf(
        "com.orgp.spbpodorozhnik"
    )

    private val GEO_BLOCKED_GAME_PREFIXES = listOf(
        "com.supercell.",       // Brawl Stars, Clash Royale, Clash of Clans, Hay Day, Squad Busters
        "com.nianticlabs.",     // Pokemon GO, Ingress
        "com.ea.gp.fifamobile", // EA Sports FC Mobile
        "com.ea.game.pvz",      // EA titles geo-restricted in RU
        "com.riotgames.",       // Riot Games mobile titles
        "com.nvidia.geforcenow",
        "com.playstation.remoteplay"
    )

    private val UNBLOCKED_GAME_PREFIXES = listOf(
        "com.mojang.minecraft",
        "com.roblox.client",
        "com.mihoyo.", "com.hoyoverse.",
        "com.tencent.ig", "com.pubg.", "com.krafton.",
        "com.dts.freefire", "com.garena.",
        "com.activision.callofduty",
        "com.valvesoftware.",
        "com.king.", "com.playrix.", "com.rovio.", "com.gameloft.",
        "com.kiloo.subwaysurf", "com.imangi.", "com.fingersoft.",
        "com.outfit7.", "com.innersloth.", "com.robtopx.geometryjump",
        "com.axlebolt.standoff2", "com.lesta.", "net.wargaming.",
        "com.gaijin.", "com.nekki.", "com.chucklefish.", "com.devolver.",
        "com.plarium.", "com.zynga.", "com.miniclip.", "com.voodoo.",
        "com.saygames.", "com.habby.", "com.azurgames.", "com.ketchapp."
    )

    private val BLOCKED_VIDEO_AUDIO_EXACT_OR_PREFIX = listOf(
        "com.google.android.youtube",
        "com.google.android.apps.youtube.",
        "com.google.android.videos",
        "app.revanced.android.youtube",
        "app.rvx.android.youtube",
        "org.schabi.newpipe",
        "com.newtube.",
        "io.github.aleixrodriala.arc.debug", // NewTube
        "io.github.bananamanoficcialchild.tubr",
        "com.netflix.mediaclient",
        "tv.twitch.android.app",
        "com.spotify.music",
        "com.spotify.lite",
        "com.soundcloud.android",
        "deezer.android.app",
        "com.aspiro.tidal",
        "com.crunchyroll.crunchyroid",
        "com.disney.disneyplus",
        "com.wbd.stream",
        "com.amazon.avod.",
        "com.vimeo.android.videoapp",
        "com.dailymotion.dailymotion"
    )

    private val BLOCKED_SOCIAL_EXACT_OR_PREFIX = listOf(
        "com.instagram.android",
        "com.instagram.barcelona", // Threads
        "com.facebook.katana",
        "com.facebook.lite",
        "com.facebook.orca",
        "com.twitter.android",
        "com.zhiliaoapp.musically", // TikTok
        "com.ss.android.ugc.trill", // TikTok Asia
        "com.linkedin.android",
        "com.pinterest",
        "com.snapchat.android",
        "com.patreon.android",
        "com.medium.reader",
        "com.quora.android",
        "com.tumblr",
        "xyz.blueskyweb.app",
        "com.reddit.frontpage"
    )

    private val BLOCKED_AI_WORK_EXACT_OR_PREFIX = listOf(
        "com.openai.chatgpt",
        "com.anthropic.claude",
        "com.google.android.apps.bard", // Google Gemini
        "com.antigravity.mobile",       // Antigravity
        "org.chromium.webapk.ae8f8c267b1a3a0e2_v2", // Antigravity WebAPK
        "ai.perplexity.app.android",
        "ai.manus.agents",              // Cue / Manus AI
        "com.suno.android",             // Suno AI
        "com.lemon.lvoverseas",         // CapCut
        "com.microsoft.copilot",
        "ai.x.grok",
        "ai.character.app",
        "com.canva.editor",
        "com.figma.mirror",
        "notion.id",
        "com.realtimeboard.miro",
        "com.grammarly.android.keyboard",
        "com.github.android",
        "com.atlassian.",
        "com.slack",
        "com.trello",
        "com.dropbox.android",
        "com.protonmail.", "ch.protonmail.", "me.proton.",
        "org.zwanoo.android.speedtest"  // Speedtest (blocked in RU)
    )

    private val BLOCKED_MESSENGER_EXACT_OR_PREFIX = listOf(
        "com.discord",
        "org.thoughtcrime.securesms", // Signal
        "com.viber.voip",
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "org.telegram.plus",
        "org.thunderdog.challegram", // Telegram X
        "tw.nekomimi.nekogram",
        "im.vector.app" // Element
    )

    private val BROWSER_EXACT_OR_PREFIX = listOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.chrome.canary",
        "org.mozilla.firefox",
        "org.mozilla.fenix",
        "org.mozilla.focus",
        "com.brave.browser",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.opera.gx",
        "com.microsoft.emmx",
        "com.vivaldi.browser",
        "com.duckduckgo.mobile.android",
        "com.sec.android.app.sbrowser",
        "mark.via.gp",
        "com.kiwibrowser.browser",
        "org.cromite.cromite",
        "com.mi.globalbrowser",
        "com.huawei.browser",
        "com.hihonor.browser"
    )

    private val LOCAL_UTILITY_PREFIXES = listOf(
        "llc.itdev.incy",
        "com.wireguard.android",
        "com.google.android.calculator",
        "com.google.android.deskclock",
        "com.google.android.calendar",
        "com.google.android.contacts",
        "com.google.android.dialer",
        "com.google.android.apps.messaging",
        "com.google.android.keep",
        "com.google.android.apps.nbu.files",
        "com.google.android.apps.photos",
        "com.google.android.apps.authenticator2",
        "com.google.android.GoogleCamera",
        "com.google.android.inputmethod.",
        "com.google.android.apps.recorder",
        "com.samsung.android.app.notes",
        "com.samsung.android.calendar",
        "com.samsung.android.dialer",
        "com.samsung.android.messaging",
        "com.sec.android.gallery3d",
        "com.sec.android.app.camera",
        "com.sec.android.app.clockpackage",
        "com.sec.android.app.popupcalculator",
        "com.sec.android.app.myfiles",
        "com.sec.android.easyMover",
        "com.xiaomi.smarthome",
        "com.tplink.iot",
        "com.wizconnected.wiz2",
        "com.yeelight.cherry",
        "com.sony.songpal.mdr",
        "com.nothing.smartcenter",
        "com.pg.oralb.oralbapp",
        "com.tuya.smart",
        "com.huawei.health",
        "com.hihonor.",
        "com.xiaomi.wearable",
        "com.huami.watch.hmwatchmanager",
        "com.samsung.android.oneconnect",
        "com.samsung.android.app.watchmanager",
        "com.microsoft.appmanager",
        "com.adobe.reader",
        "com.mxtech.videoplayer",
        "org.videolan.vlc",
        "com.maxmpz.audioplayer", // Poweramp
        "org.readera",
        "com.fbreader",
        "com.rarlab.rar",
        "ru.zdevs.zarchiver",
        "com.ghisler.android.TotalCommander",
        "com.alphainventor.filemanager",
        "com.opautoclicker.autoclicker",
        "xyz.zedler.patrick.tack",
        "com.apkmirror.helper.prod",
        "org.fdroid.fdroid",
        "com.energo.rnapp",
        "team.vcdesign.pulty",
        "com.touchtype.swiftkey",
        "com.teslacoilsw.launcher",
        "com.shazam.android"
    )

    private fun matchesAny(pkg: String, patterns: List<String>): Boolean =
        patterns.any { p ->
            val clean = p.lowercase()
            if (clean.endsWith(".")) pkg.startsWith(clean) else pkg == clean || pkg.startsWith("$clean.")
        }

    fun classify(app: AppMetadata): Classification {
        val pkg = app.packageName.trim().lowercase()
        val lbl = app.label.trim().lowercase()

        // 1. Banking & Payments (always direct)
        if (matchesAny(pkg, BANKING_PREFIXES)) {
            return Classification(AppCategory.BANKING_FINANCE, RussiaBehavior.BREAKS_WITH_VPN)
        }

        // 2. Shopping, Delivery & Taxi (always direct)
        if (matchesAny(pkg, SHOPPING_DELIVERY_PREFIXES)) {
            return Classification(AppCategory.SHOPPING_DELIVERY, RussiaBehavior.BREAKS_WITH_VPN)
        }

        // 3. Russian Services (Yandex, VK, Gosuslugi, carriers, local streaming — always direct)
        if (AppRoutingPolicy.isRussianServicePackage(pkg) || matchesAny(pkg, RUSSIAN_SERVICE_EXTRA_EXACT)) {
            return Classification(AppCategory.RUSSIAN_SERVICE, RussiaBehavior.BREAKS_WITH_VPN)
        }

        // 4. Geo-blocked Games in Russia (needs NVPN)
        if (matchesAny(pkg, GEO_BLOCKED_GAME_PREFIXES)) {
            return Classification(AppCategory.GAME_GEO_BLOCKED, RussiaBehavior.NEEDS_VPN_IN_RUSSIA)
        }

        // 5. Blocked Video / Audio / Streaming (needs NVPN)
        if (matchesAny(pkg, BLOCKED_VIDEO_AUDIO_EXACT_OR_PREFIX)) {
            return Classification(AppCategory.BLOCKED_VIDEO_AUDIO, RussiaBehavior.NEEDS_VPN_IN_RUSSIA)
        }

        // 6. Blocked Social Media (needs NVPN)
        if (matchesAny(pkg, BLOCKED_SOCIAL_EXACT_OR_PREFIX)) {
            return Classification(AppCategory.BLOCKED_SOCIAL, RussiaBehavior.NEEDS_VPN_IN_RUSSIA)
        }

        // 7. Geo-blocked AI & Work Tools (needs NVPN)
        if (matchesAny(pkg, BLOCKED_AI_WORK_EXACT_OR_PREFIX)) {
            return Classification(AppCategory.BLOCKED_AI_WORK, RussiaBehavior.NEEDS_VPN_IN_RUSSIA)
        }

        // 8. Blocked / Voice-Throttled Messengers (needs NVPN)
        if (matchesAny(pkg, BLOCKED_MESSENGER_EXACT_OR_PREFIX)) {
            return Classification(AppCategory.BLOCKED_MESSENGER, RussiaBehavior.NEEDS_VPN_IN_RUSSIA)
        }

        // 9. Global Browsers (route via NVPN for DPI-free browsing)
        if (matchesAny(pkg, BROWSER_EXACT_OR_PREFIX)) {
            return Classification(AppCategory.BROWSER, RussiaBehavior.NEEDS_VPN_IN_RUSSIA)
        }

        // 10. Unblocked Games (Android CATEGORY_GAME, FLAG_IS_GAME, or known publishers)
        if (app.isGameFlag || app.androidCategory == CAT_GAME || matchesAny(pkg, UNBLOCKED_GAME_PREFIXES)) {
            return Classification(AppCategory.GAME_UNBLOCKED, RussiaBehavior.UNCHANGED_IN_RUSSIA)
        }

        // 11. Local / Offline / Hardware Utilities
        if (matchesAny(pkg, LOCAL_UTILITY_PREFIXES) || isLocalUtilityByHeuristic(pkg, lbl)) {
            return Classification(AppCategory.LOCAL_UTILITY, RussiaBehavior.UNCHANGED_IN_RUSSIA)
        }

        // 12. Label/package heuristics for uncatalogued Russian banks or stores
        if (pkg.startsWith("ru.") || lbl.contains("банк") || lbl.contains("госуслуг")) {
            val cat = if (lbl.contains("банк") || pkg.contains("bank")) AppCategory.BANKING_FINANCE else AppCategory.RUSSIAN_SERVICE
            return Classification(cat, RussiaBehavior.BREAKS_WITH_VPN)
        }

        // 13. Other general apps (Google Drive/Docs/Maps, Office, etc. — work identically in Russia)
        return Classification(AppCategory.OTHER_UNBLOCKED, RussiaBehavior.UNCHANGED_IN_RUSSIA)
    }

    private fun isLocalUtilityByHeuristic(pkg: String, lbl: String): Boolean {
        val utilTokens = listOf(
            "camera", "gallery", "calculator", "clock", "alarm", "calendar", "contacts",
            "dialer", "notes", "notepad", "recorder", "flashlight", "torch", "compass",
            "filemanager", "files", "keyboard", "launcher", "weather", "scanner", "qr",
            "smarthome", "health", "fitness", "watch", "wearable",
            "камера", "галерея", "калькулятор", "часы", "будильник", "календарь",
            "контакты", "телефон", "заметки", "диктофон", "фонарик", "файлы",
            "клавиатура", "погода", "здоровье", "умный дом"
        )
        return utilTokens.any { t -> pkg.contains(t) || lbl.contains(t) }
    }

    // -------------------------------------------------------------------------
    // Natural-Language Mini AI Assistant (English + Russian)
    // -------------------------------------------------------------------------

    enum class QuickPreset {
        SMART_RU_OPTIMIZE,
        DESELECT_ALL_GAMES,
        DESELECT_UNCHANGED_IN_RU,
        DESELECT_RUSSIAN_APPS
    }

    fun buildPresetPlan(
        preset: QuickPreset,
        apps: List<AppMetadata>,
        includeSystemApps: Boolean = false
    ): AiPlan {
        val pool = apps.filter { includeSystemApps || !it.isSystem }
        return when (preset) {
            QuickPreset.SMART_RU_OPTIMIZE -> {
                val direct = linkedSetOf<String>()
                val nvpn = linkedSetOf<String>()
                val grouped = linkedMapOf<Pair<String, Boolean>, MutableList<String>>()
                for (app in pool) {
                    val c = classify(app)
                    val viaNvpn = c.russiaBehavior == RussiaBehavior.NEEDS_VPN_IN_RUSSIA
                    if (viaNvpn) nvpn.add(app.packageName) else direct.add(app.packageName)
                    grouped.getOrPut(c.category.shortLabel to viaNvpn) { mutableListOf() }.add(app.packageName)
                }
                AiPlan(
                    summary = "${nvpn.size} via NVPN · ${direct.size} Direct",
                    setToDirect = direct,
                    setToNvpn = nvpn,
                    groups = grouped.entries
                        .sortedByDescending { it.value.size }
                        .map { (k, v) -> AiPlanGroup(k.first, k.second, v) }
                )
            }
            QuickPreset.DESELECT_ALL_GAMES -> interpretPrompt("deselect all games", apps, includeSystemApps)
            QuickPreset.DESELECT_UNCHANGED_IN_RU -> interpretPrompt("deselect every app that doesn't change its behavior in Russia", apps, includeSystemApps)
            QuickPreset.DESELECT_RUSSIAN_APPS -> interpretPrompt("deselect russian apps", apps, includeSystemApps)
        }
    }

    fun interpretPrompt(
        rawPrompt: String,
        apps: List<AppMetadata>,
        includeSystemApps: Boolean = false
    ): AiPlan {
        val q = rawPrompt.trim().lowercase()
            .replace("’", "'")
            .replace("ё", "е")
        if (q.isEmpty()) {
            return AiPlan("Type a request or pick a preset", emptySet(), emptySet(), emptyList())
        }

        val pool = apps.filter { includeSystemApps || !it.isSystem }

        // Detect full smart optimization prompts
        if (hasAny(q, listOf("smart", "auto optimize", "optimize for russia", "best for russia", "умный", "оптимиз", "рекоменд"))) {
            return buildPresetPlan(QuickPreset.SMART_RU_OPTIMIZE, apps, includeSystemApps)
        }

        // Detect intent: ONLY_KEEP vs SET_DIRECT vs SET_NVPN
        val isOnlyKeep = hasAny(q, listOf("only keep", "keep only", "only enable", "only route", "only vpn", "оставь только", "только "))
        val isDeselect = !isOnlyKeep && hasAny(
            q,
            listOf(
                "deselect", "unselect", "uncheck", "exclude", "disable", "turn off", "off ",
                "bypass", "direct", "remove", "skip", "dont route", "don't route", "no vpn",
                "убери", "отключи", "исключи", "напрямую", "сними", "без vpn", "выключи"
            )
        )
        val isSelect = !isOnlyKeep && !isDeselect && hasAny(
            q,
            listOf(
                "select", "include", "enable", "turn on", "route", "use vpn", "use nvpn",
                "add ", "keep ", "включи", "выбери", "добавь", "через vpn", "через nvpn"
            )
        )
        // Default intent if user just types e.g. "games" or "apps that don't change in Russia" -> SET_DIRECT (exclude)
        val targetViaNvpn = isSelect || isOnlyKeep

        // Detect category selectors
        val wantUnchangedInRu = hasAny(
            q,
            listOf(
                "doesn't change", "doesnt change", "not change", "unchanged",
                "same in russia", "work in russia", "works in russia", "working in russia",
                "not blocked", "unblocked", "don't need vpn", "dont need vpn", "no difference",
                "не меняется", "не меняют", "работают в россии", "работает в россии",
                "не заблок", "без разницы"
            )
        )
        val wantAllGames = hasAny(q, listOf("all game", "every game", "все игр"))
        val wantGames = wantAllGames || hasAny(q, listOf("game", "gaming", "игр"))
        val keepBlockedGames = hasAny(q, listOf("except blocked", "except geo", "кроме заблок"))

        val wantRussian = hasAny(q, listOf("russian", "russia apps", "ru apps", "росси", "русск", "рф")) && !wantUnchangedInRu
        val wantBanks = hasAny(q, listOf("bank", "finance", "payment", "pay ", "банк", "финанс", "оплат"))
        val wantShopping = hasAny(q, listOf("shop", "market", "store", "delivery", "food", "taxi", "магаз", "маркет", "достав", "еда", "такси"))
        val wantUtilities = hasAny(q, listOf("utilit", "local", "offline", "tool", "camera", "clock", "smart home", "wearable", "оффлайн", "локальн", "утилит", "инструмент"))
        val wantBlocked = hasAny(q, listOf("blocked", "restricted", "censored", "throttled", "заблок", "огранич", "замедл")) && !wantUnchangedInRu
        val wantVideo = hasAny(q, listOf("video", "youtube", "stream", "music", "spotify", "видео", "ютуб", "музык"))
        val wantSocial = hasAny(q, listOf("social", "instagram", "facebook", "twitter", "tiktok", "соцсет", "инста"))
        val wantAi = hasAny(q, listOf(" ai", "ai ", "chatgpt", "claude", "gemini", "нейросет", " ии", "ии ")) || q == "ai" || q == "ии"
        val wantBrowsers = hasAny(q, listOf("browser", "chrome", "firefox", "браузер"))
        val wantMessengers = hasAny(q, listOf("messenger", "discord", "telegram", "whatsapp", "signal", "мессенджер", "дискорд", "телеграм"))

        val anyCategoryFlag = wantUnchangedInRu || wantGames || wantRussian || wantBanks ||
            wantShopping || wantUtilities || wantBlocked || wantVideo || wantSocial ||
            wantAi || wantBrowsers || wantMessengers

        // Extract specific brand/app tokens for fallback name matching (e.g. "deselect Yandex, Ozon")
        val stopWords = setOf(
            "deselect", "unselect", "uncheck", "exclude", "disable", "turn", "off", "on", "all",
            "every", "app", "apps", "application", "applications", "select", "include", "enable",
            "route", "direct", "vpn", "nvpn", "only", "keep", "the", "and", "or", "for", "from",
            "that", "which", "in", "with", "without", "my", "phone", "please", "remove", "add",
            "убери", "отключи", "исключи", "включи", "выбери", "все", "приложения", "приложение",
            "только", "оставь", "напрямую", "через", "для", "без", "или", "это", "что"
        )
        val nameTokens = Regex("[a-z0-9а-я]+").findAll(q)
            .map { it.value }
            .filter { it.length >= 3 && it !in stopWords }
            .toList()

        val matched = linkedListOf<Pair<AppMetadata, Classification>>()
        val unmatched = linkedListOf<Pair<AppMetadata, Classification>>()

        for (app in pool) {
            val c = classify(app)
            val catMatch = if (anyCategoryFlag) {
                (wantUnchangedInRu && c.russiaBehavior != RussiaBehavior.NEEDS_VPN_IN_RUSSIA) ||
                    (wantGames && (c.category == AppCategory.GAME_UNBLOCKED ||
                        (c.category == AppCategory.GAME_GEO_BLOCKED && (!keepBlockedGames && (wantAllGames || !isDeselect || true))))) ||
                    (wantRussian && (c.category == AppCategory.RUSSIAN_SERVICE || c.russiaBehavior == RussiaBehavior.BREAKS_WITH_VPN)) ||
                    (wantBanks && c.category == AppCategory.BANKING_FINANCE) ||
                    (wantShopping && c.category == AppCategory.SHOPPING_DELIVERY) ||
                    (wantUtilities && c.category == AppCategory.LOCAL_UTILITY) ||
                    (wantBlocked && c.russiaBehavior == RussiaBehavior.NEEDS_VPN_IN_RUSSIA) ||
                    (wantVideo && c.category == AppCategory.BLOCKED_VIDEO_AUDIO) ||
                    (wantSocial && c.category == AppCategory.BLOCKED_SOCIAL) ||
                    (wantAi && c.category == AppCategory.BLOCKED_AI_WORK) ||
                    (wantBrowsers && c.category == AppCategory.BROWSER) ||
                    (wantMessengers && c.category == AppCategory.BLOCKED_MESSENGER)
            } else {
                false
            }

            // Refine games when user explicitly asks to keep geo-blocked games
            val finalCatMatch = if (wantGames && keepBlockedGames && c.category == AppCategory.GAME_GEO_BLOCKED) {
                false
            } else {
                catMatch
            }

            val nameMatch = if (!anyCategoryFlag && nameTokens.isNotEmpty()) {
                val lbl = app.label.lowercase()
                val pkg = app.packageName.lowercase()
                nameTokens.any { tok -> lbl.contains(tok) || pkg.contains(tok) }
            } else {
                false
            }

            if (finalCatMatch || nameMatch) {
                matched.add(app to c)
            } else {
                unmatched.add(app to c)
            }
        }

        val setDirect = linkedSetOf<String>()
        val setNvpn = linkedSetOf<String>()
        val grouped = linkedMapOf<Pair<String, Boolean>, MutableList<String>>()

        if (isOnlyKeep) {
            for ((app, c) in matched) {
                setNvpn.add(app.packageName)
                grouped.getOrPut(c.category.shortLabel to true) { mutableListOf() }.add(app.packageName)
            }
            for ((app, c) in unmatched) {
                setDirect.add(app.packageName)
                grouped.getOrPut(c.category.shortLabel to false) { mutableListOf() }.add(app.packageName)
            }
        } else if (targetViaNvpn) {
            for ((app, c) in matched) {
                setNvpn.add(app.packageName)
                grouped.getOrPut(c.category.shortLabel to true) { mutableListOf() }.add(app.packageName)
            }
        } else {
            for ((app, c) in matched) {
                setDirect.add(app.packageName)
                grouped.getOrPut(c.category.shortLabel to false) { mutableListOf() }.add(app.packageName)
            }
        }

        val summary = when {
            setDirect.isEmpty() && setNvpn.isEmpty() -> "No matching apps found"
            setNvpn.isEmpty() -> "${setDirect.size} apps → Direct"
            setDirect.isEmpty() -> "${setNvpn.size} apps → NVPN"
            else -> "${setNvpn.size} via NVPN · ${setDirect.size} Direct"
        }

        return AiPlan(
            summary = summary,
            setToDirect = setDirect,
            setToNvpn = setNvpn,
            groups = grouped.entries
                .sortedByDescending { it.value.size }
                .map { (k, v) -> AiPlanGroup(k.first, k.second, v) }
        )
    }

    /**
     * Exports a clean, compact list of installed non-system apps for sharing & sorting into
     * NVPN's growing curated app library.
     */
    fun exportAppListForLibrary(apps: List<AppMetadata>, includeSystemApps: Boolean = false): String {
        val filtered = apps
            .filter { includeSystemApps || !it.isSystem }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
        val sb = StringBuilder()
        sb.appendLine("# NVPN Installed App List (${filtered.size} apps)")
        for (app in filtered) {
            val c = classify(app)
            val routeTag = if (c.russiaBehavior == RussiaBehavior.NEEDS_VPN_IN_RUSSIA) "NVPN" else "DIRECT"
            sb.appendLine("${app.label} | ${app.packageName} | ${c.category.shortLabel} | $routeTag")
        }
        return sb.toString().trimEnd()
    }

    private fun hasAny(text: String, needles: List<String>): Boolean =
        needles.any { text.contains(it) }

    private fun <T> linkedListOf(): MutableList<T> = ArrayList()
}
