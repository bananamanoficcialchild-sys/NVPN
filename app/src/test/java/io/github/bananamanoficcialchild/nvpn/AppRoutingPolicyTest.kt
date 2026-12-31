package io.github.bananamanoficcialchild.nvpn

import io.github.bananamanoficcialchild.nvpn.core.AppRoutingPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRoutingPolicyTest {
    private val selfPkg = "io.github.bananamanoficcialchild.nvpn"

    @Test
    fun russianPresetDetectsBanksMarketplacesGosuslugiYandexVkAndIgnoresBlockedApps() {
        val installed = listOf(
            selfPkg,
            "ru.beru.android",                   // Yandex Market
            "ru.yandex.taxi",                    // Yandex Go
            "ru.yandex.yandexmaps",              // Yandex Maps
            "com.yandex.browser",                // Yandex Browser
            "ru.sberbankmobile",                 // Sber
            "com.idamob.tinkoff.android",        // T-Bank / Tinkoff
            "ru.alfabank.mobile.android",        // Alfa
            "ru.vtb24.mobilebanking.android",    // VTB
            "ru.rostel",                         // Gosuslugi
            "ru.ozon.app.android",               // Ozon
            "com.wildberries.ru",                // Wildberries
            "com.vkontakte.android",             // VK
            "com.avito.android",                 // Avito
            "com.instagram.android",             // Blocked — MUST NOT be excluded
            "com.google.android.youtube",        // Blocked — MUST NOT be excluded
            "com.android.chrome",                // Browser — MUST NOT be excluded
            "org.telegram.messenger"             // Telegram — MUST NOT be excluded
        )

        val detected = AppRoutingPolicy.detectInstalledRussianApps(installed, selfPkg)
        assertEquals(13, detected.size)
        assertTrue("ru.beru.android" in detected)
        assertTrue("ru.sberbankmobile" in detected)
        assertTrue("com.idamob.tinkoff.android" in detected)
        assertTrue("ru.rostel" in detected)
        assertTrue("ru.ozon.app.android" in detected)
        assertTrue("com.wildberries.ru" in detected)
        assertTrue("com.vkontakte.android" in detected)
        assertFalse(selfPkg in detected)
        assertFalse("com.instagram.android" in detected)
        assertFalse("com.google.android.youtube" in detected)
        assertFalse("com.android.chrome" in detected)
        assertFalse("org.telegram.messenger" in detected)
    }

    @Test
    fun excludeModeAlwaysDisallowsSelfAndDirectApps() {
        val lists = AppRoutingPolicy.resolveVpnAppLists(
            tunnelMode = AppRoutingPolicy.TunnelMode.EXCLUDE_SELECTED,
            directPackages = setOf("ru.sberbankmobile", "ru.ozon.app.android"),
            includedPackages = setOf("com.instagram.android"),
            selfPackage = selfPkg
        )
        assertTrue(lists.allowedPackages.isEmpty())
        assertEquals(setOf(selfPkg, "ru.sberbankmobile", "ru.ozon.app.android"), lists.disallowedPackages)
    }

    @Test
    fun includeModeNeverIncludesSelfPackage() {
        val lists = AppRoutingPolicy.resolveVpnAppLists(
            tunnelMode = AppRoutingPolicy.TunnelMode.INCLUDE_ONLY,
            directPackages = setOf("ru.sberbankmobile"),
            includedPackages = setOf("com.instagram.android", selfPkg),
            selfPackage = selfPkg
        )
        assertTrue(lists.disallowedPackages.isEmpty())
        assertEquals(setOf("com.instagram.android"), lists.allowedPackages)
    }

    @Test
    fun rulesSerializationPreservesExtensibleExternalSocks5Hook() {
        val rules = mapOf(
            "ru.sberbankmobile" to AppRoutingPolicy.AppRouteRule("ru.sberbankmobile", AppRoutingPolicy.AppRouteMode.DIRECT),
            "org.telegram.messenger" to AppRoutingPolicy.AppRouteRule(
                "org.telegram.messenger",
                AppRoutingPolicy.AppRouteMode.EXTERNAL_SOCKS5,
                relayProfileId = "relay_eu_1"
            )
        )
        val json = AppRoutingPolicy.serializeRules(rules)
        val restored = AppRoutingPolicy.deserializeRules(json)
        assertEquals(rules, restored)
    }
}
