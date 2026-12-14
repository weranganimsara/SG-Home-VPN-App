package com.sghome.vpn.vpn

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder

object XrayConfigBuilder {

    fun buildFromVlessUri(rawUri: String, dnsIp: String = "1.1.1.1"): String {
        val uriStr = rawUri.trim()
        require(uriStr.startsWith("vless://", ignoreCase = true)) {
            "Only vless:// configs are supported by Xray engine right now."
        }

        val parsed = Uri.parse(uriStr)
        val uuid = parsed.userInfo ?: throw IllegalArgumentException("Missing UUID in VLESS link")
        val rawHost = parsed.host ?: throw IllegalArgumentException("Missing host in VLESS link")
        val host = rawHost.removePrefix("[").removeSuffix("]")
        val port = if (parsed.port > 0) parsed.port else 443

        fun q(key: String, default: String = ""): String {
            val v = parsed.getQueryParameter(key) ?: return default
            return try {
                URLDecoder.decode(v, "UTF-8")
            } catch (_: Exception) {
                v
            }
        }

        val encryption = q("encryption", "none").ifBlank { "none" }
        val flow = q("flow", "")
        val network = q("type", "tcp").ifBlank { "tcp" }
        val security = q("security", "none").ifBlank { "none" }

        val userObj = JSONObject().apply {
            put("id", uuid)
            put("encryption", encryption)
            if (flow.isNotBlank()) put("flow", flow)
        }

        val vnextObj = JSONObject().apply {
            put("address", host)
            put("port", port)
            put("users", JSONArray().put(userObj))
        }

        val streamSettings = JSONObject().apply {
            put("network", network)
            put("security", security)

            when (network.lowercase()) {
                "ws" -> {
                    val wsHost = q("host", "")
                    val wsPath = q("path", "/").ifBlank { "/" }
                    put("wsSettings", JSONObject().apply {
                        put("path", wsPath)
                        if (wsHost.isNotBlank()) {
                            put("host", wsHost)
                            put("headers", JSONObject().put("Host", wsHost))
                        }
                    })
                }
                "grpc" -> {
                    val serviceName = q("serviceName", "")
                    put("grpcSettings", JSONObject().apply {
                        put("serviceName", serviceName)
                    })
                }
                "tcp" -> {
                    val headerType = q("headerType", "none")
                    if (headerType == "http") {
                        val httpHost = q("host", "")
                        val httpPath = q("path", "/").ifBlank { "/" }
                        put("tcpSettings", JSONObject().apply {
                            put("header", JSONObject().apply {
                                put("type", "http")
                                put("request", JSONObject().apply {
                                    put("path", JSONArray().put(httpPath))
                                    if (httpHost.isNotBlank()) {
                                        put("headers", JSONObject().put("Host", JSONArray().put(httpHost)))
                                    }
                                })
                            })
                        })
                    }
                }
            }

            when (security.lowercase()) {
                "tls" -> {
                    val sni = q("sni", q("host", host))
                    val fp = q("fp", "chrome")
                    val pcs = q("pcs", "")
                    val vcn = q("vcn", "")
                    val isIp = host.matches(Regex("^\\d+\\.\\d+\\.\\d+\\.\\d+$")) || host.contains(':')
                    put("tlsSettings", JSONObject().apply {
                        if (sni.isNotBlank()) put("serverName", sni)
                        if (fp.isNotBlank()) put("fingerprint", fp)
                        if (pcs.isNotBlank()) {
                            put("pinnedPeerCertSha256", pcs)
                        } else if (vcn.isNotBlank()) {
                            put("verifyPeerCertByName", vcn)
                        } else if (!isIp && sni.isNotBlank() && !sni.equals(host, ignoreCase = true)) {
                            put("verifyPeerCertByName", host)
                        }
                    })
                }
                "reality" -> {
                    val sni = q("sni", "")
                    val fp = q("fp", "chrome")
                    val pbk = q("pbk", "")
                    val sid = q("sid", "")
                    val spx = q("spx", "")
                    put("realitySettings", JSONObject().apply {
                        if (sni.isNotBlank()) put("serverName", sni)
                        if (fp.isNotBlank()) put("fingerprint", fp)
                        if (pbk.isNotBlank()) put("publicKey", pbk)
                        if (sid.isNotBlank()) put("shortId", sid)
                        if (spx.isNotBlank()) put("spiderX", spx)
                    })
                }
            }
        }

        val proxyOutbound = JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "vless")
            put("settings", JSONObject().put("vnext", JSONArray().put(vnextObj)))
            put("streamSettings", streamSettings)
        }

        return wrapWithTunAndDns(proxyOutbound, dnsIp)
    }

    fun buildForLocalSocksProxy(socksPort: Int = 10809, dnsIp: String = "1.1.1.1"): String {
        val socksOutbound = JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "socks")
            put("settings", JSONObject().apply {
                put("servers", JSONArray().put(
                    JSONObject().apply {
                        put("address", "127.0.0.1")
                        put("port", socksPort)
                    }
                ))
            })
        }
        return wrapWithTunAndDns(socksOutbound, dnsIp)
    }

    private fun wrapWithTunAndDns(proxyOutbound: JSONObject, dnsIp: String): String {

        val directOutbound = JSONObject().apply {
            put("tag", "direct")
            put("protocol", "freedom")
        }

        val dnsOutbound = JSONObject().apply {
            put("tag", "dns-out")
            put("protocol", "dns")
        }

        val tunInbound = JSONObject().apply {
            put("tag", "tun")
            put("port", 0)
            put("protocol", "tun")
            put("settings", JSONObject().apply {
                put("name", "xray0")
                put("MTU", 1500)
                put("userLevel", 8)
            })
            put("sniffing", JSONObject().apply {
                put("enabled", true)
                put("destOverride", JSONArray().put("http").put("tls").put("quic"))
            })
        }

        val socksInbound = JSONObject().apply {
            put("tag", "socks")
            put("port", 10808)
            put("listen", "127.0.0.1")
            put("protocol", "socks")
            put("settings", JSONObject().apply {
                put("auth", "noauth")
                put("udp", true)
            })
        }

        val dnsRule = JSONObject().apply {
            put("type", "field")
            put("inboundTag", JSONArray().put("tun"))
            put("port", "53")
            put("outboundTag", "dns-out")
        }

        val root = JSONObject().apply {
            put("log", JSONObject().put("loglevel", "warning"))
            put("dns", JSONObject().apply {
                put("queryStrategy", "UseIP")
                put("servers", JSONArray().put("tcp://$dnsIp").put("tcp://8.8.8.8").put("tcp://[2606:4700:4700::1111]"))
            })
            put("inbounds", JSONArray().put(tunInbound).put(socksInbound))
            put("outbounds", JSONArray().put(proxyOutbound).put(directOutbound).put(dnsOutbound))
            put("routing", JSONObject().apply {
                put("domainStrategy", "IPIfNonMatch")
                put("rules", JSONArray().put(dnsRule))
            })
        }

        return root.toString()
    }
}
