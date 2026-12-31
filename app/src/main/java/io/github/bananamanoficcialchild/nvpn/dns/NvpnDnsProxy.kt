package io.github.bananamanoficcialchild.nvpn.dns

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Local loopback DNS proxy (UDP + TCP on 127.0.0.1:<port>) fed by hev-socks5-tunnel's
 * in-tunnel DNS intercept hook. Routes every DNS query from VPN-routed apps through
 * [NvpnDnsResolver]'s verified Russian DoH -> DoT -> TCP:53 cascade with zero UDP:53
 * carrier hijacking and zero IPv6 leaks.
 */
class NvpnDnsProxy(
    private val resolver: NvpnDnsResolver
) {
    private val running = AtomicBoolean(false)
    private var udpSocket: DatagramSocket? = null
    private var tcpServer: ServerSocket? = null
    private var workerPool: ExecutorService? = null
    private var udpThread: Thread? = null
    private var tcpThread: Thread? = null

    @Volatile
    var boundPort: Int = -1
        private set

    @Synchronized
    fun start(): Int {
        if (running.get() && boundPort > 0) return boundPort

        val loopback = InetAddress.getByName("127.0.0.1")
        val udp = DatagramSocket(0, loopback)
        val port = udp.localPort
        // Best-effort bind TCP on the exact same port so virtual TCP:53 redirects work seamlessly too.
        val tcp = try {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(loopback, port))
            }
        } catch (_: IOException) {
            null
        }

        udpSocket = udp
        tcpServer = tcp
        boundPort = port
        running.set(true)

        val pool = Executors.newCachedThreadPool { r ->
            Thread(r, "nvpn-dns-worker").apply { isDaemon = true }
        }
        workerPool = pool

        udpThread = Thread({ runUdpLoop(udp, pool) }, "nvpn-dns-udp").apply {
            isDaemon = true
            start()
        }
        if (tcp != null) {
            tcpThread = Thread({ runTcpLoop(tcp, pool) }, "nvpn-dns-tcp").apply {
                isDaemon = true
                start()
            }
        }
        return port
    }

    @Synchronized
    fun stop() {
        running.set(false)
        boundPort = -1
        try { udpSocket?.close() } catch (_: Throwable) {}
        try { tcpServer?.close() } catch (_: Throwable) {}
        udpSocket = null
        tcpServer = null
        workerPool?.shutdownNow()
        workerPool = null
        udpThread = null
        tcpThread = null
    }

    fun clearCache() {
        resolver.clearCache()
    }

    private fun runUdpLoop(socket: DatagramSocket, pool: ExecutorService) {
        val buf = ByteArray(1500)
        while (running.get() && !socket.isClosed) {
            try {
                val pkt = DatagramPacket(buf, buf.size)
                socket.receive(pkt)
                val query = pkt.data.copyOfRange(pkt.offset, pkt.offset + pkt.length)
                val clientAddr = pkt.address
                val clientPort = pkt.port
                pool.execute {
                    try {
                        val reply = resolver.resolveWireQuery(query)
                        if (reply.isNotEmpty() && !socket.isClosed) {
                            val out = DatagramPacket(reply, reply.size, clientAddr, clientPort)
                            socket.send(out)
                        }
                    } catch (_: Throwable) {
                    }
                }
            } catch (_: IOException) {
                if (!running.get()) break
            }
        }
    }

    private fun runTcpLoop(server: ServerSocket, pool: ExecutorService) {
        while (running.get() && !server.isClosed) {
            try {
                val client = server.accept()
                pool.execute { handleTcpClient(client) }
            } catch (_: IOException) {
                if (!running.get()) break
            }
        }
    }

    private fun handleTcpClient(client: Socket) {
        client.use { s ->
            try {
                s.soTimeout = 5_000
                val dis = DataInputStream(s.inputStream)
                val dos = DataOutputStream(s.outputStream)
                val len = dis.readUnsignedShort()
                if (len in 12..4096) {
                    val query = ByteArray(len)
                    dis.readFully(query)
                    val reply = resolver.resolveWireQuery(query)
                    if (reply.isNotEmpty()) {
                        dos.writeShort(reply.size)
                        dos.write(reply)
                        dos.flush()
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }
}
