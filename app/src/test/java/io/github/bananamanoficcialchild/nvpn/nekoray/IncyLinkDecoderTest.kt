package io.github.bananamanoficcialchild.nvpn.nekoray

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class IncyLinkDecoderTest {

    private val k1B64 = "9tQOoMioiZ18aC0Jug1BZd/is91F5rs+JcsjPPAMJGI="

    private fun encodeSyntheticIncyLink(url: String, name: String): String {
        val iv = ByteArray(12) { it.toByte() }
        val json = """{"n":"$name","url":"$url","v":1}"""
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(Base64.getDecoder().decode(k1B64), "AES"),
            GCMParameterSpec(128, iv)
        )
        val ctAndTag = cipher.doFinal(json.toByteArray(StandardCharsets.UTF_8))
        val wire = iv + ctAndTag
        val b64 = Base64.getUrlEncoder().withoutPadding().encodeToString(wire)
        return "incy://crypt1/$b64"
    }

    @Test
    fun parsesIncyCrypt1LinkWithDisplayName() {
        val link = encodeSyntheticIncyLink("https://sub.example.com/token123", "TestProvider VPN")
        val res = NekoUriParser.parseAny(link)
        assertTrue(res is NekoUriParser.ImportResult.SubscriptionUrl)
        val sub = res as NekoUriParser.ImportResult.SubscriptionUrl
        assertEquals("https://sub.example.com/token123", sub.url)
        assertEquals("TestProvider VPN", sub.suggestedName)
    }

    @Test
    fun unwrapsIncyImportAndAddLinks() {
        assertEquals(
            "https://sub.example.com/abc",
            NekoUriParser.unwrapDeepLink("incy://import/https://sub.example.com/abc")
        )
        assertEquals(
            "vless://uuid@host:443?security=tls#Node1",
            NekoUriParser.unwrapDeepLink("incy://add/vless://uuid@host:443?security=tls#Node1")
        )
    }
}
