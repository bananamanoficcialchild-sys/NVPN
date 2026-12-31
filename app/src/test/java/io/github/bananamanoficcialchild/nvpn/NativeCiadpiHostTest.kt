package io.github.bananamanoficcialchild.nvpn

import io.github.bananamanoficcialchild.nvpn.core.NativeCiadpi
import io.github.bananamanoficcialchild.nvpn.core.NvpnStrategies
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.EOFException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger

/**
 * Host JNI integration test for NVPN's native libciadpi.so.
 * Verifies all Top 5 strategies (including --tubr-mss 128), real SOCKS5 tunneling through
 * libciadpi.so, JNI VpnService.protect(fd) callback invocation, and clean stop/restart cycles.
 */
class NativeCiadpiHostTest {
    @Test
    fun allFiveStrategiesStartProxyLoopbackAndInvokeProtectCallback() {
        assumeTrue("Host libciadpi.so not loaded in java.library.path", NativeCiadpi.isAvailable())

        val protectCalls = AtomicInteger(0)
        NativeCiadpi.setSocketProtector { fd ->
            protectCalls.incrementAndGet()
            fd >= 0
        }

        try {
            // Start a local loopback TCP echo server.
            ServerSocket(0, 8, InetAddress.getByName("127.0.0.1")).use { echoServer ->
                val echoPort = echoServer.localPort
                val acceptThread = Thread({
                    while (!echoServer.isClosed) {
                        try {
                            val client = echoServer.accept()
                            Thread({
                                client.use { s ->
                                    val buf = ByteArray(1024)
                                    val input = s.getInputStream()
                                    val output = s.getOutputStream()
                                    while (true) {
                                        val n = input.read(buf)
                                        if (n <= 0) break
                                        output.write(buf, 0, n)
                                        output.flush()
                                    }
                                }
                            }).start()
                        } catch (_: Throwable) {
                            break
                        }
                    }
                }, "nvpn-echo-srv").apply {
                    isDaemon = true
                    start()
                }

                for (strategy in NvpnStrategies.ALL) {
                    val proxyPort = NativeCiadpi.startStrategy(strategy.id)
                    assertTrue("Expected valid port for ${strategy.id}, got $proxyPort", proxyPort > 0)

                    // Perform a real SOCKS5 IPv4 CONNECT to 127.0.0.1:echoPort via libciadpi.so!
                    val payload = "NVPN_DPI_OK_${strategy.id}".toByteArray()
                    val echoed = socks5Echo(proxyPort, echoPort, payload)
                    assertArrayEquals("SOCKS5 echo mismatch for ${strategy.id}", payload, echoed)

                    NativeCiadpi.stop()
                }

                assertTrue(
                    "Expected JNI protectSocketFromNative callback to fire for all 5 outbound connects, got ${protectCalls.get()}",
                    protectCalls.get() >= NvpnStrategies.ALL.size
                )
            }
        } finally {
            NativeCiadpi.stop()
            NativeCiadpi.setSocketProtector(null)
        }
    }

    private fun socks5Echo(proxyPort: Int, targetPort: Int, payload: ByteArray): ByteArray {
        Socket().use { sock ->
            sock.soTimeout = 5_000
            sock.connect(InetSocketAddress("127.0.0.1", proxyPort), 3_000)
            val out = sock.getOutputStream()
            val input = sock.getInputStream()

            // SOCKS5 Greeting: VER=5, NMETHODS=1, NO_AUTH=0
            out.write(byteArrayOf(0x05, 0x01, 0x00))
            out.flush()
            val greet = readFully(input, 2)
            assertEquals(0x05, greet[0].toInt() and 0xFF)
            assertEquals(0x00, greet[1].toInt() and 0xFF)

            // SOCKS5 CONNECT to 127.0.0.1:targetPort
            val req = byteArrayOf(
                0x05, 0x01, 0x00, 0x01,
                127, 0, 0, 1,
                ((targetPort ushr 8) and 0xFF).toByte(),
                (targetPort and 0xFF).toByte()
            )
            out.write(req)
            out.flush()

            val hdr = readFully(input, 4)
            assertEquals(0x05, hdr[0].toInt() and 0xFF)
            assertEquals(0x00, hdr[1].toInt() and 0xFF)
            val skipLen = when (hdr[3].toInt() and 0xFF) {
                0x01 -> 6
                0x04 -> 18
                else -> 6
            }
            readFully(input, skipLen)

            out.write(payload)
            out.flush()
            return readFully(input, payload.size)
        }
    }

    private fun readFully(input: InputStream, len: Int): ByteArray {
        val buf = ByteArray(len)
        var pos = 0
        while (pos < len) {
            val n = input.read(buf, pos, len - pos)
            if (n < 0) throw EOFException("Unexpected EOF at $pos/$len")
            pos += n
        }
        return buf
    }
}
