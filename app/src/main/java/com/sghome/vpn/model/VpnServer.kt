package com.sghome.vpn.model

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UserConfig(
    val orderId: String,
    val username: String,
    val network: String,
    val plan: String,
    val paymentStatus: String,
    val vlessConfig: String,
    val subUrl: String,
    val expiryDate: String,
    val isManual: Boolean = false,
    val protocol: String = if (vlessConfig.trim().startsWith("ssh://", ignoreCase = true)) "SSH" else "VLESS"
)

data class UserProfile(
    val email: String,
    val name: String,
    val picture: String = ""
)

data class ConnectionHistoryEntry(
    val orderId: String,
    val name: String,
    val protocol: String,
    val timestamp: String
)

data class AppSettings(
    val hapticEnabled: Boolean = true,
    val reducedMotion: Boolean = false,
    val darkIntensity: Float = 1.0f,
    val dnsIp: String = "1.1.1.1",
    val themePreset: String = "CYBER_CYAN",
    val smartReconnect: Boolean = true,
    val isLightMode: Boolean = false,
    val customNickname: String = "",
    val avatarIndex: Int = 0
)

data class SpeedTestRecord(
    val pingMs: Int,
    val jitterMs: Int,
    val downloadMbps: Double,
    val timestamp: String
)

object ManualConfigStore {
    fun parseUriToConfig(rawUri: String, customName: String = ""): UserConfig? {
        val uri = rawUri.trim()
        if (!uri.startsWith("vless://", ignoreCase = true) &&
            !uri.startsWith("ssh://", ignoreCase = true) &&
            !uri.startsWith("vmess://", ignoreCase = true) &&
            !uri.startsWith("trojan://", ignoreCase = true)
        ) {
            return null
        }

        val proto = when {
            uri.startsWith("ssh://", ignoreCase = true) -> "SSH"
            uri.startsWith("vmess://", ignoreCase = true) -> "VMESS"
            uri.startsWith("trojan://", ignoreCase = true) -> "TROJAN"
            else -> "VLESS"
        }

        val remark = if (customName.isNotBlank()) {
            customName.trim()
        } else {
            val hashIdx = uri.indexOf('#')
            if (hashIdx != -1 && hashIdx + 1 < uri.length) {
                try {
                    URLDecoder.decode(uri.substring(hashIdx + 1), "UTF-8").ifBlank { "Manual $proto" }
                } catch (_: Exception) {
                    "Manual $proto"
                }
            } else {
                "Manual $proto"
            }
        }

        return UserConfig(
            orderId = "MANUAL_${System.currentTimeMillis()}",
            username = remark,
            network = "$remark ($proto)",
            plan = "Manual Import",
            paymentStatus = "Manual",
            vlessConfig = uri,
            subUrl = "",
            expiryDate = "Manual",
            isManual = true,
            protocol = proto
        )
    }

    fun toJson(list: List<UserConfig>): String {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("orderId", c.orderId)
                    put("username", c.username)
                    put("network", c.network)
                    put("plan", c.plan)
                    put("vlessConfig", c.vlessConfig)
                    put("protocol", c.protocol)
                }
            )
        }
        return arr.toString()
    }

    fun fromJson(jsonStr: String?): List<UserConfig> {
        if (jsonStr.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(jsonStr)
            val list = mutableListOf<UserConfig>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    UserConfig(
                        orderId = o.optString("orderId", "MANUAL_$i"),
                        username = o.optString("username", "Manual"),
                        network = o.optString("network", "Manual Config"),
                        plan = o.optString("plan", "Manual Import"),
                        paymentStatus = "Manual",
                        vlessConfig = o.optString("vlessConfig", ""),
                        subUrl = "",
                        expiryDate = "Manual",
                        isManual = true,
                        protocol = o.optString("protocol", "VLESS")
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }
}

object AppPrefsStore {
    private const val KEY_FAVORITES = "favorite_config_ids"
    private const val KEY_HISTORY = "connection_history"
    private const val KEY_HAPTIC = "setting_haptic"
    private const val KEY_REDUCED_MOTION = "setting_reduced_motion"
    private const val KEY_DARK_INTENSITY = "setting_dark_intensity"
    private const val KEY_DNS_IP = "setting_dns_ip"
    private const val KEY_THEME_PRESET = "setting_theme_preset"
    private const val KEY_SMART_RECONNECT = "setting_smart_reconnect"
    private const val KEY_LIGHT_MODE = "setting_light_mode"
    private const val KEY_CUSTOM_NICKNAME = "setting_custom_nickname"
    private const val KEY_AVATAR_INDEX = "setting_avatar_index"
    private const val KEY_BYPASS_PACKAGES = "split_tunnel_bypass_pkgs"
    private const val KEY_SPEED_HISTORY = "speed_test_history"
    private const val KEY_TOTAL_VPN_BYTES = "total_vpn_bytes"
    private const val KEY_LAST_CONFIG_ID = "last_selected_config_id"

    fun loadFavorites(prefs: SharedPreferences): Set<String> {
        return prefs.getStringSet(KEY_FAVORITES, emptySet())?.toSet() ?: emptySet()
    }

    fun saveFavorites(prefs: SharedPreferences, ids: Set<String>) {
        prefs.edit().putStringSet(KEY_FAVORITES, ids).apply()
    }

    fun loadHistory(prefs: SharedPreferences): List<ConnectionHistoryEntry> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ConnectionHistoryEntry(
                    orderId = o.optString("orderId", ""),
                    name = o.optString("name", ""),
                    protocol = o.optString("protocol", "VLESS"),
                    timestamp = o.optString("timestamp", "")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun recordConnection(prefs: SharedPreferences, cfg: UserConfig): List<ConnectionHistoryEntry> {
        val now = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()).format(Date())
        val current = loadHistory(prefs).toMutableList()
        current.add(0, ConnectionHistoryEntry(cfg.orderId, cfg.network, cfg.protocol, now))
        val trimmed = current.take(15)
        val arr = JSONArray()
        trimmed.forEach {
            arr.put(
                JSONObject().apply {
                    put("orderId", it.orderId)
                    put("name", it.name)
                    put("protocol", it.protocol)
                    put("timestamp", it.timestamp)
                }
            )
        }
        prefs.edit()
            .putString(KEY_HISTORY, arr.toString())
            .putString(KEY_LAST_CONFIG_ID, cfg.orderId)
            .apply()
        return trimmed
    }

    fun clearHistory(prefs: SharedPreferences) {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    fun getLastConfigId(prefs: SharedPreferences): String? = prefs.getString(KEY_LAST_CONFIG_ID, null)

    fun loadSettings(prefs: SharedPreferences): AppSettings {
        return AppSettings(
            hapticEnabled = prefs.getBoolean(KEY_HAPTIC, true),
            reducedMotion = prefs.getBoolean(KEY_REDUCED_MOTION, false),
            darkIntensity = prefs.getFloat(KEY_DARK_INTENSITY, 1.0f),
            dnsIp = prefs.getString(KEY_DNS_IP, "1.1.1.1") ?: "1.1.1.1",
            themePreset = prefs.getString(KEY_THEME_PRESET, "CYBER_CYAN") ?: "CYBER_CYAN",
            smartReconnect = prefs.getBoolean(KEY_SMART_RECONNECT, true),
            isLightMode = prefs.getBoolean(KEY_LIGHT_MODE, false),
            customNickname = prefs.getString(KEY_CUSTOM_NICKNAME, "") ?: "",
            avatarIndex = prefs.getInt(KEY_AVATAR_INDEX, 0)
        )
    }

    fun saveSettings(prefs: SharedPreferences, settings: AppSettings) {
        prefs.edit()
            .putBoolean(KEY_HAPTIC, settings.hapticEnabled)
            .putBoolean(KEY_REDUCED_MOTION, settings.reducedMotion)
            .putFloat(KEY_DARK_INTENSITY, settings.darkIntensity)
            .putString(KEY_DNS_IP, settings.dnsIp)
            .putString(KEY_THEME_PRESET, settings.themePreset)
            .putBoolean(KEY_SMART_RECONNECT, settings.smartReconnect)
            .putBoolean(KEY_LIGHT_MODE, settings.isLightMode)
            .putString(KEY_CUSTOM_NICKNAME, settings.customNickname)
            .putInt(KEY_AVATAR_INDEX, settings.avatarIndex)
            .apply()
    }

    fun loadBypassPackages(prefs: SharedPreferences): Set<String> {
        return prefs.getStringSet(KEY_BYPASS_PACKAGES, emptySet())?.toSet() ?: emptySet()
    }

    fun saveBypassPackages(prefs: SharedPreferences, pkgs: Set<String>) {
        prefs.edit().putStringSet(KEY_BYPASS_PACKAGES, pkgs).apply()
    }

    fun loadSpeedHistory(prefs: SharedPreferences): List<SpeedTestRecord> {
        val raw = prefs.getString(KEY_SPEED_HISTORY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SpeedTestRecord(
                    pingMs = o.optInt("pingMs", 0),
                    jitterMs = o.optInt("jitterMs", 0),
                    downloadMbps = o.optDouble("downloadMbps", 0.0),
                    timestamp = o.optString("timestamp", "")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun recordSpeedTest(prefs: SharedPreferences, pingMs: Int, jitterMs: Int, downloadMbps: Double): List<SpeedTestRecord> {
        val now = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()).format(Date())
        val list = loadSpeedHistory(prefs).toMutableList()
        list.add(0, SpeedTestRecord(pingMs, jitterMs, downloadMbps, now))
        val trimmed = list.take(10)
        val arr = JSONArray()
        trimmed.forEach {
            arr.put(
                JSONObject().apply {
                    put("pingMs", it.pingMs)
                    put("jitterMs", it.jitterMs)
                    put("downloadMbps", it.downloadMbps)
                    put("timestamp", it.timestamp)
                }
            )
        }
        prefs.edit().putString(KEY_SPEED_HISTORY, arr.toString()).apply()
        return trimmed
    }

    fun addTotalVpnBytes(prefs: SharedPreferences, deltaBytes: Long): Long {
        val total = prefs.getLong(KEY_TOTAL_VPN_BYTES, 0L) + deltaBytes.coerceAtLeast(0L)
        prefs.edit().putLong(KEY_TOTAL_VPN_BYTES, total).apply()
        return total
    }

    fun getTotalVpnBytes(prefs: SharedPreferences): Long = prefs.getLong(KEY_TOTAL_VPN_BYTES, 0L)
}
