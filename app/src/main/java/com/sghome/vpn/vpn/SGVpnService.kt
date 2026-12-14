package com.sghome.vpn.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.SocketFactory
import com.sghome.vpn.MainActivity
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLDecoder
import javax.net.ssl.SSLSocketFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray

object VpnState {
    private val _isConnected = MutableStateFlow(false)
    val isConnected = _isConnected.asStateFlow()

    private val _statusMessage = MutableStateFlow("TAP TO CONNECT")
    val statusMessage = _statusMessage.asStateFlow()

    fun update(connected: Boolean, msg: String) {
        _isConnected.value = connected
        _statusMessage.value = msg
    }
}

class SGVpnService : VpnService() {

    companion object {
        const val ACTION_CONNECT = "com.sghome.vpn.ACTION_CONNECT"
        const val ACTION_DISCONNECT = "com.sghome.vpn.ACTION_DISCONNECT"
        const val EXTRA_CONFIG_URI = "extra_config_uri"
        const val EXTRA_CONFIG_NAME = "extra_config_name"
        const val EXTRA_DNS_IP = "extra_dns_ip"
        const val EXTRA_BYPASS_PACKAGES = "extra_bypass_packages"
        private const val CHANNEL_ID = "sghome_vpn_channel"
        private const val NOTIF_ID = 1001
        private const val TAG = "SGVpnService"
    }

    private var tunInterface: ParcelFileDescriptor? = null
    private var coreController: CoreController? = null
    private var sshSession: Session? = null
    private var localSocksServer: LocalSocks5Server? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                stopVpn()
                return START_NOT_STICKY
            }
            ACTION_CONNECT -> {
                val uri = intent.getStringExtra(EXTRA_CONFIG_URI) ?: ""
                val name = intent.getStringExtra(EXTRA_CONFIG_NAME) ?: "SG Home VPN"
                val dnsIp = intent.getStringExtra(EXTRA_DNS_IP)?.takeIf { it.isNotBlank() } ?: "1.1.1.1"
                val bypassList = intent.getStringArrayListExtra(EXTRA_BYPASS_PACKAGES) ?: arrayListOf()
                try {
                    startForeground(NOTIF_ID, buildNotification("Connecting to $name..."))
                } catch (t: Throwable) {
                    Log.e(TAG, "startForeground failed", t)
                }
                Thread {
                    startVpn(uri, name, dnsIp, bypassList)
                }.start()
            }
        }
        return START_STICKY
    }

    private fun startVpn(configUri: String, name: String, dnsIp: String = "1.1.1.1", bypassPackages: List<String> = emptyList()) {
        try {
            stopCoreOnly()
            VpnState.update(false, "CONNECTING...")

            val jsonConfig = if (configUri.trim().startsWith("ssh://", ignoreCase = true)) {
                startSshSocksTunnel(configUri.trim())
                XrayConfigBuilder.buildForLocalSocksProxy(10809, dnsIp)
            } else {
                XrayConfigBuilder.buildFromVlessUri(configUri, dnsIp)
            }

            val builder = Builder()
                .setSession(name)
                .setMtu(1500)
                .addAddress("10.0.0.2", 30)
                .addAddress("fd00:10:0::2", 126)
                .addDnsServer(dnsIp)
                .addDnsServer("8.8.8.8")
                .addDnsServer("2606:4700:4700::1111")
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)

            try {
                builder.addDisallowedApplication(packageName)
            } catch (_: Exception) {
            }
            for (pkg in bypassPackages) {
                if (pkg.isNotBlank() && pkg != packageName) {
                    try {
                        builder.addDisallowedApplication(pkg)
                    } catch (_: Exception) {
                    }
                }
            }

            tunInterface = builder.establish()
            val fd = tunInterface?.fd ?: throw IllegalStateException("Failed to establish TUN interface")

            Libv2ray.initCoreEnv(filesDir.absolutePath, "")
            val controller = Libv2ray.newCoreController(object : CoreCallbackHandler {
                override fun onEmitStatus(p0: Long, p1: String?): Long {
                    Log.d(TAG, "Core status [$p0]: $p1")
                    return 0L
                }

                override fun shutdown(): Long {
                    VpnState.update(false, "TAP TO CONNECT")
                    return 0L
                }

                override fun startup(): Long {
                    return 0L
                }
            })

            coreController = controller
            controller.startLoop(jsonConfig, fd)

            VpnState.update(true, "PROTECTED • $name")
            try {
                val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIF_ID, buildNotification("Connected • $name"))
            } catch (_: Throwable) {
            }
        } catch (t: Throwable) {
            Log.e(TAG, "VPN Start Error", t)
            VpnState.update(false, "ERROR: ${t.message ?: t.javaClass.simpleName}")
            stopVpn()
        }
    }

    private fun startSshSocksTunnel(sshUri: String) {
        val parsed = Uri.parse(sshUri)
        val userInfo = parsed.userInfo ?: throw IllegalArgumentException("Missing SSH username/password")
        val colonIdx = userInfo.indexOf(':')
        val rawUser = if (colonIdx >= 0) userInfo.substring(0, colonIdx) else userInfo
        val rawPass = if (colonIdx >= 0 && colonIdx + 1 < userInfo.length) userInfo.substring(colonIdx + 1) else ""
        val user = try { URLDecoder.decode(rawUser, "UTF-8") } catch (_: Exception) { rawUser }
        val pass = try { URLDecoder.decode(rawPass, "UTF-8") } catch (_: Exception) { rawPass }
        val rawHost = parsed.host ?: throw IllegalArgumentException("Missing SSH host")
        val host = rawHost.removePrefix("[").removeSuffix("]")
        val port = if (parsed.port > 0) parsed.port else 22
        val wsHost = parsed.getQueryParameter("host")?.takeIf { it.isNotBlank() }
            ?: parsed.getQueryParameter("sni")?.takeIf { it.isNotBlank() }
            ?: host
        val wsPath = parsed.getQueryParameter("path")?.takeIf { it.isNotBlank() } ?: "/"
        val useWsUpgrade = port == 80 || port == 8080 || port == 8880 || port == 443 ||
            parsed.getQueryParameter("type")?.equals("ws", ignoreCase = true) == true

        val jsch = JSch()
        val session = jsch.getSession(user, host, port).apply {
            setPassword(pass)
            setConfig("StrictHostKeyChecking", "no")
            setConfig("PreferredAuthentications", "password,keyboard-interactive")
            serverAliveInterval = 15000
            if (useWsUpgrade) {
                setSocketFactory(WebSocketUpgradeSocketFactory(wsHost, wsPath, useTls = (port == 443)))
            }
        }
        session.connect(15000)
        sshSession = session

        val socks = LocalSocks5Server(session, 10809)
        socks.start()
        localSocksServer = socks
    }

    private class WebSocketUpgradeSocketFactory(
        private val wsHost: String,
        private val wsPath: String,
        private val useTls: Boolean
    ) : SocketFactory {
        override fun createSocket(host: String, port: Int): Socket {
            val baseSocket = Socket()
            baseSocket.connect(InetSocketAddress(host, port), 10000)
            baseSocket.soTimeout = 10000
            val socket: Socket = if (useTls) {
                (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(baseSocket, host, port, true)
            } else {
                baseSocket
            }
            val out = socket.getOutputStream()
            val pbIn = PushbackInputStream(socket.getInputStream(), 16)
            val req = "GET $wsPath HTTP/1.1\r\n" +
                "Host: $wsHost\r\n" +
                "Upgrade: websocket\r\n" +
                "Connection: Upgrade\r\n\r\n"
            out.write(req.toByteArray(Charsets.US_ASCII))
            out.flush()

            // Consume one or more HTTP response blocks (e.g. 101 + 200 Connection Established)
            for (attempt in 0 until 4) {
                val peek = ByteArray(5)
                var readCount = 0
                while (readCount < 5) {
                    val r = pbIn.read(peek, readCount, 5 - readCount)
                    if (r == -1) break
                    readCount += r
                }
                if (readCount > 0) pbIn.unread(peek, 0, readCount)
                val prefix = String(peek, 0, readCount, Charsets.US_ASCII)
                if (!prefix.startsWith("HTTP/")) break

                val headerBuf = StringBuilder()
                var prev4 = ""
                while (true) {
                    val b = pbIn.read()
                    if (b == -1) throw IllegalStateException("SSH WebSocket closed during handshake")
                    val ch = b.toChar()
                    headerBuf.append(ch)
                    prev4 = (prev4 + ch).takeLast(4)
                    if (prev4 == "\r\n\r\n") break
                    if (headerBuf.length > 8192) throw IllegalStateException("HTTP header too large")
                }
                Log.d(TAG, "SSH WS Handshake [$attempt]: ${headerBuf.toString().lineSequence().firstOrNull()}")
            }
            socket.soTimeout = 0
            return object : Socket() {
                override fun getInputStream(): InputStream = pbIn
                override fun getOutputStream(): OutputStream = socket.getOutputStream()
                override fun close() = socket.close()
                override fun isClosed(): Boolean = socket.isClosed
                override fun isConnected(): Boolean = socket.isConnected
                override fun setSoTimeout(timeout: Int) { socket.soTimeout = timeout }
                override fun getSoTimeout(): Int = socket.soTimeout
                override fun setTcpNoDelay(on: Boolean) { socket.tcpNoDelay = on }
            }
        }

        override fun getInputStream(socket: Socket): InputStream = socket.getInputStream()
        override fun getOutputStream(socket: Socket): OutputStream = socket.getOutputStream()
    }

    private fun stopCoreOnly() {
        try {
            if (coreController?.getIsRunning() == true) {
                coreController?.stopLoop()
            }
        } catch (_: Exception) {
        }
        coreController = null
        try {
            localSocksServer?.stop()
        } catch (_: Exception) {
        }
        localSocksServer = null
        try {
            sshSession?.disconnect()
        } catch (_: Exception) {
        }
        sshSession = null
        try {
            tunInterface?.close()
        } catch (_: Exception) {
        }
        tunInterface = null
    }

    private fun stopVpn() {
        stopCoreOnly()
        VpnState.update(false, "TAP TO CONNECT")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopCoreOnly()
        VpnState.update(false, "TAP TO CONNECT")
        super.onDestroy()
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    private fun buildNotification(text: String): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "SG Home VPN",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val disconnectIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, SGVpnService::class.java).apply { action = ACTION_DISCONNECT },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        return builder
            .setContentTitle("SG Home VPN")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(openIntent)
            .addAction(
                Notification.Action.Builder(
                    null,
                    "Disconnect",
                    disconnectIntent
                ).build()
            )
            .setOngoing(true)
            .build()
    }
}
