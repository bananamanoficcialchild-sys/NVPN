package io.github.bananamanoficcialchild.nvpn

import io.github.bananamanoficcialchild.nvpn.update.UpdateManifestParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManifestParserTest {
    private val sampleManifest = """
        {
          "package": {
            "downloadUrlList_arm64-v8a": ["https://github.com/bananamanoficcialchild-sys/NVPN/releases/download/v1.1.0/NVPN_1.1.0_arm64-v8a.apk"],
            "downloadSize_arm64-v8a": 8500000,
            "downloadUrlList": ["https://github.com/bananamanoficcialchild-sys/NVPN/releases/download/v1.1.0/NVPN_1.1.0_universal.apk"],
            "downloadSize": 14000000,
            "developer": {
              "versionName": "1.2.0-dev",
              "versionCode": 10200,
              "downloadUrlList_arm64-v8a": ["https://github.com/bananamanoficcialchild-sys/NVPN/releases/download/v1.2.0-dev/NVPN_1.2.0-dev_arm64-v8a.apk"],
              "downloadSize_arm64-v8a": 8600000,
              "changelog": ["Experimental probe build"]
            }
          },
          "1.1.0": {
            "versionCode": 10100,
            "changelog": ["Improved split tunneling"]
          }
        }
    """.trimIndent()

    @Test
    fun selectsMatchingAbiForPublicUpdateAndHidesDevBuildByDefault() {
        val info = UpdateManifestParser.parseNvpnManifest(
            jsonText = sampleManifest,
            currentVersionCode = 10000,
            preferredAbis = listOf("arm64-v8a", "armeabi-v7a"),
            developerUpdatesEnabled = false
        )
        assertNotNull(info)
        assertEquals("1.1.0", info!!.versionName)
        assertEquals(10100, info.versionCode)
        assertFalse(info.isDeveloperBuild)
        assertTrue(info.downloadUrl.endsWith("NVPN_1.1.0_arm64-v8a.apk"))
    }

    @Test
    fun fallsBackToUniversalWhenAbiNotListedAndPromotesDevWhenOptedIn() {
        val fallback = UpdateManifestParser.parseNvpnManifest(
            jsonText = sampleManifest,
            currentVersionCode = 10000,
            preferredAbis = listOf("x86_64"),
            developerUpdatesEnabled = false
        )
        assertNotNull(fallback)
        assertTrue(fallback!!.downloadUrl.endsWith("NVPN_1.1.0_universal.apk"))

        val dev = UpdateManifestParser.parseNvpnManifest(
            jsonText = sampleManifest,
            currentVersionCode = 10100,
            preferredAbis = listOf("arm64-v8a"),
            developerUpdatesEnabled = true
        )
        assertNotNull(dev)
        assertEquals("1.2.0-dev", dev!!.versionName)
        assertTrue(dev.isDeveloperBuild)

        val upToDate = UpdateManifestParser.parseNvpnManifest(
            jsonText = sampleManifest,
            currentVersionCode = 10100,
            preferredAbis = listOf("arm64-v8a"),
            developerUpdatesEnabled = false
        )
        assertNull(upToDate)
    }
}
