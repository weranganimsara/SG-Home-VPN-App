package com.sghome.vpn.data

import com.sghome.vpn.model.UserConfig
import com.sghome.vpn.model.UserProfile
import com.sghome.vpn.vpn.VpnState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.URL

object ApiClient {
    const val BASE_URL = "https://paid.sghome.space"
    const val GOOGLE_WEB_CLIENT_ID = "969244062002-touv3vb2smah0auloirfcgb3gja3m9j5.apps.googleusercontent.com"

    data class AuthResult(
        val token: String,
        val profile: UserProfile
    )

    suspend fun loginWithGoogle(idToken: String): Result<AuthResult> = withContext(Dispatchers.IO) {
        try {
            val url = URL("$BASE_URL/api/auth/google")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                connectTimeout = 15000
                readTimeout = 15000
                doOutput = true
            }

            val body = JSONObject().put("credential", idToken).toString()
            OutputStreamWriter(conn.outputStream).use { it.write(body) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = BufferedReader(InputStreamReader(stream)).use { it.readText() }
            val json = JSONObject(text)

            if (code !in 200..299 || !json.optBoolean("success", false)) {
                return@withContext Result.failure(Exception(json.optString("error", "Google sign-in failed ($code)")))
            }

            val token = json.getString("token")
            val userObj = json.getJSONObject("user")
            val profile = UserProfile(
                email = userObj.optString("email", ""),
                name = userObj.optString("name", "SG Home User"),
                picture = userObj.optString("picture", "")
            )
            Result.success(AuthResult(token, profile))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchUserConfigs(jwtToken: String): Result<List<UserConfig>> = withContext(Dispatchers.IO) {
        try {
            val url = URL("$BASE_URL/api/user/dashboard")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Authorization", "Bearer $jwtToken")
                connectTimeout = 15000
                readTimeout = 15000
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = BufferedReader(InputStreamReader(stream)).use { it.readText() }
            val json = JSONObject(text)

            if (code !in 200..299 || !json.optBoolean("success", false)) {
                return@withContext Result.failure(Exception(json.optString("error", "Failed to load configs ($code)")))
            }

            val arr = json.optJSONArray("configs")
            val list = mutableListOf<UserConfig>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val status = obj.optString("paymentStatus", "")
                    if (status.equals("Paid", ignoreCase = true) || status.equals("Success", ignoreCase = true)) {
                        list.add(
                            UserConfig(
                                orderId = obj.optString("orderId", ""),
                                username = obj.optString("username", ""),
                                network = obj.optString("network", "SG Home VPN"),
                                plan = obj.optString("plan", ""),
                                paymentStatus = status,
                                vlessConfig = obj.optString("vlessConfig", ""),
                                subUrl = obj.optString("subUrl", ""),
                                expiryDate = obj.optString("expiryDate", "").take(10)
                            )
                        )
                    }
                }
            }
            Result.success(list)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun openTunnelAwareConnection(url: URL): HttpURLConnection {
        return if (VpnState.isConnected.value) {
            val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", 10808))
            url.openConnection(proxy) as HttpURLConnection
        } else {
            url.openConnection() as HttpURLConnection
        }
    }

    suspend fun measurePingMs(host: String = "1.1.1.1", port: Int = 443): Int = withContext(Dispatchers.IO) {
        try {
            val start = System.currentTimeMillis()
            if (VpnState.isConnected.value) {
                val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", 10808))
                Socket(proxy).use { socket ->
                    socket.connect(InetSocketAddress.createUnresolved(host, port), 5000)
                }
            } else {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), 4000)
                }
            }
            (System.currentTimeMillis() - start).toInt().coerceAtLeast(1)
        } catch (_: Exception) {
            -1
        }
    }

    suspend fun measureDownloadMbps(onProgress: (Double) -> Unit = {}): Double = withContext(Dispatchers.IO) {
        val urls = listOf(
            "https://speed.cloudflare.com/__down?bytes=25000000",
            "https://cdn.jsdelivr.net/npm/three@0.160.0/build/three.min.js",
            "https://paid.sghome.space/"
        )
        for (target in urls) {
            var totalBytes = 0L
            var startNs = 0L
            try {
                val url = URL(target)
                val conn = openTunnelAwareConnection(url).apply {
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android)")
                    setRequestProperty("Accept-Encoding", "identity")
                    setRequestProperty("Connection", "close")
                    instanceFollowRedirects = true
                    connectTimeout = 8000
                    readTimeout = 12000
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    conn.disconnect()
                    continue
                }
                startNs = System.nanoTime()
                var lastReportNs = startNs
                try {
                    conn.inputStream.use { input ->
                        val buf = ByteArray(16384)
                        while (true) {
                            val read = input.read(buf)
                            if (read == -1) break
                            totalBytes += read
                            val nowNs = System.nanoTime()
                            if (nowNs - lastReportNs >= 250_000_000L) {
                                val sec = (nowNs - startNs) / 1_000_000_000.0
                                if (sec > 0.1) onProgress((totalBytes * 8.0) / (sec * 1_000_000.0))
                                lastReportNs = nowNs
                            }
                            if ((nowNs - startNs) > 7_000_000_000L) break
                        }
                    }
                } catch (readErr: Exception) {
                    android.util.Log.w("SpeedTest", "DL partial $target bytes=$totalBytes: ${readErr.message}")
                } finally {
                    conn.disconnect()
                }
                val elapsedSec = (System.nanoTime() - startNs) / 1_000_000_000.0
                if (totalBytes > 0L && elapsedSec > 0.0) {
                    val finalMbps = (totalBytes * 8.0) / (elapsedSec * 1_000_000.0)
                    onProgress(finalMbps)
                    return@withContext finalMbps
                }
            } catch (e: Exception) {
                android.util.Log.e("SpeedTest", "DL err $target: ${e.message}")
            }
        }
        0.0
    }

    suspend fun measureUploadMbps(onProgress: (Double) -> Unit = {}): Double = withContext(Dispatchers.IO) {
        val chunk = ByteArray(256 * 1024) { 0x41 }
        val startNs = System.nanoTime()
        var totalUploaded = 0L
        var lastMbps = 0.0
        for (round in 0 until 6) {
            if ((System.nanoTime() - startNs) > 5_000_000_000L) break
            try {
                val url = URL("https://speed.cloudflare.com/__up")
                val conn = openTunnelAwareConnection(url).apply {
                    requestMethod = "POST"
                    doOutput = true
                    setFixedLengthStreamingMode(chunk.size)
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android)")
                    setRequestProperty("Content-Type", "application/octet-stream")
                    setRequestProperty("Connection", "close")
                    connectTimeout = 8000
                    readTimeout = 10000
                }
                conn.outputStream.use { out ->
                    out.write(chunk)
                    out.flush()
                }
                val code = conn.responseCode
                conn.disconnect()
                if (code in 200..299) {
                    totalUploaded += chunk.size
                    val sec = (System.nanoTime() - startNs) / 1_000_000_000.0
                    if (sec > 0.1) {
                        lastMbps = (totalUploaded * 8.0) / (sec * 1_000_000.0)
                        onProgress(lastMbps)
                    }
                } else break
            } catch (e: Exception) {
                android.util.Log.e("SpeedTest", "UL err: ${e.message}")
                break
            }
        }
        lastMbps
    }
}

// Helper extension on ApiClient via top-level functions for Public IP & Jitter
object NetworkInspector {
    suspend fun fetchPublicIp(): String = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val url = java.net.URL("https://api.ipify.org?format=json")
            val conn = ApiClient.openTunnelAwareConnection(url).apply {
                connectTimeout = 6000
                readTimeout = 6000
            }
            val text = java.io.BufferedReader(java.io.InputStreamReader(conn.inputStream)).use { it.readText() }
            org.json.JSONObject(text).optString("ip", "Unavailable")
        } catch (_: Exception) {
            "Unavailable"
        }
    }

    suspend fun measurePingAndJitter(host: String = "1.1.1.1", port: Int = 443): Pair<Int, Int> {
        val hosts = listOf(host, "8.8.8.8", "paid.sghome.space")
        for (h in hosts) {
            val samples = mutableListOf<Int>()
            repeat(3) {
                val p = ApiClient.measurePingMs(h, port)
                if (p > 0) samples.add(p)
            }
            if (samples.isNotEmpty()) {
                val avg = samples.average().toInt()
                val jitter = if (samples.size > 1) {
                    samples.zipWithNext { a, b -> kotlin.math.abs(a - b) }.average().toInt()
                } else 0
                return avg to jitter
            }
        }
        return -1 to 0
    }
}
