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
}
