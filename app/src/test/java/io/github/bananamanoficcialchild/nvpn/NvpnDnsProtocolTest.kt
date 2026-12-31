package io.github.bananamanoficcialchild.nvpn

import io.github.bananamanoficcialchild.nvpn.dns.NvpnDnsProxy
import io.github.bananamanoficcialchild.nvpn.dns.NvpnDnsResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

class NvpnDnsProtocolTest {
    @Test
    fun verifiedRussianDnsOrderExcludesQuad9DohAndMullvad() {
        assertEquals(
            listOf(
                "https://94.140.14.14/dns-query",
                "https://8.8.8.8/dns-query",
                "https://208.67.222.222/dns-query",
                "https://94.140.15.15/dns-query",
                "https://8.8.4.4/dns-query",
                "https://208.67.220.220/dns-query",
                "https://1.1.1.1/dns-query",
                "https://1.0.0.1/dns-query"
            ),
            NvpnDnsResolver.DOH_ENDPOINTS
        )
        assertFalse(NvpnDnsResolver.DOH_ENDPOINTS.any { "9.9.9.9" in it || "mullvad" in it })
        assertEquals(listOf("94.140.14.14", "9.9.9.9", "8.8.8.8", "1.1.1.1"), NvpnDnsResolver.DOT_SERVERS)
        assertEquals(listOf("8.8.8.8", "94.140.14.14", "9.9.9.9", "1.1.1.1"), NvpnDnsResolver.TCP_DNS_SERVERS)
    }

    @Test
    fun encodesParsesAndSuppressesAaaaWithCleanNoError() {
        val raw = NvpnDnsResolver.withTransactionId(
            NvpnDnsResolver.encodeDnsQuery("www.youtube.com", NvpnDnsResolver.QTYPE_AAAA),
            0x42AB
        )
        val q = NvpnDnsResolver.parseQuestion(raw)
        assertNotNull(q)
        assertEquals(0x42AB, q!!.txId)
        assertEquals("www.youtube.com", q.qname)
        assertEquals(NvpnDnsResolver.QTYPE_AAAA, q.qtype)

        val resolver = NvpnDnsResolver()
        val reply = resolver.resolveWireQuery(raw)
        assertTrue(reply.size >= 12)
        // TxID preserved, QR=1, RCODE=0 (NOERROR), ANCOUNT=0
        assertEquals(0x42, reply[0].toInt() and 0xFF)
        assertEquals(0xAB, reply[1].toInt() and 0xFF)
        assertTrue((reply[2].toInt() and 0x80) != 0)
        assertEquals(0, reply[3].toInt() and 0x0F)
        assertEquals(0, ((reply[6].toInt() and 0xFF) shl 8) or (reply[7].toInt() and 0xFF))
    }

    @Test
    fun localDnsProxyAnswersUdpAaaaSuppressionOnLoopback() {
        val proxy = NvpnDnsProxy(NvpnDnsResolver())
        val port = proxy.start()
        try {
            assertTrue(port > 0)
            val query = NvpnDnsResolver.withTransactionId(
                NvpnDnsResolver.encodeDnsQuery("instagram.com", NvpnDnsResolver.QTYPE_AAAA),
                0x1337
            )
            DatagramSocket().use { client ->
                client.soTimeout = 3_000
                val loopback = InetAddress.getByName("127.0.0.1")
                client.send(DatagramPacket(query, query.size, loopback, port))
                val buf = ByteArray(512)
                val respPkt = DatagramPacket(buf, buf.size)
                client.receive(respPkt)
                assertTrue(respPkt.length >= 12)
                assertEquals(0x13, buf[0].toInt() and 0xFF)
                assertEquals(0x37, buf[1].toInt() and 0xFF)
                assertEquals(0, buf[3].toInt() and 0x0F) // NOERROR
            }
        } finally {
            proxy.stop()
        }
    }
}
