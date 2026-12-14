package com.sghome.vpn.vpn

import com.jcraft.jsch.ChannelDirectTCPIP
import com.jcraft.jsch.Session
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class LocalSocks5Server(
    private val sshSession: Session,
    val port: Int = 10809
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()

    fun start() {
        running.set(true)
        serverSocket = ServerSocket(port, 64, InetAddress.getByName("127.0.0.1"))
        pool.execute {
            while (running.get()) {
                try {
                    val client = serverSocket?.accept() ?: break
                    pool.execute { handleClient(client) }
                } catch (_: Exception) {
                    if (!running.get()) break
                }
            }
        }
    }

    fun stop() {
        running.set(false)
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        pool.shutdownNow()
    }

    private fun handleClient(client: Socket) {
        var channel: ChannelDirectTCPIP? = null
        try {
            client.soTimeout = 30000
            val inp = client.getInputStream()
            val out = client.getOutputStream()

            // SOCKS5 Greeting: [VER, NMETHODS, METHODS...]
            val ver = inp.read()
            val nMethods = inp.read()
            if (ver != 5 || nMethods <= 0) {
                client.close()
                return
            }
            val methods = ByteArray(nMethods)
            readFully(inp, methods)
            // No auth (0x00)
            out.write(byteArrayOf(0x05, 0x00))
            out.flush()

            // SOCKS5 Request: [VER, CMD, RSV, ATYP, DST.ADDR, DST.PORT]
            val reqHead = ByteArray(4)
            readFully(inp, reqHead)
            if (reqHead[1].toInt() != 1) { // Only CONNECT (0x01)
                out.write(byteArrayOf(0x05, 0x07, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                client.close()
                return
            }

            val atyp = reqHead[3].toInt() and 0xFF
            val destHost: String = when (atyp) {
                1 -> {
                    val ip = ByteArray(4)
                    readFully(inp, ip)
                    InetAddress.getByAddress(ip).hostAddress ?: ""
                }
                3 -> {
                    val len = inp.read()
                    val domain = ByteArray(len)
                    readFully(inp, domain)
                    String(domain, Charsets.UTF_8)
                }
                4 -> {
                    val ip6 = ByteArray(16)
                    readFully(inp, ip6)
                    InetAddress.getByAddress(ip6).hostAddress ?: ""
                }
                else -> {
                    client.close()
                    return
                }
            }

            val portBytes = ByteArray(2)
            readFully(inp, portBytes)
            val destPort = ((portBytes[0].toInt() and 0xFF) shl 8) or (portBytes[1].toInt() and 0xFF)

            channel = sshSession.openChannel("direct-tcpip") as ChannelDirectTCPIP
            channel.setHost(destHost)
            channel.setPort(destPort)
            val chIn = channel.inputStream
            val chOut = channel.outputStream
            channel.connect(10000)

            // Reply success
            out.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
            out.flush()
            client.soTimeout = 0

            val t1 = pool.submit { pipe(inp, chOut) }
            pipe(chIn, out)
            t1.cancel(true)
        } catch (_: Exception) {
        } finally {
            try { channel?.disconnect() } catch (_: Exception) {}
            try { client.close() } catch (_: Exception) {}
        }
    }

    private fun pipe(inp: InputStream, out: OutputStream) {
        try {
            val buf = ByteArray(16384)
            while (running.get()) {
                val n = inp.read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
                out.flush()
            }
        } catch (_: Exception) {
        }
    }

    private fun readFully(inp: InputStream, buf: ByteArray) {
        var off = 0
        while (off < buf.size) {
            val n = inp.read(buf, off, buf.size - off)
            if (n < 0) throw IllegalStateException("Unexpected EOF")
            off += n
        }
    }
}
