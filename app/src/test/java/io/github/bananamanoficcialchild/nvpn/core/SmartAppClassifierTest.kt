package io.github.bananamanoficcialchild.nvpn.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartAppClassifierTest {

    private val sampleApps = listOf(
        SmartAppClassifier.AppMetadata("ru.sberbankmobile", "СберБанк"),
        SmartAppClassifier.AppMetadata("ru.ozon.app.android", "Ozon"),
        SmartAppClassifier.AppMetadata("ru.yandex.taxi", "Yandex Go"),
        SmartAppClassifier.AppMetadata("com.mojang.minecraftpe", "Minecraft", androidCategory = SmartAppClassifier.CAT_GAME, isGameFlag = true),
        SmartAppClassifier.AppMetadata("com.supercell.brawlstars", "Brawl Stars", androidCategory = SmartAppClassifier.CAT_GAME, isGameFlag = true),
        SmartAppClassifier.AppMetadata("com.example.indiegame", "Space Drift", androidCategory = SmartAppClassifier.CAT_GAME, isGameFlag = true),
        SmartAppClassifier.AppMetadata("com.google.android.calculator", "Calculator"),
        SmartAppClassifier.AppMetadata("com.google.android.youtube", "YouTube"),
        SmartAppClassifier.AppMetadata("com.instagram.android", "Instagram"),
        SmartAppClassifier.AppMetadata("com.openai.chatgpt", "ChatGPT"),
        SmartAppClassifier.AppMetadata("com.discord", "Discord"),
        SmartAppClassifier.AppMetadata("com.android.chrome", "Chrome")
    )

    @Test
    fun deselectAllGamesSelectsEveryGameToDirect() {
        val plan = SmartAppClassifier.interpretPrompt("deselect all games", sampleApps)
        assertTrue(plan.setToNvpn.isEmpty())
        assertTrue("com.mojang.minecraftpe" in plan.setToDirect)
        assertTrue("com.supercell.brawlstars" in plan.setToDirect)
        assertTrue("com.example.indiegame" in plan.setToDirect)
        assertFalse("com.google.android.youtube" in plan.setToDirect)
        assertFalse("ru.sberbankmobile" in plan.setToDirect)
    }

    @Test
    fun deselectAppsUnchangedInRussiaKeepsBlockedAppsAndBrowsers() {
        val plan = SmartAppClassifier.interpretPrompt(
            "deselect every app that doesn't change its behavior in Russia",
            sampleApps
        )
        assertTrue("ru.sberbankmobile" in plan.setToDirect)
        assertTrue("ru.ozon.app.android" in plan.setToDirect)
        assertTrue("com.mojang.minecraftpe" in plan.setToDirect)
        assertTrue("com.google.android.calculator" in plan.setToDirect)

        assertFalse("com.google.android.youtube" in plan.setToDirect)
        assertFalse("com.instagram.android" in plan.setToDirect)
        assertFalse("com.openai.chatgpt" in plan.setToDirect)
        assertFalse("com.discord" in plan.setToDirect)
        assertFalse("com.android.chrome" in plan.setToDirect)
        assertFalse("com.supercell.brawlstars" in plan.setToDirect)
    }

    @Test
    fun smartRuPresetSplitsAppsAccurately() {
        val plan = SmartAppClassifier.buildPresetPlan(SmartAppClassifier.QuickPreset.SMART_RU_OPTIMIZE, sampleApps)
        assertTrue("com.google.android.youtube" in plan.setToNvpn)
        assertTrue("com.instagram.android" in plan.setToNvpn)
        assertTrue("com.openai.chatgpt" in plan.setToNvpn)
        assertTrue("com.android.chrome" in plan.setToNvpn)
        assertTrue("com.supercell.brawlstars" in plan.setToNvpn)

        assertTrue("ru.sberbankmobile" in plan.setToDirect)
        assertTrue("ru.ozon.app.android" in plan.setToDirect)
        assertTrue("com.mojang.minecraftpe" in plan.setToDirect)
        assertTrue("com.google.android.calculator" in plan.setToDirect)
    }

    @Test
    fun russianLanguagePromptsWork() {
        val gamesRu = SmartAppClassifier.interpretPrompt("Убери все игры", sampleApps)
        assertEquals(3, gamesRu.setToDirect.size)

        val onlyBlockedRu = SmartAppClassifier.interpretPrompt("Оставь только заблокированные и браузеры", sampleApps)
        assertTrue("com.google.android.youtube" in onlyBlockedRu.setToNvpn)
        assertTrue("com.android.chrome" in onlyBlockedRu.setToNvpn)
        assertTrue("ru.sberbankmobile" in onlyBlockedRu.setToDirect)
        assertTrue("com.mojang.minecraftpe" in onlyBlockedRu.setToDirect)
    }

    @Test
    fun exportAppListIncludesAllNonSystemApps() {
        val exported = SmartAppClassifier.exportAppListForLibrary(sampleApps)
        assertTrue(exported.contains("YouTube | com.google.android.youtube"))
        assertTrue(exported.contains("Minecraft | com.mojang.minecraftpe"))
        assertTrue(exported.contains("СберБанк | ru.sberbankmobile"))
    }

    @Test
    fun userPhoneLibraryEntriesClassifyCorrectly() {
        val cases = listOf(
            SmartAppClassifier.AppMetadata("io.github.aleixrodriala.arc.debug", "NewTube") to SmartAppClassifier.RussiaBehavior.NEEDS_VPN_IN_RUSSIA,
            SmartAppClassifier.AppMetadata("com.lemon.lvoverseas", "CapCut") to SmartAppClassifier.RussiaBehavior.NEEDS_VPN_IN_RUSSIA,
            SmartAppClassifier.AppMetadata("com.suno.android", "Suno") to SmartAppClassifier.RussiaBehavior.NEEDS_VPN_IN_RUSSIA,
            SmartAppClassifier.AppMetadata("ai.manus.agents", "Cue") to SmartAppClassifier.RussiaBehavior.NEEDS_VPN_IN_RUSSIA,
            SmartAppClassifier.AppMetadata("com.antigravity.mobile", "Antigravity") to SmartAppClassifier.RussiaBehavior.NEEDS_VPN_IN_RUSSIA,
            SmartAppClassifier.AppMetadata("org.zwanoo.android.speedtest", "Speedtest") to SmartAppClassifier.RussiaBehavior.NEEDS_VPN_IN_RUSSIA,
            SmartAppClassifier.AppMetadata("com.nvidia.geforcenow", "GeForce NOW") to SmartAppClassifier.RussiaBehavior.NEEDS_VPN_IN_RUSSIA,
            SmartAppClassifier.AppMetadata("com.playstation.remoteplay", "PS Remote Play") to SmartAppClassifier.RussiaBehavior.NEEDS_VPN_IN_RUSSIA,
            SmartAppClassifier.AppMetadata("com.google.android.videos", "Google TV") to SmartAppClassifier.RussiaBehavior.NEEDS_VPN_IN_RUSSIA,
            SmartAppClassifier.AppMetadata("com.apegroup.mcdonaldsrussia", "Вкусно – и точка") to SmartAppClassifier.RussiaBehavior.BREAKS_WITH_VPN,
            SmartAppClassifier.AppMetadata("com.orgp.spbpodorozhnik", "Подорожник") to SmartAppClassifier.RussiaBehavior.BREAKS_WITH_VPN,
            SmartAppClassifier.AppMetadata("com.yandex.bank", "Yandex Pay") to SmartAppClassifier.RussiaBehavior.BREAKS_WITH_VPN,
            SmartAppClassifier.AppMetadata("com.jccsmart", "JCCsmart") to SmartAppClassifier.RussiaBehavior.BREAKS_WITH_VPN,
            SmartAppClassifier.AppMetadata("com.wolt.android", "Wolt") to SmartAppClassifier.RussiaBehavior.BREAKS_WITH_VPN,
            SmartAppClassifier.AppMetadata("com.einnovation.temu", "Temu") to SmartAppClassifier.RussiaBehavior.BREAKS_WITH_VPN,
            SmartAppClassifier.AppMetadata("llc.itdev.incy", "INCY") to SmartAppClassifier.RussiaBehavior.UNCHANGED_IN_RUSSIA,
            SmartAppClassifier.AppMetadata("com.wireguard.android", "WireGuard") to SmartAppClassifier.RussiaBehavior.UNCHANGED_IN_RUSSIA,
            SmartAppClassifier.AppMetadata("com.hihonor.health", "Honor Health") to SmartAppClassifier.RussiaBehavior.UNCHANGED_IN_RUSSIA
        )
        for ((app, expected) in cases) {
            assertEquals("Wrong behavior for ${app.label} (${app.packageName})", expected, SmartAppClassifier.classify(app).russiaBehavior)
        }
        assertEquals(
            SmartAppClassifier.AppCategory.BANKING_FINANCE,
            SmartAppClassifier.classify(SmartAppClassifier.AppMetadata("com.yandex.bank", "Yandex Pay")).category
        )
    }
}
